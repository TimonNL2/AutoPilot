package nl.timon.autopilot;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** HTTP threads only see immutable snapshots. Only the game thread consumes instructions. */
final class Web implements AutoCloseable {
    private static final Gson JSON = new Gson();
    private final String secret = UUID.randomUUID().toString() + UUID.randomUUID();
    private final HttpServer server;
    private final String host;
    private final ExecutorService workers = Executors.newFixedThreadPool(4, Thread.ofPlatform().daemon().name("AutoPilot-http-",0).factory());
    private final Map<String,byte[]> assets = new HashMap<>();
    private final ArrayBlockingQueue<Request> inbox = new ArrayBlockingQueue<>(32);
    final AtomicBoolean emergency = new AtomicBoolean(false);
    private volatile long lastView=System.nanoTime();
    boolean watching(){return System.nanoTime()-lastView<15_000_000_000L;}
    private volatile byte[] snapshot = "{}".getBytes(StandardCharsets.UTF_8);

    record Request(JsonObject body, CompletableFuture<String> result) {}
    Web() throws IOException {
        for (String file : List.of("index.html","style.css","app.js")) {
            try (InputStream in = Web.class.getResourceAsStream("/assets/autopilot/web/"+file)) {
                if (in == null) throw new IOException("Dashboard ontbreekt: "+file);
                assets.put("/"+file,in.readAllBytes());
            }
        }
        InetAddress local = InetAddress.getByName("127.0.0.1");
        HttpServer bound = null;
        for(int p=8765; p<8785 && bound==null; p++) {
            try { bound = HttpServer.create(new InetSocketAddress(local,p),16); }
            catch(BindException ignored) {}
        }
        if(bound==null) throw new BindException("Poorten 8765-8784 zijn bezet.");
        server = bound;
        host = "127.0.0.1:" + server.getAddress().getPort();
        server.setExecutor(workers);
        server.createContext("/", this::handle);
        server.start();
    }
    URI link() { return URI.create("http://"+host+"/#"+secret); }
    String address() { return "http://"+host; }
    void publish(Object state) { snapshot = JSON.toJson(state).getBytes(StandardCharsets.UTF_8); }
    private volatile byte[] routeMap="{}".getBytes(StandardCharsets.UTF_8);
    void routes(Object map) { routeMap = JSON.toJson(map).getBytes(StandardCharsets.UTF_8); }
    Request poll() { return inbox.poll(); }
    void discard() {
        Request r;
        while((r=poll())!=null) r.result.complete("Opdracht vervallen. Vernieuw het dashboard.");
    }
    private void send(HttpExchange ex, int code, String mime, byte[] bytes) throws IOException {
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type",mime+"; charset=utf-8");
        h.set("Cache-Control","no-store");
        h.set("Content-Security-Policy","default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'; object-src 'none'; style-src 'self' 'unsafe-inline'");
        h.set("X-Content-Type-Options","nosniff");
        h.set("Referrer-Policy","no-referrer");
        ex.sendResponseHeaders(code,bytes.length);
        ex.getResponseBody().write(bytes);
    }
    private void reply(HttpExchange ex,int code,String result) throws IOException {
        send(ex,code,"application/json",JSON.toJson(Map.of("message",result)).getBytes(StandardCharsets.UTF_8));
    }
    private void handle(HttpExchange ex) throws IOException {
        try(ex) {
            Headers h = ex.getRequestHeaders();
            String path = ex.getRequestURI().getRawPath();
            String origin = h.getFirst("Origin");
            if (!host.equals(h.getFirst("Host")) || !ex.getRemoteAddress().getAddress().isLoopbackAddress()
                    || (origin!=null && !address().equals(origin))) {
                reply(ex,403,"Alleen lokaal."); return;
            }
            boolean get = ex.getRequestMethod().equals("GET");
            if (path.equals("/")) path="/index.html";
            if (get && assets.containsKey(path)) {
                lastView=System.nanoTime();
                String type=path.endsWith("css")?"text/css":path.endsWith("js")?"text/javascript":"text/html";
                send(ex,200,type,assets.get(path)); return;
            }
            if (!("Bearer "+secret).equals(h.getFirst("Authorization"))) {
                reply(ex,401,"Open het dashboard opnieuw met F8."); return;
            }
            if (get && path.equals("/api/routes")) { send(ex,200,"application/json",routeMap);return; }
            if (get && path.equals("/api/state")) { lastView=System.nanoTime(); send(ex,200,"application/json",snapshot);return; }
            if (!ex.getRequestMethod().equals("POST") || !path.equals("/api/action")
                || !"application/json".equalsIgnoreCase(h.getFirst("Content-Type")) || !address().equals(origin)) {
                reply(ex,400,"Onbekend verzoek.");return;
            }
            byte[] data = ex.getRequestBody().readNBytes(2049);
            if(data.length>2048) { reply(ex,413,"Opdracht te lang.");return; }
            JsonObject body;
            try {
                body=JsonParser.parseString(new String(data,StandardCharsets.UTF_8)).getAsJsonObject();
                if(!body.has("action") || !body.get("action").isJsonPrimitive()) throw new JsonParseException("actie");
            } catch (RuntimeException bad) { reply(ex,400,"Ongeldige opdracht.");return; }
            if ("stop".equals(body.get("action").getAsString())) {
                emergency.set(true); reply(ex,202,"Noodstop aangevraagd."); return;
            }
            var req = new Request(body,new CompletableFuture<>());
            if (!inbox.offer(req)) { reply(ex,429,"Te veel opdrachten."); return; }
            try {
                String result = req.result.get(4,TimeUnit.SECONDS);
                reply(ex,result.isEmpty()?200:409,result);
            } catch (TimeoutException|ExecutionException|InterruptedException slow) {
                inbox.remove(req); req.result.cancel(false);
                reply(ex,503,"Minecraft reageert niet. Controleer de wachtrij.");
            }
        }
    }
    @Override public void close() {
        discard(); server.stop(0); workers.shutdownNow();
    }
}
