import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.security.MessageDigest;
import javax.tools.ToolProvider;

/** Standalone JDK 25 build. Minecraft 26.3 ships unobfuscated. No remap or extra build system needed. */
class Build {
    static final Path cache=Path.of(".cache"), build=Path.of("build");
    static final List<String> jars=new ArrayList<>();
    static String sha(Path p) throws Exception {
        var md=MessageDigest.getInstance("SHA-256");
        try(var in=Files.newInputStream(p)) {
            byte[] buf=new byte[65536];
            int n;
            while((n=in.read(buf))>0) md.update(buf,0,n);
        }
        return HexFormat.of().formatHex(md.digest());
    }
    static void deps() throws Exception {
        Files.createDirectories(cache);
        try(var client=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
            for(String line:Files.readAllLines(Path.of("dependencies.lock"))) {
                String[] row=line.split(" ");
                Path p=cache.resolve(row[0]);
                if(!Files.exists(p) || !sha(p).equals(row[1])) {
                    System.out.println("Download "+p);
                    var req=HttpRequest.newBuilder(URI.create(row[2])).timeout(Duration.ofMinutes(3)).GET().build();
                    var res=client.send(req,HttpResponse.BodyHandlers.ofFile(p));
                    if(res.statusCode()!=200 || !sha(p).equals(row[1])) {
                        Files.deleteIfExists(p);throw new IOException("Download of hashcontrole mislukt: "+row[2]);
                    }
                }
                if(row[0].equals("api.jar")) {
                    try(var api=new JarFile(p.toFile())) {
                        for(var e:api.stream().filter(z->z.getName().startsWith("META-INF/jars/")&&z.getName().endsWith(".jar")).toList()) {
                            var out=cache.resolve(Path.of(e.getName()).getFileName());
                            try(var in=api.getInputStream(e)){Files.copy(in,out,StandardCopyOption.REPLACE_EXISTING);}
                            jars.add(out.toString());
                        }
                    }
                } else jars.add(p.toString());
            }
        }
    }
    static void compile(String sources,Path out) throws Exception {
        Files.createDirectories(out);
        var args=new ArrayList<>(List.of("--release","25","-proc:none","-encoding","UTF-8","-d",out.toString(),"-cp",String.join(File.pathSeparator,jars)));
        try(var stream=Files.walk(Path.of(sources))){
            stream.filter(p->p.toString().endsWith(".java")).map(Path::toString).sorted().forEach(args::add);
        }
        if(ToolProvider.getSystemJavaCompiler().run(null,null,null,args.toArray(String[]::new))!=0)
            throw new IllegalStateException("Compilatie mislukt");
        jars.add(out.toString());
    }
    static void pack(JarOutputStream dest,Path dir) throws Exception {
        try(var stream=Files.walk(dir)){
            for(var p:stream.filter(Files::isRegularFile).sorted().toList()) {
                var e=new JarEntry(dir.relativize(p).toString().replace('\\','/'));
                e.setTime(1700000000000L);
                dest.putNextEntry(e);Files.copy(p,dest);dest.closeEntry();
            }
        }
    }
    public static void main(String[] args) throws Exception {
        if(Runtime.version().feature()<25)throw new IllegalStateException("JDK 25 vereist.");
        deps();
        Files.createDirectories(build);
        Path work=Files.createTempDirectory(build,"compile-"),classes=work.resolve("main");
        compile("src/main/java",classes);
        compile("src/test/java",work.resolve("test"));
        var proc=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
            "-ea","-cp",String.join(File.pathSeparator,jars)+File.pathSeparator+"src/main/resources","nl.timon.autopilot.Tests");
        if(proc.inheritIO().start().waitFor()!=0)throw new IllegalStateException("Tests mislukt.");
        Path out=build.resolve("AutoPilot-0.7.13-mc26.3.jar");
        try(var dest=new JarOutputStream(Files.newOutputStream(out))){pack(dest,classes);pack(dest,Path.of("src/main/resources"));}
        System.out.println(out+"  SHA-256 "+sha(out));
    }
}
