package nl.timon.autopilot;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import org.slf4j.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class AutoPilot implements ClientModInitializer {
    static final Logger LOG=LoggerFactory.getLogger("AutoPilot");
    private static Web web;
    private static Work active;
    private static ClientLevel world;
    private LocalPlayer owner;
    private Walker walker;
    private Flight flight;
    private final Atlas atlas=new Atlas();
    private Vec3 speedFrom;
    private double measuredSpeed;
    private int measuredTicks;
    private Survey survey;
    private Object overview;
    private Stations stations=new Stations();
    private static BoxButtons buttons;
    static public void used(BlockPos p,boolean ok){ if(buttons!=null)buttons.used(Minecraft.getInstance(),p,ok); }
    boolean running(){return running;}
    Stations stations(){return stations;}
    void saveStations(String msg){Profile.save(profile,stations);log(msg,"info");}
    private Object connection;
    private net.minecraft.client.multiplayer.ServerData lastServer;
    private final Rejoin rejoin=new Rejoin();
    private final Meal meal=new Meal(x->log(x,"info"));
    private final Routes routes=new Routes();
    private int sentRoutes=-1;private long routesAt;
    private boolean recording;
    private int retry,loading;
    private boolean transitioning(){return active!=null && active.inPortal() || loading>0;}
    private boolean blocked(Minecraft c) {
        return !transitioning() && (c.isPaused() || c.gui.overlay()!=null ||
            c.gui.screen()!=null && !(active!=null && active.ownsScreen()));
    }
    private KeyMapping open,mark,stop,flyKey;
    private boolean running;
    private int tick, nextId, completed, strayScreens;
    private java.nio.file.Path profile;
    private String session="", note="Open een wereld om te beginnen.";
    private final Deque<Entry> queue=new ArrayDeque<>();
    private final Deque<Line> lines=new ArrayDeque<>();
    private Job.Pos a,b;
    private Proof proofScan;
    private String proofBlock="";
    private List<Proof.Sphere> spheres=List.of();
    private int sphereId;
    private Entry lastMine;
    private void checkStations(Minecraft c){
        if(stations.chests.isEmpty() || running || owner==null || world==null)return;
        for(var b:List.copyOf(stations.chests)){
            if(!b.dim().equals(Stations.dim(c)) || !world.hasChunkAt(Work.pos(b.box()))
               || b.other()!=null && !world.hasChunkAt(Work.pos(b.other())))continue;
            if(!stations.valid(c,b)){stations.remove(b);saveStations("Gewijzigde opslag uitgezet • "+b.box());}
        }
    }
    private int markId;
    private final Map<String,Job.Pos> locations=new LinkedHashMap<>();
    private static final int QUEUE=Job.MAX_PIECES+32;
    private record Entry(int id,String title,Job job,String dim) {}
    private record Line(String time,String text,String kind) {}
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm:ss");

    @Override public void onInitializeClient() {
        atlas.install();
        buttons=new BoxButtons(this);
        var category=KeyMapping.Category.register(Identifier.fromNamespaceAndPath("autopilot","controls"));
        open=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autopilot.open",InputConstants.KEY_F8,category));
        mark=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autopilot.mark",InputConstants.KEY_F7,category));
        flyKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autopilot.fly",InputConstants.KEY_V,category));
        stop=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autopilot.stop",InputConstants.KEY_F9,category));
        ScreenEvents.AFTER_INIT.register((c,screen,w,h)->{
            ScreenKeyboardEvents.afterKeyPress(screen).register((shown,event)->{
                if(web!=null && (running || rejoin.pending()) && stop.matches(event))web.emergency.set(true);
            });
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(c -> {
            flight=new Flight(c,atlas);flight.routes(routes);
            if(FabricLoader.getInstance().isModLoaded("baritone-meteor")) {
                try { walker=new BaritoneWalker(); walker.busy(); }
                catch(LinkageError|RuntimeException e) { walker=null; LOG.warn("Baritone niet beschikbaar",e); }
            }
            try {
                web=new Web();
                log("Dashboard actief op "+web.address()+". Open met F8.","info");
            } catch(Exception|LinkageError e) { LOG.error("Lokaal dashboard kon niet starten",e); }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> {
            release(); if(flight!=null)flight.detach(); if(web!=null) web.close();
        });
        ClientTickEvents.START_CLIENT_TICK.register(this::onStart);
        ClientTickEvents.END_CLIENT_TICK.register(this::onEnd);
    }
    private static java.lang.ref.WeakReference<net.minecraft.world.inventory.AbstractContainerMenu> lastMenu=new java.lang.ref.WeakReference<>(null);
    public static void synced(int id){
        var player=Minecraft.getInstance().player;
        if(player!=null && id>0 && player.containerMenu.containerId==id)lastMenu=new java.lang.ref.WeakReference<>(player.containerMenu);
    }
    static boolean ready(net.minecraft.world.inventory.AbstractContainerMenu menu){return menu!=null && lastMenu.get()==menu;}
    public static boolean ownsBreak(){return active!=null && active.ownsBreak();}
    public static void pickup(int player,int item,int count){
        if(active!=null && world!=null && Minecraft.getInstance().level==world)
            active.recordPickup(player,item,count);
    }
    public static void acknowledge(ClientLevel level,int seq) {
        if(world==level && active!=null) active.ack(seq);
    }
    /** What the server itself says about a block, apart from predictions. */
    public static void verified(ClientLevel level,BlockPos pos,net.minecraft.world.level.block.state.BlockState state) {
        if(world==level && active!=null) active.verified(pos,state);
    }
    private void log(String s,String kind) {
        LOG.info("{}",s);
        if(lines.size()>=80) lines.removeLast();
        lines.addFirst(new Line(CLOCK.format(LocalTime.now()),s,kind));
    }
    private void tell(String s) {
        if(owner!=null) owner.sendSystemMessage(Component.literal("[AutoPilot] "+s));
    }
    private static Job.Pos point(BlockPos p) { return new Job.Pos(p.getX(),p.getY(),p.getZ()); }
    private static BlockPos crosshair(Minecraft c) {
        return c.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK ? hit.getBlockPos():null;
    }
    private void release() {
        try { meal.stop(Minecraft.getInstance()); } catch(RuntimeException|LinkageError ignored) {}
        try { if(active!=null) active.suspend(); }
        catch(RuntimeException|LinkageError ex) { LOG.warn("Taak afbreken",ex); }
    }
    private void pause(String why) {
        running=false; release(); note=why; log(why,"warn"); tell(why);
    }
    private void reset(String why) {
        running=false; retry=0; loading=0; rejoin.reset();release(); active=null; queue.clear(); web.discard();
        note=why; log(why,"warn");
    }
    private void setFlight(boolean enabled,int speed) {
        if(enabled && (owner.isPassenger() || owner.isSpectator() || owner.isFallFlying()))
            throw new IllegalArgumentException("Stap uit, verlaat spectator of land eerst met je elytra.");
        stations.flySpeed=speed;
        stations.fly=enabled;
        String msg=enabled?"Vliegen aan. Spatie om te stijgen, Shift om te dalen.":
            flight.needsLanding()?"Land met Shift. Vliegen gaat uit zodra je op de grond staat.":"Vliegen uit.";
        tell(msg);
        log(msg,"info");
    }
    private void flightKeys(Minecraft c){
        while(flyKey.consumeClick()){
            if(owner==null || world==null || !owner.isAlive() || c.gui.screen()!=null)continue;
            if(running) {
                pause("Handmatige besturing. Hervat je taak in het dashboard.");
                continue;
            }
            try { setFlight(!stations.fly,stations.flySpeed); }
            catch(IllegalArgumentException ex){tell(ex.getMessage());}
        }
    }
    private void changed(Minecraft c){
        Object link=c.getConnection()==null?null:c.getConnection().getConnection();
        boolean same=link!=null && link==connection;
        boolean online=c.player!=null && c.level!=null;
        boolean dropped=!online && running && !queue.isEmpty() && owner!=null && world!=null && profile!=null
            && stations.reconnect && lastServer!=null && !lastServer.isRealm() && !web.emergency.get();
        if(dropped){
            rejoin.capture(c,lastServer,owner.getUUID(),world.dimension().identifier().toString());
            if(active!=null)active.disconnected(owner.blockPosition());
            running=false;retry=loading=0;
            log("Verbinding weg. Actieve taak en wachtrij bewaard.","warn");
        }
        boolean returning=online && rejoin.matches(c) && !queue.isEmpty();
        boolean arrival=online && active!=null && (same || returning) && active.arrival(Stations.dim(c));
        if(returning && !arrival && !rejoin.sameWorld(Stations.dim(c)))returning=false;
        boolean preserve=!online && rejoin.pending();
        if(!preserve && !returning && !arrival && (active!=null || !queue.isEmpty()))
            reset("Wereld of speler gewisseld. Taken gewist.");
        flight.detach();
        atlas.changedWorld(c.level);
        buttons.reset();
        owner=c.player;world=c.level;connection=link;lastServer=c.getCurrentServer();
        speedFrom=null;measuredTicks=0;measuredSpeed=0;
        survey=null;overview=null;session=UUID.randomUUID().toString();
        a=b=null;markId++;locations.clear();web.discard();
        if(preserve){note=rejoin.message();return;}
        if(!same && !returning){
            rejoin.reset();
            profile=Profile.file(c);stations=Profile.read(profile);routes.open(profile);lastMine=null;completed=0;lines.clear();
        }
        if(arrival)loading=40;
        note=!online?"Geen wereld geopend.":arrival?"Dimensie geladen.":"Klaar voor opdrachten.";
        if(online){
            log("Verbonden met "+world.dimension().identifier().getPath()+".","ok");
            if(returning){
                rejoin.joined();
                if(active!=null)active.connected(arrival);
                retry=0;loading=35;running=true;
                note="Terug op de server. Taak hervatten zodra het terrein geladen is.";
                log(note,"ok");tell(note);
            } else if(!arrival)tell(open.getTranslatedKeyMessage().getString()+" opent je dashboard. "+flyKey.getTranslatedKeyMessage().getString()
                +" schakelt vliegen in of uit. "+stop.getTranslatedKeyMessage().getString()+" is de noodstop.");
        }
    }
    private void onStart(Minecraft c) {
        if(web==null) {
            if(owner!=c.player || world!=c.level){flight.detach();stations.fly=false;owner=c.player;world=c.level;}
            flightKeys(c);
            flight.update(stations.fly,false,stations.flySpeed);
            if(open.consumeClick() && c.player!=null) c.player.sendSystemMessage(Component.literal("AutoPilot kon niet starten. Zie logs/latest.log."));
            return;
        }
        if(world!=c.level || owner!=c.player)changed(c);
        boolean emergency=web.emergency.getAndSet(false);
        while(stop.consumeClick()) emergency=true;
        if(emergency) {
            reset("Noodstop. Wachtrij gewist."); tell(note);
            flight.update(stations.fly,false,stations.flySpeed);
            return;
        }
        while(open.consumeClick()) {
            if(c.hasShiftDown()){
                c.keyboardHandler.setClipboard(web.link().toString());tell("Tijdelijke dashboardlink gekopieerd. Houd deze privé.");continue;
            }
            try { Blaze3D.openUri(web.link()); }
            catch(Exception e) { tell("Browser niet beschikbaar. De tijdelijke link staat op je klembord."); c.keyboardHandler.setClipboard(web.link().toString()); }
            if(c.options.pauseOnLostFocus) tell("Zet pauzeren bij focusverlies uit met F3 + P om vanuit de browser te werken.");
        }
        flightKeys(c);
        if(owner==null || world==null) {
            web.discard();
            if(rejoin.pending()){
                if(rejoin.tick(c))note=rejoin.message();
                else reset("Automatisch verbinden gestopt. Controleer de verbindingsmelding in Minecraft.");
            }
            return;
        }
        rejoin.online();
        if(speedFrom==null)speedFrom=owner.position();
        else if(++measuredTicks==5){
            measuredSpeed=owner.position().distanceTo(speedFrom)*4;
            measuredTicks=0;speedFrom=owner.position();
        }
        atlas.record(world,owner.blockPosition());
        // Record a route only while the player asked for it.
        if(recording && !running && !owner.isPassenger() && !owner.isSpectator() && owner.isAlive()){
            var f=Flight.feet(owner);routes.record(Stations.dim(c),f.getX(),f.getY(),f.getZ());
        } else routes.pause();
        if(tick%1200==0)routes.save();
        if(tick%20==0)checkStations(c);
        while(mark.consumeClick()) {
            BlockPos p=crosshair(c);
            if(p==null) { tell("Richt je op een blok."); continue; }
            if(a==null || b!=null) { a=point(p); b=null; }
            else b=point(p);
            markId++;
            tell("Hoek "+(b==null?"A":"B")+" op "+point(p)+" • "+Work.id(world.getBlockState(p)));
        }
        if(!owner.isAlive()) {
            stations.fly=false;flight.detach();
            if(!queue.isEmpty()) reset("Speler overleden. Taken gewist.");
            web.discard(); return;
        }
        for(int i=0;i<8;i++) {
            Web.Request r=web.poll();
            if(r==null) break;
            if(r.result().isCancelled()) continue;
            try { handle(c,r.body()); r.result().complete(""); }
            catch(IllegalArgumentException|IllegalStateException bad) { r.result().complete(bad.getMessage()); }
            catch(RuntimeException|LinkageError bad) { LOG.warn("Browserverzoek mislukt",bad);r.result().complete("Verzoek mislukt."); }
        }
        if(running && owner!=null && c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && !(active!=null && active.ownsScreen())) {
            // A chest, shulker or the inventory opened by accident during a
            // task: close it and carry on instead of pausing.
            owner.closeContainer();
            if(++strayScreens<=5 || strayScreens%50==0) log("Onbedoeld menu gesloten. Taak gaat verder.","info");
        }
        if(running) {
            if(owner.getHealth()<=6 || owner.isInLava() || owner.isUnderWater())
                reset("Noodstop wegens direct levensgevaar.");
            else if(blocked(c) || owner.isPassenger() || owner.isUsingItem() && !meal.busy())
                pause("Sluit het menu en ga vrij staan. Hervat daarna.");
            else if(c.options.keyAttack.isDown() || c.options.keyUse.isDown() && !meal.busy())
                pause("Handmatige invoer. Taak gepauzeerd.");
        }
        boolean landing=flight.landing();
        flight.update(stations.fly,running,stations.flySpeed);
        if(landing && !flight.landing() && !stations.fly)tell("Geland. Vliegen uit.");
    }

    private void handle(Minecraft c, JsonObject o) {
        if(!o.has("session") || !session.equals(o.get("session").getAsString()))
            throw new IllegalArgumentException("Wereld gewijzigd. Controleer je nieuwe positie.");
        switch(o.get("action").getAsString()) {
            case "blacklist" -> {
                String block=o.has("block")?o.get("block").getAsString().replace("minecraft:",""):"";
                if(!blocks().contains(block)) throw new IllegalArgumentException("Onbekend blok.");
                boolean on=!o.has("on") || o.get("on").getAsBoolean();
                if(on){if(!stations.blacklist.contains(block)){
                    if(stations.blacklist.size()>=2048)throw new IllegalArgumentException("Blacklist is vol.");
                    stations.blacklist.add(block);java.util.Collections.sort(stations.blacklist);}}
                else stations.blacklist.remove(block);
                Profile.save(profile,stations);
                log((on?"Blacklist + ":"Blacklist − ")+block,"info");
            }
            case "routeRecord" -> {
                recording=o.has("on") && o.get("on").getAsBoolean();
                if(recording && running)throw new IllegalArgumentException("Pauzeer eerst de taak. Opnemen werkt als jij zelf vliegt.");
                routes.pause();routes.save();routesAt=0;
                log(recording?"Route opnemen gestart. Vlieg de route zelf.":"Route opgenomen • "+routes.points()+" punten in totaal","info");
            }
            case "routeErase" -> {
                var d=o.get("dim").getAsString();
                int n=o.has("x2")?routes.erase(d,Job.number(o,"x1",-30000000,30000000),Job.number(o,"z1",-30000000,30000000),
                        Job.number(o,"x2",-30000000,30000000),Job.number(o,"z2",-30000000,30000000))
                    :routes.eraseRoute(d,Job.number(o,"x1",-30000000,30000000),Job.number(o,"z1",-30000000,30000000));
                if(n==0)throw new IllegalArgumentException("Geen routepunten op die plek.");
                log("Routes gewist • "+n+" punten","info");
                routesAt=0;
            }
            case "travelSettings" -> {
                if(o.has("cruise"))stations.cruise=Job.number(o,"cruise",1,3);
                if(o.has("reconnect"))stations.reconnect=o.get("reconnect").getAsBoolean();
                if(o.has("learn"))stations.learn=o.get("learn").getAsBoolean();
                if(o.has("forgetRoutes") && o.get("forgetRoutes").getAsBoolean()){routes.clear();routesAt=0;log("Geleerde routes gewist.","info");}
                Profile.save(profile,stations);
                log("Reisinstellingen opgeslagen.","info");
            }
            case "minihud" -> {
                var found=Proof.minihud(c);
                if(found.isEmpty()) throw new IllegalArgumentException("Geen ingeschakelde despawn sphere van MiniHUD gevonden in deze dimensie.");
                var here=owner.blockPosition();
                spheres=found.stream().sorted(java.util.Comparator.comparingDouble(q->here.distSqr(new BlockPos(q.x(),q.y(),q.z())))).toList();
                sphereId++;
                log("MiniHUD • "+found.size()+" despawn sphere(s) gevonden","info");
            }
            case "proofZone" -> {
                if(o.has("remove")){
                    int i=Job.number(o,"remove",0,63);
                    if(i>=stations.zones.size()) throw new IllegalArgumentException("Zone is al weg.");
                    log("Uitsluitzone gewist • "+stations.zones.remove(i).name(),"info");
                } else {
                    if(a==null || b==null) throw new IllegalArgumentException("Markeer eerst twee hoeken met F7.");
                    if(stations.zones.size()>=64) throw new IllegalArgumentException("Maximaal 64 zones.");
                    String name=o.has("name")?o.get("name").getAsString().trim():"";
                    if(name.isEmpty())name="Zone "+(stations.zones.size()+1);
                    if(name.length()>28)name=name.substring(0,28);
                    stations.zones.add(new Proof.Zone(Stations.dim(c),a,b,name));
                    log("Uitsluitzone • "+name+" • "+a+" → "+b,"info");
                }
                Profile.save(profile,stations);
            }
            case "proofScan" -> {
                if(running) throw new IllegalArgumentException("Pauzeer eerst de actieve taak.");
                o.addProperty("type","PROOF");
                var j=Job.parse(o,world.getMinY(),world.getMaxY());
                proofScan=new Proof(world,Work.pos(j.a()),j.seconds(),List.copyOf(stations.zones));proofBlock=j.block();
                note="Spawnplekken tellen…";
            }
            case "scan" -> {
                if(running) throw new IllegalArgumentException("Taak bezig. De huidige scan wordt automatisch ververst.");
                o.addProperty("type","MINE");o.addProperty("block","terrain");o.addProperty("confirm",true);
                var j=Job.parse(o,world.getMinY(),world.getMaxY());
                survey=new Survey(j,world);
                log("Terrein gescand • Y "+survey.top+" tot "+survey.bottom,"info");
            }
            case "add" -> {
                if(queue.size()>=QUEUE) throw new IllegalArgumentException("De wachtrij is vol.");
                String here=Stations.dim(c);
                String dim=o.has("dim")?o.get("dim").getAsString():here;
                if(!dim.equals(here) && (!stations.fly || !stations.portals.containsKey(here) || !stations.portals.containsKey(dim)))
                    throw new IllegalArgumentException("Schakel vliegen in en registreer beide portaalzijden.");
                Job j=Job.parse(o,dim.equals(here)?world.getMinY():dim.endsWith("the_nether")?0:-64,dim.equals(here)?world.getMaxY():dim.endsWith("the_nether")?255:319);
                if(j.type()==Job.Kind.PROOF && !stations.fly) throw new IllegalArgumentException("Zet vliegen aan met V om te spawnproofen.");
                if(j.type()==Job.Kind.WALK && walker==null && !stations.fly) throw new IllegalArgumentException("Zet vliegen aan bij Locaties of installeer Baritone voor lopen.");
                var parts=j.pieces();
                if(queue.size()+parts.size()>QUEUE) throw new IllegalArgumentException("De wachtrij is vol.");
                for(int i=0;i<parts.size();i++){
                    var part=parts.get(i);
                    queue.addLast(new Entry(++nextId,part.title()+(parts.size()>1?" • deel "+(i+1)+"/"+parts.size():""),part,dim));
                }
                log("Ingepland • "+j.title()+(parts.size()>1?" in "+parts.size()+" delen":""),"info");
                if(!running && active==null) note="Klaar om te starten.";
            }
            case "chest", "access", "xp", "portal", "fly", "clearBoxes", "clearXp", "clearPortals" -> {
                if(running) throw new IllegalArgumentException("Stop of pauzeer eerst de actieve taak.");
                String option=o.get("action").getAsString();
                switch(option) {
                    case "chest" -> stations.addChest(c,crosshair(c));
                    case "access" -> {
                        var d=o.get("dim").getAsString();
                        var p=new Job.Pos(Job.number(o,"x",-29999984,29999984),Job.number(o,"y",-4096,4096),Job.number(o,"z",-29999984,29999984));
                        var b=stations.find(d,p);
                        if(b==null || !b.box().equals(p)) throw new IllegalArgumentException("Opslag is gewijzigd.");
                        if(o.has("source"))stations.setSource(b,o.get("source").getAsBoolean());else stations.remove(b);
                    }
                    case "xp" -> stations.setFarm(c);
                    case "portal" -> stations.addPortal(c);
                    case "fly" -> {
                        boolean enabled=o.has("enabled") && o.get("enabled").getAsBoolean();
                        int speed=o.has("speed") ? Job.number(o,"speed",1,3):stations.flySpeed;
                        setFlight(enabled,speed);
                    }
                    case "clearBoxes" -> stations.clear();
                    case "clearXp" -> stations.farm=null;
                    case "clearPortals" -> stations.portals.clear();
                }
                if(!option.equals("fly")){Profile.save(profile,stations);log("Instellingen bijgewerkt.","info");}
            }
            case "start" -> {
                if(queue.isEmpty() || running) throw new IllegalArgumentException("Geen taken om te starten.");
                if(c.isPaused() || c.gui.screen()!=null || c.gui.overlay()!=null)
                    throw new IllegalArgumentException("Sluit het Minecraft-menu. Gebruik F3 + P om pauzeren bij focusverlies uit te zetten.");
                if(walker!=null && walker.busy()) throw new IllegalStateException("Baritone is al bezig. Stop de andere taak eerst.");
                if(!stations.fly && walker==null && queue.stream().anyMatch(e->e.job.type()==Job.Kind.WALK))
                    throw new IllegalArgumentException("Schakel vliegen in bij Locaties of installeer Baritone om te lopen.");
                if(!stations.fly && flight.needsLanding())
                    throw new IllegalArgumentException("Land met Shift of zet vliegen weer aan.");
                retry=0; running=true; note="Actief"; log(active==null?"Wachtrij gestart.":"Taak hervat.","info");
            }
            case "pause" -> { if(running) pause("Gepauzeerd via het dashboard."); }
            case "remove" -> {
                int id=Job.number(o,"id",1,Integer.MAX_VALUE);
                var e=queue.stream().filter(it->it.id==id).findFirst().orElseThrow(()->new IllegalArgumentException("Taak is al weg."));
                if(e==queue.peekFirst()) {
                    if(running) throw new IllegalArgumentException("Pauzeer eerst de actieve taak.");
                    release(); active=null;
                }
                queue.remove(e); log("Verwijderd • "+e.title,"info");
                if(!running) note=queue.isEmpty()?"Klaar voor opdrachten.":"Klaar om te starten.";
            }
            case "save", "forget" -> {
                String name=o.has("name")?o.get("name").getAsString().trim():"";
                if(!name.matches("[\\p{L}0-9 _.-]{1,28}")) throw new IllegalArgumentException("Gebruik een korte naam zonder speciale tekens.");
                if(o.get("action").getAsString().equals("forget")) locations.remove(name);
                else {
                    if(locations.size()>=20) throw new IllegalArgumentException("Maximaal 20 locaties.");
                    locations.put(name,point(owner.blockPosition()));
                    log("Locatie bewaard • "+name,"info");
                }
            }
            default -> throw new IllegalArgumentException("Onbekende actie.");
        }
    }

    private void onEnd(Minecraft c) {
        if(web==null) return;
        tick++;
        if(proofScan!=null){
            if(world!=c.level || owner==null)proofScan=null;
            else if(proofScan.step(500)){
                int have=0;
                for(int i=0;i<36;i++){var st=owner.getInventory().getItem(i);
                    if(!st.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().equals(proofBlock))have+=st.getCount();}
                int need=proofScan.spots.size();
                note="Spawnproof • "+need+" plekken binnen "+proofScan.radius+" blokken • je hebt "+have+" "+proofBlock
                    +(have<need?" • nog "+(need-have)+" nodig":" • genoeg")
                    +(proofScan.unloaded.isEmpty()?"":" • "+proofScan.unloaded.size()+" chunks niet geladen, dus waarschijnlijk meer");
                log(note,"info");proofScan=null;
            } else note="Spawnplekken tellen • "+proofScan.percent()+"%";
        }
        if(world==c.level && owner==c.player && owner!=null && world!=null && running && !web.emergency.get()) {
            try {
                if(loading>0) {
                    loading--;
                    if(c.gui.screen()!=null || c.gui.overlay()!=null || !world.hasChunkAt(owner.blockPosition()))
                        loading=Math.max(2,loading);
                    if(loading==0)note="Actief";
                    if(loading==0 && walker!=null && walker.busy())pause("Baritone is nog actief. Stop de andere taak en hervat.");
                } else if(retry>0) {retry--;}
                else if(!owner.isAlive() || blocked(c)) {
                    pause("Speler of menu gewijzigd. Controleer de situatie.");
                } else {
                    if(active==null) {
                        if(walker!=null && walker.busy()) throw new IllegalStateException("Baritone is nog bezig.");
                        if(queue.getFirst().job.type()==Job.Kind.MINE)lastMine=queue.getFirst();
                        active=new Work(c,walker,flight,stations,queue.getFirst().job,queue.getFirst().dim,x->log(x,"info"),atlas,()->Profile.save(profile,stations));
                        log("Gestart • "+active.job.title(),"info");
                    }
                    boolean eating=meal.tick(c);
                    if(eating)active.meal();
                    boolean finished=!eating && active.tick();
                    if(active.survey!=null) survey=active.survey;
                    if(finished) {
                        int skipped=active.skipped(),lost=active.ignored();
                        boolean partial=active.partial();
                        String report=active.depotReport();
                        release(); active=null; completed++;
                        log((partial?"Deels uitgevoerd • ":"Klaar • ")+queue.removeFirst().title,partial?"warn":"ok");
                        if(queue.isEmpty()) {
                            running=false; note=(partial?"Opslag onvolledig. ":"Alle taken afgerond. ")+report+(skipped+lost==0?"":" Laatste taak • "+skipped+" blokken overgeslagen en "+lost+" drops genegeerd."); tell(note);
                        }
                    }
                }
            } catch(IllegalStateException e) {
                String why=Objects.toString(e.getMessage(),"Actie niet mogelijk.");
                if(active!=null && !active.recover(why)) {
                    release(); retry=200; active.info=why; log(why+" Nieuwe poging over 10 s.","warn");
                } else if(active==null) {retry=200; log(why,"warn");}
            }
              catch(RuntimeException|LinkageError e) {
                LOG.error("Actie mislukt",e); pause("Actie mislukt. Bekijk logs/latest.log.");
            }
        }
        if(tick%(web.watching()?5:20)==0 && owner==c.player && world==c.level) {
            try { publish(c); } catch(RuntimeException|LinkageError e) { if(tick%100==0) LOG.warn("Status mislukt",e); }
        }
    }
    private static List<String> allBlocks;
    /** Every vanilla block id, for the blacklist. */
    static List<String> blocks(){
        if(allBlocks==null){
            var out=new ArrayList<String>();
            for(var key:net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet())
                if(key.getNamespace().equals("minecraft") && !key.getPath().endsWith("air"))out.add(key.getPath());
            java.util.Collections.sort(out);allBlocks=List.copyOf(out);
        }
        return allBlocks;
    }
    private void publish(Minecraft c) {
        Map<String,Object> s=new LinkedHashMap<>();
        boolean online=world!=null && owner!=null;
        s.put("speed",measuredSpeed);
        s.put("returning",rejoin.pending());s.put("attempts",rejoin.attempts());s.put("loading",loading>0);
        s.put("persistent",profile!=null);s.put("session",session); s.put("online",online); s.put("running",running);
        s.put("chunks",atlas.visible());s.put("cached",atlas.remembered());
        s.put("stations",stations);s.put("routePoints",routes.points());s.put("routeVersion",routes.version);s.put("recording",recording);
        if(routes.version!=sentRoutes && web.watching() && System.nanoTime()-routesAt>4_000_000_000L){
            web.routes(Map.of("version",routes.version,"dims",routes.export()));sentRoutes=routes.version;routesAt=System.nanoTime();} s.put("terrain",Job.TERRAIN); s.put("baritone",walker!=null); s.put("note",note); s.put("queue",queue);
        s.put("log",lines); s.put("completed",completed); s.put("materials",Job.MATERIALS); s.put("blocks",blocks()); s.put("proofBlocks",Proof.blocks()); s.put("spheres",spheres); s.put("sphereId",sphereId);
        s.put("locations", locations); s.put("markId",markId);s.put("a",a);s.put("b",b);
        if(survey!=null) s.put("survey",survey);
        if(active!=null) {
            s.put("layer",active.layer);
            s.put("progress",Map.of("done",active.done,"total",active.total,"info",active.info,"skipped",active.skipped(),"lost",active.ignored(),"retry",retry,"rate",active.rate(),"picked",active.itemsPicked));
        }
        if(online) {
            s.put("air", Map.of("flying",owner.getAbilities().flying,"landing",flight.landing(),
                "supported",Flight.supported(c),"altitude",owner.getY(),"hotkey",flyKey.getTranslatedKeyMessage().getString(),
                "speed",owner.getAbilities().getFlyingSpeed()));
            s.put("tables",atlas.tables(world,owner.blockPosition(),96).stream().limit(12).map(AutoPilot::point).toList());
            if(lastMine!=null)s.put("lastMine",lastMine);
            s.put("dim",Stations.dim(c));s.put("player",owner.getName().getString());s.put("dimension",world.dimension().identifier().getPath());
            s.put("health",owner.getHealth());s.put("food",owner.getFoodData().getFoodLevel());
            s.put("position",point(owner.blockPosition()));s.put("yaw",owner.getYRot());
            s.put("menu",c.gui.screen()!=null || c.isPaused()); s.put("focusPause",c.options.pauseOnLostFocus);
            BlockPos look=crosshair(c);
            if(look!=null) s.put("look",Map.of("pos",point(look),"block",Work.id(world.getBlockState(look)).replace("minecraft:","")));
            var stack=owner.getMainHandItem();
            s.put("held",stack.isEmpty()?"Leeg":stack.getHoverName().getString());
            s.put("durability",stack.isDamageableItem()?(stack.getMaxDamage()-stack.getDamageValue())*100/stack.getMaxDamage():-1);
            var contents=owner.getInventory().getNonEquipmentItems();
            s.put("free",contents.stream().filter(ItemStack::isEmpty).count());
            Map<String,Integer> items=new TreeMap<>();
            for(var item:contents) if(!item.isEmpty()) items.merge(BuiltInRegistries.ITEM.getKey(item.getItem()).toString().replace("minecraft:",""),item.getCount(),Integer::sum);
            s.put("items",items);
            if(overview==null || tick%40==0)overview=atlas.overview(world,owner.blockPosition());
            s.put("overview",overview);
            s.put("floor",floor());
        }
        web.publish(s);
    }
    // Local slice: top visible block between the feet and four blocks below.
    private String[] floor() {
        var feet=owner.blockPosition();
        String[] result=new String[33*33]; int i=0;
        for(int z=-16;z<=16;z++) for(int x=-16;x<=16;x++) {
            BlockPos p=feet.offset(x,0,z);
            int color=0;
            if(world.hasChunkAt(p)) for(int n=0;n<5;n++,p=p.below()) {
                var block=world.getBlockState(p);
                if(block.isAir()) continue;
                int col=block.getMapColor(world,p).col;
                if(col==0) col=0x88959c;
                int shade=100-n*12;
                color=(((col>>16)&255)*shade/100<<16) | (((col>>8)&255)*shade/100<<8) | ((col&255)*shade/100);
                break;
            }
            result[i++]=Integer.toHexString(color);
        }
        return result;
    }
}
