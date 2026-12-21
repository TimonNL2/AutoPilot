package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import nl.timon.autopilot.mixin.PredictionMixin;
import java.util.*;
import net.minecraft.world.entity.item.ItemEntity;
import java.util.function.Consumer;

/** One bounded task. All calls, including the prediction hooks, run on the game thread. */
final class Work {
    private final Minecraft mc;
    private final Walker ground;
    private Walker walker;
    private final Flight flight;
    private final Stations stations;
    private final Consumer<String> log;
    private final Supplies supplies;
    private final Depot depot;
    private final boolean storage;
    final String dimension;
    private final Set<BlockPos> skipped=new HashSet<>(), retried=new HashSet<>();
    private final Set<Integer> lost=new HashSet<>();
    private final Map<BlockPos,Integer> tries=new HashMap<>();
    private String crossing;
    private BlockPos exit;
    private boolean waitingGate, collecting, finalDump;
    Survey survey;
    int layer;
    private int layerWait,passes,scannedTotal;
    
    private int portalTicks, portalCooldown, dropId, pickupWait, pickups, lostDrops;
    private BlockPos workStart, pickupPos;
    private Strip strip;
    private final Deque<BlockPos> steps=new ArrayDeque<>();
    private boolean sweeping, layerSwept, pair, firstLayer;
    /** Feet height while working: in the layer, or one lower for a two-high pass. */
    private int standY(){return pair?layer-1:layer;}
    private int sinceBreak;
    String depotReport(){return depot==null?"":depot.result();}
    boolean partial(){return depot!=null && depot.partial();}
    int skipped(){return skipped.size();}
    int ignored(){return lostDrops;}
    boolean inPortal(){return crossing!=null;}
    boolean ownsScreen(){return supplies!=null && supplies.ownsScreen() || depot!=null && depot.ownsScreen() || ownsRestock() || ownsBox();}
    boolean arrival(String dim){
        if(!dim.equals(crossing) || !waitingGate || !stations.portals.containsKey(dim))return false;
        crossing=null; waitingGate=false; goals=null; flight.stop();
        exit=pos(stations.portals.get(dim).exit()); portalTicks=0; portalCooldown=350;
        clearRoute(); cooldown=15; log.accept("Aangekomen • "+dim);return true;
    }
    final Job job;
    private final boolean mining, building;
    private final Set<BlockPos> targets = new LinkedHashSet<>();
    private final Set<BlockPos> visited = new HashSet<>();
    private List<BlockPos> goals;
    private BlockPos lastFeet;
    private int stationary, travelTicks, hold, ackTicks, cooldown, sequence=-1, settle, initialSlot;
    private boolean scanned, digging, acknowledged,verifyLayer;
    private BlockPos current,unconfirmed,returnPoint,previousBlock;
    /** A break the server has not confirmed yet. */
    private static final class Break {
        final BlockState was;int age;boolean gone,solid;
        Break(BlockState was){this.was=was;}
    }
    private final Map<BlockPos,Break> pending=new HashMap<>();
    // Shared by the pieces of a large area: what this server accepts.
    private static final Pace PACE=new Pace();
    private int sinceHit;
    // Blocks the server put back behind the player: done at the end of the
    // layer, so the bot does not turn around for each one.
    private final Set<BlockPos> later=new LinkedHashSet<>();
    private final Map<BlockPos,Integer> returned=new HashMap<>();
    int total, done, itemsPicked;
    private long activeNanos,clock;
    double rate(){return activeNanos<=0 ? 0 : done*1_000_000_000d/activeNanos;}
    // Count actual server pickup events in the selection, including merged
    // item stacks, independently of storage and inventory exchanges.
    void recordPickup(int player,int item,int count){
        if(!mining || !scanned || clock==0 || count<=0 || mc.player==null || player!=mc.player.getId()
                || !dimension.equals(Stations.dim(mc)))return;
        if(mc.level.getEntity(item) instanceof ItemEntity e && supplies.isDrop(e.getItem())
                && new AABB(pos(job.a())).minmax(new AABB(pos(job.b()))).inflate(1.6).contains(e.position()))
            itemsPicked+=count;
    }
    String info = "Voorbereiden";

    Work(Minecraft mc, Walker ground, Flight flight, Stations stations, Job job, String dimension, Consumer<String> log, Atlas atlas,Runnable save) {
        this.stations=stations;this.flight=flight;this.ground=ground;this.log=log;this.dimension=dimension;
        storage=job.type()==Job.Kind.DEPOT;
        this.supplies=job.type()==Job.Kind.MINE || storage || job.type()==Job.Kind.PROOF?new Supplies(mc,stations,log,job):null;
        depot=job.depot()>0?new Depot(mc,stations,supplies,job,dimension,atlas,save,log):null;
        if(storage)total=job.depot()+1;
        this.walker=stations.fly?flight:ground;
        this.mc=mc; this.job=job;
        mining=job.type()==Job.Kind.MINE;
        building=job.type()==Job.Kind.BUILD;
        initialSlot=mc.player.getInventory().getSelectedSlot();
        if(job.type()==Job.Kind.WAIT) total=job.seconds()*20;
    }
    static BlockPos pos(Job.Pos p) { return new BlockPos(p.x(),p.y(),p.z()); }
    static String id(BlockState s) { return BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(); }
    private BlockState state(BlockPos p) { return mc.level.getBlockState(p); }
    private boolean matches(BlockPos p) {
        if(!mining) return id(state(p)).equals("minecraft:"+job.block());
        return minable(job,stations,state(p));
    }
    /** What a mining job takes: the chosen kind, or every block in "all",
     *  never a blacklisted one. Blocks with contents and unbreakable blocks
     *  are always left alone. */
    static boolean minable(Job job,Stations stations,BlockState s){
        String kind=id(s);
        if(!kind.startsWith("minecraft:"))return false;
        String key=kind.substring(10);
        if(stations.blacklist.contains(key))return false;
        return switch(job.block()){
            case "all" -> !s.isAir() && s.getFluidState().isEmpty() && !s.hasBlockEntity() && s.getBlock().defaultDestroyTime()>=0;
            case "terrain" -> Job.TERRAIN.contains(key);
            default -> key.equals(job.block());
        };
    }
    private static void check(boolean ok, String error) {
        if(!ok) throw new IllegalStateException(error);
    }
    boolean ownsBreak() { return digging; }
    void ack(int seq) { if(depot!=null)depot.ack(seq);if (sequence>=0 && seq>=sequence) acknowledged=true; }
    void verified(BlockPos p,BlockState s){
        var b=pending.get(p);
        if(b!=null){b.gone=s.isAir() || !s.equals(b.was);b.solid=!b.gone;}
    }
    private int counter() {
        return ((PredictionMixin)mc.level).autopilot$predictions().currentSequence();
    }
    private void stopDigging() {
        if (digging && mc.gameMode!=null && mc.player!=null && mc.level!=null) mc.gameMode.stopDestroyBlock();
        digging=false;
    }
    private void clearRoute(){
        if(goals!=null && walker!=null) walker.stop();
        goals=null; stationary=travelTicks=0;steps.clear();approach=null;
    }
    /** Hand the main hand to the meal for a moment. */
    void meal(){flight.halt();stopDigging();hold=0;if(stations.fly)flight.control();}
    void suspend() {
        clock=0;
        try {
            clearRoute();
            if(depot!=null)depot.suspend();
            if(supplies!=null) supplies.suspend();
            flight.release();
            crossing=null;waitingGate=false;
        } finally {
            goals=null; stationary=travelTicks=hold=ackTicks=settle=0; lastFeet=null;
            stopDigging();
            flight.dig(null);
            if((building || mining || storage || job.type()==Job.Kind.PROOF) && mc.player!=null) mc.player.getInventory().setSelectedSlot(initialSlot);
            if(sequence<0) current=null;
            cooldown=0; visited.clear(); pending.clear(); fill=null;
            if(restock!=null){try{endRestock();}catch(RuntimeException ignored){restock=null;}}
            if(boxStage==2){boxStage=1;boxTicks=0;boxMenu=null;}
        }
    }
    // Only logical task state survives a broken connection. Drop packet
    // numbers, screen references, entity IDs and all movement commands.
    void disconnected(BlockPos feet) {
        clock=0;
        try{clearRoute();}catch(RuntimeException|LinkageError ex){goals=null;}
        flight.release();flight.dig(null);
        if(supplies!=null)supplies.disconnected();
        if(depot!=null)depot.disconnected();
        if(current!=null && (sequence>=0 || digging))unconfirmed=current;
        sequence=-1;acknowledged=digging=collecting=false;
        current=workStart=lastFeet=pickupPos=null;
        ackTicks=hold=cooldown=settle=pickupWait=layerWait=0;
        lost.clear();visited.clear();pending.clear();later.clear();corner=null;fill=null;restock=null;restockMenu=null;restockStage=0;
        if(boxStage==2){boxStage=1;boxTicks=0;boxMenu=null;}
        verifyLayer=scanned;
        if(!inPortal() && exit==null && job.type()!=Job.Kind.WALK && job.type()!=Job.Kind.WAIT)
            returnPoint=feet.immutable();
        info="Verbinding verbroken. Voortgang bewaard.";
    }
    void connected(boolean arrivedThroughGate) {
        if(!arrivedThroughGate){waitingGate=false;crossing=null;}
        else returnPoint=null;
        info="Wereld en voortgang controleren";
    }
    private void verifyProgress(){
        if(!verifyLayer)return;
        // An ack from the old connection is no longer meaningful. Check the
        // live chunk before replaying or counting any unfinished interaction.
        if(unconfirmed!=null && mc.level.hasChunkAt(unconfirmed)){
            if(mining ? state(unconfirmed).isAir() : matches(unconfirmed)){
                current=unconfirmed;completedBlock();
            }
            unconfirmed=null;
        }
        if(mining && layer>=survey.bottom){
            survey.refresh(mc.level,layer,skipped);
            targets.removeIf(q->mc.level.hasChunkAt(q) && !matches(q));
            var first=new BlockPos(survey.x,layer,survey.z);
            for(BlockPos b:BlockPos.betweenClosed(first,first.offset(survey.width-1,0,survey.depth-1)))
                if(mc.level.hasChunkAt(b) && matches(b) && !skipped.contains(b))targets.add(b.immutable());
        } else if(building) {
            targets.removeIf(q->mc.level.hasChunkAt(q) && matches(q));
        }
        verifyLayer=false;
        log.accept("Voortgang gecontroleerd • "+done+" van "+total);
    }
    private void beginWalk(List<BlockPos> candidates) {
        walker=stations.fly?flight:ground;
        check(walker!=null,"Buiten bereik. Loop dichterbij of installeer Baritone.");
        check(!candidates.isEmpty(),"Geen veilige werkplek gevonden. Ga zelf dichterbij.");
        goals=candidates;steps.clear();approach=null;
        travelTicks=stationary=0;
        lastFeet=Flight.feet(mc.player);
        walker.begin(goals);
        if(walker==flight)flight.drive();
    }
    // Centre of a work area that is not loaded yet, while flying there.
    private BlockPos approach;
    private boolean arrived() {
        BlockPos here=Flight.feet(mc.player);
        boolean reached=walker==flight ? flight.drive() : goals.contains(here) && mc.player.onGround();
        if(walker==flight){var news=flight.news();if(news!=null)log.accept(news);}
        if (reached) {
            walker.stop(); goals=null;
            cooldown=walker==flight?0:3;
            return true;
        }
        check(++travelTicks < 20*900, "Reizen duurt langer dan 15 minuten.");
        if (!here.equals(lastFeet)) { lastFeet=here; stationary=0; }
        check(++stationary < 20*25, "Geen beweging gedurende 25 seconden.");
        check(travelTicks<12 || walker.running(), "Baritone heeft geen begaanbare route gevonden.");
        info=walker==flight && flight.following()?"Volgt je opgenomen route • nog "+flight.trailLeft()+" punten"
            :"Onderweg naar "+goals.getFirst().toShortString();
        return false;
    }
    private void scan() {
        targets.clear();
        if(mining){
            survey=new Survey(job,mc.level);
            layer=survey.top;
        }
        for(BlockPos tmp:BlockPos.betweenClosed(pos(job.a()),pos(job.b()))) {
            BlockPos p=tmp.immutable();
            check(mc.level.hasChunkAt(p),"Gebied is niet helemaal geladen. Ga dichterbij.");
            check(mc.level.getWorldBorder().isWithinBounds(p),"Selectie buiten de wereldgrens.");
            if(mining) {
                if(matches(p)) scannedTotal++;
            } else if(!matches(p)) {
                check(state(p).isAir(),"Bouwplek bezet op "+p.toShortString()+". Er wordt niets overschreven.");
                targets.add(p);
            }
        }
        total=mining?scannedTotal:targets.size(); scanned=true;
        if(mining) loadLayer();
        log.accept("Selectie geladen • "+total+" doelblokken");
    }

    private void loadLayer(){
        while(layer>=survey.bottom){
            survey.refresh(mc.level,layer,skipped);
            var first=new BlockPos(survey.x,layer,survey.z);
            for(BlockPos tmp:BlockPos.betweenClosed(first,first.offset(survey.width-1,0,survey.depth-1))) {
                if(mc.level.hasChunkAt(tmp) && matches(tmp) && !skipped.contains(tmp)) targets.add(tmp.immutable());
            }
            if(!targets.isEmpty()) {
                layerSwept=false;
                pair=false;
                if(!firstLayer && layer-1>=survey.bottom){
                    // No room above the first layer, e.g. under the Nether
                    // roof: stand one lower and clear both layers together,
                    // two blocks high, row by row. Afterwards go on normally.
                    int blocked=0;
                    for(var t:targets){var up=state(t.above());if(!up.isAir() && up.getFluidState().isEmpty())blocked++;}
                    if(blocked*2>targets.size()){
                        pair=true;
                        var low=new BlockPos(survey.x,layer-1,survey.z);
                        for(BlockPos tmp:BlockPos.betweenClosed(low,low.offset(survey.width-1,0,survey.depth-1)))
                            if(mc.level.hasChunkAt(tmp) && matches(tmp) && !skipped.contains(tmp)) targets.add(tmp.immutable());
                        log.accept("Geen ruimte boven laag "+layer+" • lagen "+layer+" en "+(layer-1)+" samen, 2 hoog");
                    }
                }
                firstLayer=true;
                strip=Strip.near(survey.x,survey.z,survey.width,survey.depth,mc.player.getBlockX(),mc.player.getBlockZ());
                sweeping=stations.fly && targets.size()>=4 && targets.size()*3>=survey.width*survey.depth;
                steps.clear();
                log.accept("Laag "+layer+" • "+targets.size()+" blokken");return;}
            layer--; passes=0;
        }
    }
    private boolean nextLayer(){
        if(layer<survey.bottom || !targets.isEmpty())return false;
        info="Laag "+layer+" controleren";
        if(++layerWait<4 || layerWait<60 && falling())return true;
        layerWait=0;
        survey.refresh(mc.level,layer,skipped);
        if(++passes>2) {layer--;passes=0;}
        loadLayer();
        total=Math.max(total,done+targets.size());
        return true;
    }
    private boolean falling(){
        var zone=new AABB(pos(job.a())).minmax(new AABB(pos(job.b()))).inflate(1.0,4.0,1.0);
        for(var e:mc.level.entitiesForRendering()) if(e instanceof net.minecraft.world.entity.item.FallingBlockEntity
                && zone.contains(e.position()))return true;
        return false;
    }
    /** Return the actual vanilla hit or null. No interaction through walls or liquids. */
    private BlockHitResult line(Vec3 eye, Vec3 point, BlockPos expected, Direction face) {
        if(eye.distanceTo(point)>mc.player.blockInteractionRange()-.06) return null;
        var hit=mc.level.clip(new ClipContext(eye,point,ClipContext.Block.OUTLINE,
                ClipContext.Fluid.ANY,mc.player));
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(expected)
            && (face==null || hit.getDirection()==face) ? hit : null;
    }
    private BlockHitResult findHit(Vec3 eye, BlockPos p) {
        Vec3 center=Vec3.atCenterOf(p);
        if(eye.distanceToSqr(center)>36) return null;
        if(mining) {
            BlockHitResult hit=line(eye,center,p,null);
            if(hit!=null) return hit;
            for(Direction d:Direction.values()) {
                Vec3 end=center.add(d.getStepX()*.49,d.getStepY()*.49,d.getStepZ()*.49);
                if((hit=line(eye,end,p,d))!=null) return hit;
            }
        } else {
            for(Direction d:Direction.values()) {
                BlockPos support=p.relative(d);
                var s=state(support);
                if(!Job.MATERIALS.contains(id(s).replace("minecraft:","")) || s.hasBlockEntity()
                        || !s.isCollisionShapeFullBlock(mc.level,support) || !s.getFluidState().isEmpty()) continue;
                Vec3 end=center.add(d.getStepX()*.51,d.getStepY()*.51,d.getStepZ()*.51);
                var hit=line(eye,end,support,d.getOpposite());
                if (hit!=null) return hit;
            }
        }
        return null;
    }
    private boolean safeToRemove(BlockPos p) {
        if(state(p).hasBlockEntity() || mc.player.getBoundingBox().move(0,-.1,0).intersects(new AABB(p))) return false;
        return safeToRemoveExceptFeet(p);
    }
    private boolean available(BlockPos p) {
        return mining ? safeToRemove(p) : !mc.player.getBoundingBox().intersects(new AABB(p));
    }
    private boolean canStand(BlockPos f) {
        if (visited.contains(f) || !mc.level.hasChunkAt(f) || !mc.level.getWorldBorder().isWithinBounds(f)
                || (!stations.fly && targets.contains(f.below())) || (building && (targets.contains(f)||targets.contains(f.above())))) return false;
        if(stations.fly) return flight.safe(f);
        return state(f).isAir() && state(f.above()).isAir()
                && state(f.below()).isCollisionShapeFullBlock(mc.level,f.below())
                && state(f.below()).getBlock()!=Blocks.MAGMA_BLOCK;
    }
    private void relocate(List<BlockPos> remaining) {
        visited.add(Flight.feet(mc.player));
        if(mining && (visited.size()>4 || (!stations.fly && ground==null))) {skip(remaining.getFirst(),"buiten bereik");return;}
        check(visited.size()<=5, "Geen bereikbare werkplek. Kies een andere positie.");
        walker=stations.fly?flight:ground;
        check(walker!=null,"Buiten bereik. Loop dichterbij of installeer Baritone.");
        var candidates=new LinkedHashSet<BlockPos>();
        for(BlockPos p:remaining.subList(0,Math.min(remaining.size(),8))) {
            if(mining && !safeToRemoveExceptFeet(p))continue;
            for (var tmp:BlockPos.betweenClosed(p.offset(-3,-2,-3),p.offset(3,1,3))) {
                if(!canStand(tmp)) continue;
                // Never pick a spot on top of the block that must go next:
                // the bot would arrive, be unable to break it and wander off.
                if(mining && tmp.below().equals(p)) continue;
                Vec3 eye=Vec3.atBottomCenterOf(tmp).add(0,1.62,0);
                if(findHit(eye,p)!=null) candidates.add(tmp.immutable());
            }
            if(!candidates.isEmpty()) break;
        }
        if(mining && candidates.isEmpty()) {skip(remaining.getFirst(),"geen veilige positie"); return;}
        check(!candidates.isEmpty(),"Onbereikbaar of onveilig. Controleer steunblokken, water, lava en kisten.");
        // Score positions once. Avoid a one-block move for every column:
        // prefer spots with multiple visible neighbours within tool reach.
        if(mining && stations.fly){
            BlockPos start=Flight.feet(mc.player);
            var cells=new ArrayList<>(candidates);
            cells.sort(Comparator.comparingDouble(t->t.distSqr(start)));
            BlockPos best=cells.getFirst();
            // Rate a spot by the next cells of the strip it can reach, so the
            // bot positions itself along the row instead of near any block.
            var cluster=strip.front(targets,BlockPos::getX,BlockPos::getZ,8);
            double min=Double.MAX_VALUE;
            for(var cell:cells.subList(0,Math.min(56,cells.size()))){
                Vec3 eye=Vec3.atBottomCenterOf(cell).add(0,1.62,0);
                int reach=0;
                for(var q:cluster){
                    if(!cell.below().equals(q) && line(eye,Vec3.atCenterOf(q),q,null)!=null)reach++;
                }
                boolean floor=state(cell.below()).isCollisionShapeFullBlock(mc.level,cell.below());
                // Like a player: stand in the cleared part of the layer, on
                // the next layer, with the blocks to mine at body height. The
                // drops then land at the feet and are picked up while walking.
                double score=Math.sqrt(cell.distSqr(start))-.38*reach
                    -(floor?1.35:0)-(floor && cell.getY()==standY()?4:0);
                if(score<min){min=score;best=cell;}
            }
            beginWalk(List.of(best));
        }else beginWalk(candidates.stream().sorted(Comparator.comparingDouble(t->t.distSqr(Flight.feet(mc.player)))).limit(10).toList());
    }
    private boolean safeToRemoveExceptFeet(BlockPos p) {
        for(Direction d:Direction.values()) {
            var n=p.relative(d);
            if(!mc.level.hasChunkAt(n) || !state(n).getFluidState().isEmpty() || (d==Direction.UP && state(n).hasBlockEntity())) return false;
        }
        return !(state(p.above()).getBlock() instanceof FallingBlock);
    }
    /** Only the very next cell of the strip: the block right in front. */
    static final int FRONT=1;
    private void choose() {
        Vec3 eye=mc.player.getEyePosition();
        if(mining){
            // Strictly follow the serpentine of this layer: row by row from
            // the nearest corner. Only the first few open cells may be taken,
            // so the bot never jumps to a random visible block elsewhere.
            var front=strip.front(targets,BlockPos::getX,BlockPos::getZ,FRONT);
            for(var p:front) {
                if(!mc.level.hasChunkAt(p)) continue;
                // The server finished this one after all.
                if(state(p).isAir()){targets.remove(p);done++;return;}
                if(!matches(p)){skip(p,"al veranderd");return;}
                if(!safeToRemoveExceptFeet(p)){
                    // Water or lava next to the block: cover it with a block
                    // from the inventory first, then mine.
                    for(Direction d:Direction.values()){
                        var n=p.relative(d);
                        if(mc.level.hasChunkAt(n) && fillable(n) && !unfilled.contains(n)){fluids.add(n.immutable());return;}
                    }
                    skip(p,"onveilig");return;
                }
                if(available(p) && findHit(eye,p)!=null) {current=p; hold=0; return;}
            }
            workStart=front.getFirst();
            relocate(front);
            return;
        }
        var remaining=new ArrayList<BlockPos>();
        BlockPos closest=null;double near=Double.MAX_VALUE;
        for(var p:targets) {
            double d=eye.distanceToSqr(p.getX()+.5,p.getY()+.5,p.getZ()+.5);
            if(d<near) {closest=p;near=d;}
            if(d<=36) remaining.add(p);
        }
        if(remaining.isEmpty()) remaining.add(closest);
        remaining.sort(Comparator.comparingDouble(p->eye.distanceToSqr(Vec3.atCenterOf(p))));
        for(var p:remaining) {
            if(mc.level.hasChunkAt(p) && available(p) && findHit(eye,p)!=null) {
                current=p; hold=0; return;
            }
        }
        workStart=remaining.getFirst();
        relocate(remaining);
    }
    private void completedBlock(){
        if(targets.remove(current))done++;
        previousBlock=current;
        if(mining && stations.fly && current.getY()==standY()){
            sinceBreak=0;
            // A block that came back is mined again on the way: keep walking
            // to the front of the line, not back to this cell.
            if(steps.isEmpty() || index(current)>=index(steps.peekLast())){
                if(steps.size()>=4)steps.removeFirst();
                steps.addLast(current);
            }
        }
        if(mining && done%8==0)survey.refresh(mc.level,layer,skipped);
        current=null;visited.clear();digging=false;hold=0;
    }
    private void skip(BlockPos p,String reason){
        stopDigging(); targets.remove(p);skipped.add(p);visited.clear();current=null;workStart=null;
        if(skipped.size()<=6 || skipped.size()%100==0) log.accept("Overgeslagen • "+p.toShortString()+" • "+reason);
    }
    private boolean relocateDimension(String wanted) {
        String here=Stations.dim(mc);
        if(here.equals(wanted)) return false;
        check(stations.fly && stations.portals.containsKey(here) && stations.portals.containsKey(wanted),
            "Registreer beide kanten van het portaal en zet vliegen aan.");
        if(portalCooldown>0) {info="Portaal afkoelen • "+(1+portalCooldown/20)+" s";return true;}
        BlockPos door=pos(stations.portals.get(here).gate());
        // Only judge the portal from close by. Far away, at the edge of the
        // render distance, the chunk may not be complete yet: fly there first.
        if(mc.level.hasChunkAt(door) && Flight.feet(mc.player).distSqr(door)<=12*12
                && state(door).getBlock()!=Blocks.NETHER_PORTAL){
            BlockPos near=null;
            for(var p:BlockPos.betweenClosed(door.offset(-4,-3,-4),door.offset(4,3,4)))
                if(state(p).getBlock()==Blocks.NETHER_PORTAL && (near==null || p.distSqr(door)<near.distSqr(door)))near=p.immutable();
            check(near!=null,"Portaal bij "+door.toShortString()+" is niet actief. Steek het opnieuw aan.");
            door=near;
        }
        if(!waitingGate) {
            crossing=wanted;
            flight.gate(door);
            if(!Flight.feet(mc.player).equals(door)){beginWalk(List.of(door));return true;}
            waitingGate=true;portalTicks=0;
        }
        info="In portaal naar "+wanted;
        check(++portalTicks<320,"Portaal reageert niet.");
        return true;
    }
    private boolean pickup(){
        if(mc.player.getInventory().getFreeSlot()<0 || !stations.fly && ground==null)return false;
        var zone=new AABB(pos(job.a())).minmax(new AABB(pos(job.b()))).inflate(1.6);
        ItemEntity closest=null;double distance=Double.MAX_VALUE;
        boolean settlingDrop=false;
        for(var ent:mc.level.entitiesForRendering()) {
            if(!(ent instanceof ItemEntity item) || !item.isAlive() || !zone.contains(item.position())
                    || !supplies.isDrop(item.getItem()) || lost.contains(item.getId()))continue;
            var p=item.blockPosition();
            if(!item.onGround() && settle<15 && !item.isInLava() && !item.isOnFire() && !item.isInWater()){
                settlingDrop=true;continue;
            }
            if(item.isInLava() || item.isOnFire() || !item.onGround() || item.isInWater()
                    || state(p.below()).getBlock()==Blocks.MAGMA_BLOCK || !canStand(p) && !p.equals(Flight.feet(mc.player))){
                if(lost.add(item.getId())) lostDrops++;
                continue;
            }
            double d=item.distanceToSqr(mc.player);
            if(d<distance) {distance=d;closest=item;}
        }
        if(closest==null)return settlingDrop;
        dropId=closest.getId();pickupPos=closest.blockPosition();pickupWait=0;collecting=true;
        if(!Flight.feet(mc.player).equals(pickupPos)) beginWalk(List.of(pickupPos));
        return true;
    }
    private boolean dropTick(){
        var e=mc.level.getEntity(dropId);
        if(e==null || !e.isAlive() || e.isInLava() || e.isOnFire() || e.isInWater() || !e.blockPosition().equals(pickupPos) || ++pickupWait>100) {
            if(e!=null && e.isAlive() && (e.isInLava() || e.isOnFire() || e.isInWater() || pickupWait>100)
                && lost.add(dropId))lostDrops++;
            collecting=false;clearRoute();return false;
        }
        if(goals!=null) arrived();
        else if(pickupWait>16){if(lost.add(dropId)) lostDrops++;collecting=false;}
        info="Drops ophalen";return true;
    }
    boolean recover(String reason){
        if(job.type()==Job.Kind.PROOF && spot!=null && routeFails<8 && (reason.contains("doorgang") || reason.contains("Obstakel")
                || reason.contains("vliegroute") || reason.contains("beweging") || reason.contains("tegen") || reason.contains("Landen")
                || reason.contains("Tunnel") || reason.contains("zicht"))){
            // Unreachable spawn spot: try once more, then skip it and go on.
            clearRoute();stopDigging();hold=0;routeFails++;
            if(proofTries.merge(spot,2,Integer::sum)>=4)dropSpot(spot,reason);
            cooldown=10;return true;
        }
        // Stuck everywhere: wait the normal 10 s, then keep skipping spots.
        if(job.type()==Job.Kind.PROOF && routeFails>=8)routeFails=4;
        if(!mining && !storage)return false;
        clearRoute();stopDigging();
        if(!inPortal() && exit==null && supplies.canResume(Stations.dim(mc),Flight.feet(mc.player)))return true;
        if(depot!=null && !depot.done() && depot.fail(reason)){
            crossing=null;waitingGate=false;return true;
        }
        if(collecting){collecting=false;if(lost.add(dropId))lostDrops++;return true;}
        if(supplies.busy() && supplies.skipStorage(reason)) {
            crossing=null; waitingGate=false;return true;
        }
        if(current!=null && sequence<0 && (reason.contains("zicht") || reason.contains("weigert") || reason.contains("positie")
           || reason.contains("veranderd") || reason.contains("bereik") || reason.contains("breekt niet") || reason.contains("weigerde"))) {
            if(tries.merge(current,1,Integer::sum)>=(reason.contains("weigerde")?5:2)) skip(current,reason);
            current=null;cooldown=3;return true;
        }
        if(workStart!=null && !supplies.busy() && !inPortal() && exit==null && targets.contains(workStart)) {
            skip(workStart,reason);return true;
        }
        return false;
    }
    private void selectBlock() {
        var inv=mc.player.getInventory();
        for(int i=0;i<9;i++) {
            var stack=inv.getItem(i);
            if(!stack.isEmpty() && stack.getItem() instanceof BlockItem item
                    && id(item.getBlock().defaultBlockState()).equals("minecraft:"+job.block())) {
                inv.setSelectedSlot(i); return;
            }
        }
        throw new IllegalStateException("Zet "+job.block()+" in de hotbar en hervat.");
    }
    private void use(BlockHitResult hit) {
        var player=mc.player;
        var held=player.getMainHandItem();
        Vec3 delta=hit.getLocation().subtract(player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
        float y=Steering.turn(player.getYRot(),yaw,44),x=Steering.turn(player.getXRot(),pitch,38);
        player.setYRot(y);player.setXRot(x);
        if(Math.abs(Steering.turn(y,yaw,180)-y)>.6 || Math.abs(x-pitch)>.6)return;
        if(++hold<2 && !mining)return;
        check(hold<=240,"Blok breekt niet. Controleer je tool of bouwrechten.");
        check(player.isWithinBlockInteractionRange(hit.getBlockPos(),0),"Doel buiten bereik.");
        int before=counter();var was=state(current);
        if(mining) {
            check(player.hasCorrectToolForDrops(state(current)), "Pak het juiste gereedschap en hervat.");
            check(!held.isDamageableItem() || held.getMaxDamage()-held.getDamageValue()>Math.max(3,held.getMaxDamage()/10),
                "Gereedschap bijna stuk. Repareer of wissel het.");
            digging=true;
            boolean hitBlock=hold==1 ? mc.gameMode.startDestroyBlock(current,hit.getDirection())
                : mc.gameMode.continueDestroyBlock(current,hit.getDirection());
            check(hitBlock,"Minecraft weigert het blok te breken.");
            player.swing(InteractionHand.MAIN_HAND,held.getAttackAnimation(),false);
        } else {
            var ctx=new BlockPlaceContext(player,InteractionHand.MAIN_HAND,held,hit);
            check(ctx.getClickedPos().equals(current) && ctx.canPlace() && state(current).isAir(),"Onveilige plaatsing afgebroken.");
            var anim=held.getAttackAnimation();
            var result=mc.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
            check(result.consumesAction(),"Plaatsing geweigerd. Controleer positie en steunvlak.");
            player.swing(InteractionHand.MAIN_HAND,anim,false);
        }
        // A line of blocks goes on at once; Break keeps track of the server.
        if(mining && counter()!=before && state(current).isAir()){
            pending.put(current,new Break(was));sinceHit=0;completedBlock();return;
        }
        // Never count a locally predicted block as complete. Wait for vanilla's
        // acknowledgement of the interaction, and check the reconciled state.
        if(building || state(current).isAir() || !mc.gameMode.isDestroying() && counter()!=before) {
            check(counter()!=before,"Geen bevestigingsnummer ontvangen.");
            sequence=counter(); acknowledged=false; ackTicks=0; digging=false;
        }
    }
    // ---- Covering liquids -------------------------------------------------
    // Water can form new sources, so all water in the layer is replaced by a
    // block before mining starts. Lava (and water) next to a block that must
    // go is covered on demand.
    private final Set<BlockPos> fluids=new LinkedHashSet<>(), unfilled=new HashSet<>();
    private final Map<BlockPos,Integer> fillTries=new HashMap<>();
    private BlockPos fill;
    private int fillTicks;
    private boolean fillable(BlockPos q){
        var s=state(q);
        return s.getBlock() instanceof LiquidBlock && !s.getFluidState().isEmpty();
    }
    private boolean inArea(BlockPos q){
        return q.getX()>=survey.x && q.getX()<survey.x+survey.width && q.getZ()>=survey.z && q.getZ()<survey.z+survey.depth;
    }
    private BlockPos nextFluid(){
        fluids.removeIf(q->!mc.level.hasChunkAt(q) || !fillable(q) || unfilled.contains(q));
        var box=mc.player.getBoundingBox();
        for(var q:fluids) if(!box.intersects(new AABB(q))) return q;
        var first=new BlockPos(survey.x,layer,survey.z);
        BlockPos best=null;double near=Double.MAX_VALUE;
        for(var b:BlockPos.betweenClosed(first,first.offset(survey.width-1,0,survey.depth-1))){
            if(!mc.level.hasChunkAt(b) || unfilled.contains(b) || !state(b).getFluidState().is(FluidTags.WATER) || !fillable(b)
                || box.intersects(new AABB(b)))continue;
            double d=b.distSqr(Flight.feet(mc.player));
            if(d<near){near=d;best=b.immutable();}
        }
        return best;
    }
    private static boolean support(String key){
        return Job.TERRAIN.contains(key) || Job.MATERIALS.contains(key) || key.endsWith("_planks") || key.equals("bedrock")
            || key.equals("nether_bricks") || key.equals("cobblestone") || key.equals("cobbled_deepslate");
    }
    private BlockHitResult fillHit(Vec3 eye,BlockPos q){
        for(Direction d:Direction.values()){
            BlockPos on=q.relative(d);var s=state(on);
            // Only plain blocks: clicking a door, chest or lever would use it.
            if(!s.isCollisionShapeFullBlock(mc.level,on) || !s.getFluidState().isEmpty() || s.hasBlockEntity()
                || !support(id(s).replace("minecraft:","")))continue;
            Vec3 end=Vec3.atCenterOf(q).add(d.getStepX()*.51,d.getStepY()*.51,d.getStepZ()*.51);
            if(eye.distanceTo(end)>mc.player.blockInteractionRange()-.06)continue;
            var hit=mc.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,mc.player));
            if(hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(on) && hit.getDirection()==d.getOpposite())return hit;
        }
        return null;
    }
    /** A hotbar slot with a plain filler block, or -1. Prefers mined material. */
    private int filler(){
        var inv=mc.player.getInventory();int best=-1,score=0;
        for(int i=0;i<36;i++){
            var st=inv.getItem(i);
            if(st.isEmpty() || !(st.getItem() instanceof BlockItem item) || !st.getComponentsPatch().isEmpty())continue;
            var b=item.getBlock();var ds=b.defaultBlockState();
            if(b instanceof FallingBlock || ds.hasBlockEntity() || !ds.isCollisionShapeFullBlock(mc.level,BlockPos.ZERO))continue;
            if(!support(id(ds).replace("minecraft:","")))continue;
            int sc=(supplies.isDrop(st)?4:2)+(i<9?1:0);
            if(sc>score){score=sc;best=i;}
        }
        return best<0?-1:supplies.toHotbar(best);
    }
    private void giveUp(BlockPos q,String why){
        unfilled.add(q);fluids.remove(q);fill=null;
        if(unfilled.size()<=6)log.accept("Vloeistof niet afgedekt • "+q.toShortString()+" • "+why);
    }
    private boolean fillTick(){
        if(fill!=null){
            if(!mc.level.hasChunkAt(fill) || state(fill).getFluidState().isEmpty()){
                var q=fill;fill=null;fluids.remove(q);
                if(inArea(q) && q.getY()==layer && matches(q) && !skipped.contains(q)){targets.add(q.immutable());total++;}
                return true;
            }
            if(++fillTicks<8)return true;
            if(fillTicks>40){giveUp(fill,"plaatsing niet bevestigd");return true;}
        }
        BlockPos q=fill!=null?fill:nextFluid();
        if(q==null)return false;
        info="Vloeistof afdekken op "+q.toShortString();
        var hit=fillHit(mc.player.getEyePosition(),q);
        if(hit==null){
            if(fillTries.merge(q,1,Integer::sum)>3){giveUp(q,"geen plek om te plaatsen");return true;}
            var spots=new ArrayList<BlockPos>();
            for(var t:BlockPos.betweenClosed(q.offset(-3,-2,-3),q.offset(3,1,3))){
                if(!mc.level.hasChunkAt(t) || (stations.fly?!flight.safe(t):!(state(t).isAir() && state(t.above()).isAir()
                    && state(t.below()).isCollisionShapeFullBlock(mc.level,t.below()))))continue;
                if(new AABB(t).inflate(.3,0,.3).expandTowards(0,1,0).intersects(new AABB(q)))continue;
                if(fillHit(Vec3.atBottomCenterOf(t).add(0,1.62,0),q)!=null)spots.add(t.immutable());
            }
            if(spots.isEmpty() || !stations.fly && ground==null){giveUp(q,"geen plek om te plaatsen");return true;}
            var here=Flight.feet(mc.player);
            spots.sort(Comparator.comparingDouble(t->t.distSqr(here)));
            beginWalk(spots.subList(0,Math.min(10,spots.size())));
            return true;
        }
        int slot=filler();
        if(slot<0){
            check(!state(q).getFluidState().is(FluidTags.WATER) || !inArea(q),
                "Geen blokken om water af te dekken. Neem bijvoorbeeld cobblestone of netherrack mee en hervat.");
            giveUp(q,"geen blokken in de inventory");return true;
        }
        var player=mc.player;
        player.getInventory().setSelectedSlot(slot);
        Vec3 delta=hit.getLocation().subtract(player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
        float y=Steering.turn(player.getYRot(),yaw,44),x=Steering.turn(player.getXRot(),pitch,38);
        player.setYRot(y);player.setXRot(x);
        if(Math.abs(Steering.turn(y,yaw,180)-y)>.6 || Math.abs(x-pitch)>.6)return true;
        var held=player.getMainHandItem();
        var ctx=new BlockPlaceContext(player,InteractionHand.MAIN_HAND,held,hit);
        if(!ctx.getClickedPos().equals(q) || !ctx.canPlace()){giveUp(q,"plaatsen niet mogelijk");return true;}
        var anim=held.getAttackAnimation();
        var result=mc.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
        if(!result.consumesAction()){giveUp(q,"plaatsing geweigerd");return true;}
        player.swing(InteractionHand.MAIN_HAND,anim,false);
        fill=q;fillTicks=0;hold=0;
        return true;
    }
    // ---- Spawnproofing ----------------------------------------------------
    private Proof proof;
    private int proofPasses, placeWait;
    private BlockPos spot;
    private final Set<BlockPos> proofTodo=new LinkedHashSet<>(), proofFailed=new HashSet<>();
    private final Map<BlockPos,Integer> proofTries=new HashMap<>();
    private boolean inZone(BlockPos p){
        for(var z:stations.zones)if(z.contains(dimension,p))return true;
        return false;
    }
    /** Tunnel only through natural blocks, never into a farm, never next to a liquid. */
    private boolean diggable(BlockPos q){
        if(!mc.level.hasChunkAt(q) || inZone(q))return false;
        var s=state(q);
        String key=id(s).replace("minecraft:","");
        if(s.hasBlockEntity() || !s.getFluidState().isEmpty() || s.getBlock().defaultDestroyTime()<0 || s.getBlock().defaultDestroyTime()>20
            || !Job.TERRAIN.contains(key) || stations.blacklist.contains(key))return false;
        for(Direction d:Direction.values())
            if(!state(q.relative(d)).getFluidState().isEmpty())return false;
        return !(state(q.above()).getBlock() instanceof FallingBlock);
    }
    private int coverCount(){
        var inv=mc.player.getInventory();int n=0;
        for(int i=0;i<36;i++){var st=inv.getItem(i);if(!st.isEmpty() && BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().equals(job.block()))n+=st.getCount();}
        return n;
    }
    private int coverSlot(){
        var inv=mc.player.getInventory();
        for(int i=0;i<36;i++){var st=inv.getItem(i);
            if(!st.isEmpty() && st.getComponentsPatch().isEmpty() && BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().equals(job.block()))
                return supplies.toHotbar(i);}
        return -1;
    }
    /** Clicking this block with an item would open or use it instead of placing. */
    private boolean interactive(BlockPos p){
        var s=state(p);
        return s.hasBlockEntity() || s.getMenuProvider(mc.level,p)!=null || s.is(Blocks.NOTE_BLOCK) || s.is(Blocks.RESPAWN_ANCHOR)
            || s.getBlock() instanceof DoorBlock || s.getBlock() instanceof TrapDoorBlock || s.getBlock() instanceof FenceGateBlock
            || s.getBlock() instanceof ButtonBlock || s.getBlock() instanceof LeverBlock || s.getBlock() instanceof BedBlock;
    }
    private BlockHitResult coverHit(Vec3 eye,BlockPos s){
        // Click the top of the floor, so slabs, carpets and buttons land on it.
        // Never click a chest, barrel, furnace or crafting table: use the side
        // of a plain neighbour instead, low on the face for a bottom slab.
        var floor=s.below();
        if(!interactive(floor)){
            var hit=faceHit(eye,floor,Direction.UP,new Vec3(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5));
            if(hit!=null)return hit;
        }
        for(Direction d:Direction.Plane.HORIZONTAL){
            var side=s.relative(d);
            if(interactive(side) || !state(side).isFaceSturdy(mc.level,side,d.getOpposite()))continue;
            Vec3 point=Vec3.atCenterOf(s).add(d.getStepX()*.5,-.25,d.getStepZ()*.5);
            var hit=faceHit(eye,side,d.getOpposite(),point);
            if(hit!=null)return hit;
        }
        return null;
    }
    private BlockHitResult faceHit(Vec3 eye,BlockPos block,Direction face,Vec3 point){
        if(eye.distanceTo(point)>mc.player.blockInteractionRange()-.06)return null;
        Vec3 end=point.subtract(face.getStepX()*.01,face.getStepY()*.01,face.getStepZ()*.01);
        var hit=mc.level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,mc.player));
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(block) && hit.getDirection()==face ? hit : null;
    }
    private int routeFails;
    private void dropSpot(BlockPos s,String why){
        proofTodo.remove(s);proofFailed.add(s);spot=null;placeWait=0;
        if(proofFailed.size()<=6 || proofFailed.size()%50==0)log.accept("Spawnplek overgeslagen • "+s.toShortString()+" • "+why);
    }
    private void aim(Vec3 at){
        var player=mc.player;
        Vec3 delta=at.subtract(player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
        player.setYRot(Steering.turn(player.getYRot(),yaw,44));player.setXRot(Steering.turn(player.getXRot(),pitch,38));
    }
    private boolean aimed(Vec3 at){
        var player=mc.player;
        Vec3 delta=at.subtract(player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
        return Math.abs(Steering.turn(player.getYRot(),yaw,180)-player.getYRot())<=.6 && Math.abs(player.getXRot()-pitch)<=.6;
    }
    /** Break one block that blocks the tunnel. */
    private void digTick(BlockPos b){
        stationary=0;travelTicks=Math.max(0,travelTicks-1);
        if(state(b).isAir()){stopDigging();hold=0;return;}
        check(diggable(b),"Tunnel geblokkeerd bij "+b.toShortString()+". Dit blok mag niet weg.");
        if(hold==0 && !supplies.equip(b)){if(supplies.busy())clearRoute();return;}
        Vec3 eye=mc.player.getEyePosition();
        BlockHitResult hit=line(eye,Vec3.atCenterOf(b),b,null);
        for(Direction d:Direction.values()){
            if(hit!=null)break;
            hit=line(eye,Vec3.atCenterOf(b).add(d.getStepX()*.49,d.getStepY()*.49,d.getStepZ()*.49),b,d);
        }
        check(hit!=null,"Geen zicht op het tunnelblok "+b.toShortString()+".");
        info="Tunnel graven bij "+b.toShortString();
        aim(hit.getLocation());
        if(!aimed(hit.getLocation()))return;
        check(++hold<=300,"Blok breekt niet. Controleer je gereedschap.");
        digging=true;
        boolean ok=hold==1 ? mc.gameMode.startDestroyBlock(b,hit.getDirection()) : mc.gameMode.continueDestroyBlock(b,hit.getDirection());
        check(ok,"Minecraft weigert het blok te breken.");
        mc.player.swing(InteractionHand.MAIN_HAND,mc.player.getMainHandItem().getAttackAnimation(),false);
    }
    private boolean proofTick(){
        check(stations.fly,"Zet vliegen aan met V om te spawnproofen.");
        flight.dig(this::diggable);
        boolean nether=dimension.endsWith("the_nether");
        if(proof==null){
            proof=new Proof(mc.level,pos(job.a()),job.seconds(),List.copyOf(stations.zones));proofPasses++;
        }
        if(!proof.done()){
            proof.step(500);
            info="Spawnplekken zoeken • "+proof.percent()+"% • ronde "+proofPasses;
            if(!proof.done())return false;
            proofTodo.clear();
            for(var p:proof.spots)if(!proofFailed.contains(p))proofTodo.add(p);
            total=done+proofTodo.size();
            log.accept("Spawnproof ronde "+proofPasses+" • "+proofTodo.size()+" plekken • "+coverCount()+" "+job.block()+" bij je"
                +(proof.unloaded.isEmpty()?"":" • "+proof.unloaded.size()+" chunks niet geladen"));
            if(proofTodo.isEmpty()){
                if(!proof.unloaded.isEmpty() && proofPasses<6){
                    // Fly towards the centre so more of the sphere loads.
                    var c=pos(job.a());proof=null;
                    if(Flight.feet(mc.player).distSqr(c)>64 && flight.safe(c)){beginWalk(List.of(c));}
                    return false;
                }
                log.accept("Spawnproof klaar • "+done+" geplaatst • "+proofFailed.size()+" overgeslagen");
                flight.dig(null);
                return true;
            }
        }
        if(!proofTodo.isEmpty() && (boxStage>0 || restock==null && coverCount()==0) && unpackTick())return false;
        if(!proofTodo.isEmpty() && (restock!=null || coverCount()==0) && restockTick())return false;
        if(spot==null){
            if(proofTodo.isEmpty()){
                // Our own tunnels and newly loaded chunks: scan again.
                if(proofPasses<6){proof=null;return false;}
                log.accept("Spawnproof klaar • "+done+" geplaatst • "+proofFailed.size()+" overgeslagen");
                flight.dig(null);
                return true;
            }
            var here=Flight.feet(mc.player);BlockPos best=null;double near=Double.MAX_VALUE;
            for(var p:proofTodo){double d=p.distSqr(here);if(d<near){near=d;best=p;}}
            spot=best;placeWait=0;
        }
        var s=spot;
        if(!mc.level.hasChunkAt(s)){dropSpot(s,"niet geladen");return false;}
        if(!Proof.spawnable(mc.level,s,nether)){
            if(placeWait>0){done++;routeFails=0;}
            proofTodo.remove(s);spot=null;placeWait=0;return false;
        }
        if(placeWait>0){
            info="Plaatsing controleren op "+s.toShortString();
            if(++placeWait>40)dropSpot(s,"plaatsing niet bevestigd");
            return false;
        }
        info="Spawnproofen • "+s.toShortString()+" • nog "+proofTodo.size();
        var hit=coverHit(mc.player.getEyePosition(),s);
        if(hit==null){
            if(proofTries.merge(s,1,Integer::sum)>3){dropSpot(s,"geen bereikbare plek");return false;}
            var spots=new ArrayList<BlockPos>();
            for(var t:BlockPos.betweenClosed(s.offset(-3,-1,-3),s.offset(3,2,3))){
                if(!flight.safe(t) || t.equals(s) || t.equals(s.below()))continue;
                if(coverHit(Vec3.atBottomCenterOf(t).add(0,1.62,0),s)!=null)spots.add(t.immutable());
            }
            if(spots.isEmpty()){dropSpot(s,"geen plek om te staan");return false;}
            var here=Flight.feet(mc.player);
            spots.sort(Comparator.comparingDouble(t->t.distSqr(here)));
            beginWalk(spots.subList(0,Math.min(10,spots.size())));
            return false;
        }
        if(coverCount()==0 && (unpackTick() || restockTick()))return false;
        int slot=coverSlot();
        check(slot>=0,"Geen "+job.block()+" meer en geen bron met dit blok. Nog ongeveer "+proofTodo.size()+" nodig. Vul aan of zet een kist op Bron AAN en hervat.");
        var player=mc.player;
        player.getInventory().setSelectedSlot(slot);
        aim(hit.getLocation());
        if(!aimed(hit.getLocation()))return false;
        var held=player.getMainHandItem();
        var ctx=new BlockPlaceContext(player,InteractionHand.MAIN_HAND,held,hit);
        if(!ctx.getClickedPos().equals(s) || !ctx.canPlace()){dropSpot(s,"plaatsen niet mogelijk");return false;}
        var anim=held.getAttackAnimation();
        var result=mc.gameMode.useItemOn(player,InteractionHand.MAIN_HAND,hit);
        if(!result.consumesAction()){dropSpot(s,"plaatsing geweigerd");return false;}
        player.swing(InteractionHand.MAIN_HAND,anim,false);
        placeWait=1;
        return false;
    }
    // ---- Restocking spawnproof material from a nearby source chest ---------
    private Stations.Chest restock;
    private net.minecraft.world.inventory.AbstractContainerMenu restockMenu;
    private int restockStage, restockTicks, restockDelay, restockTaken;
    private final Set<Stations.Chest> restockTried=new HashSet<>();
    private boolean ownsRestock(){
        return restock!=null && restockStage>=1 && mc.player!=null && restock.matches(mc.player.containerMenu)
            && (restockMenu==null || restockMenu==mc.player.containerMenu);
    }
    private void endRestock(){
        if(ownsRestock())mc.player.closeContainer();
        restock=null;restockMenu=null;restockStage=restockTicks=restockDelay=0;
    }
    /** True while fetching cover blocks. Only chests marked Bron AAN are used. */
    private boolean restockTick(){
        if(restock==null){
            var here=Flight.feet(mc.player);
            restock=stations.chests.stream().filter(b->b.source() && b.dim().equals(dimension) && !restockTried.contains(b))
                .min(Comparator.comparingDouble(b->pos(b.stand()).distSqr(here))).orElse(null);
            if(restock==null)return false;
            restockTried.add(restock);restockStage=0;restockTaken=0;
            log.accept("Spawnproofblokken halen uit bron • "+restock.box());
        }
        if(restockStage==0){
            var stand=pos(restock.stand());
            if(!Flight.feet(mc.player).equals(stand)){info="Naar de bron voor "+job.block();beginWalk(List.of(stand));return true;}
            check(stations.valid(mc,restock) && restock.source(),"Bron gewijzigd of uitgezet.");
            flight.stop();
            Containers.open(mc,pos(restock.box()));
            restockStage=1;restockTicks=0;return true;
        }
        info="Spawnproofblokken uit de bron halen";
        check(++restockTicks<200,"Bron reageert niet.");
        var menu=mc.player.containerMenu;
        if(!restock.matches(menu) || !AutoPilot.ready(menu))return true;
        if(restockMenu==null){restockMenu=menu;restockDelay=3;return true;}
        if(restockDelay>0){restockDelay--;return true;}
        int want=proofTodo.size()+16-coverCount();
        if(want>0 && mc.player.getInventory().getFreeSlot()>=0){
            for(int i=0;i<menu.slots.size()-36;i++){
                var st=menu.getSlot(i).getItem();
                if(st.isEmpty() || !st.getComponentsPatch().isEmpty() || !menu.getSlot(i).mayPickup(mc.player)
                    || !BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().equals(job.block()))continue;
                restockTaken+=st.getCount();
                Containers.click(mc,menu,i,0,net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
                restockDelay=3;restockTicks=0;return true;
            }
        }
        if(restockTaken>0){log.accept("Uit bron • "+restockTaken+" × "+job.block());restockTried.clear();}
        endRestock();
        return coverSlot()>=0 || restockTick();
    }
    // ---- Cover blocks from a shulker box in the inventory ------------------
    // Place the box next to the player, take the blocks, break the box and
    // pick it up again.
    private BlockPos boxAt;
    private int boxStage, boxTicks, boxDelay;
    private net.minecraft.world.inventory.AbstractContainerMenu boxMenu;
    private boolean ownsBox(){
        return boxStage==2 && mc.player!=null && mc.player.containerMenu instanceof net.minecraft.world.inventory.ShulkerBoxMenu
            && (boxMenu==null || boxMenu==mc.player.containerMenu);
    }
    private int boxWithCover(){
        var inv=mc.player.getInventory();
        for(int i=0;i<36;i++){
            var st=inv.getItem(i);
            if(!(st.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof ShulkerBoxBlock))continue;
            var c=st.get(net.minecraft.core.component.DataComponents.CONTAINER);
            if(c!=null && c.nonEmptyItemCopyStream().anyMatch(x->BuiltInRegistries.ITEM.getKey(x.getItem()).getPath().equals(job.block())))return i;
        }
        return -1;
    }
    private BlockHitResult boxHit(Vec3 eye,BlockPos c){
        var floor=c.below();var fs=state(floor);
        if(!state(c).isAir() || !state(c.above()).isAir() || !fs.isCollisionShapeFullBlock(mc.level,floor) || interactive(floor)
            || inZone(c) || mc.player.getBoundingBox().intersects(new AABB(c)))return null;
        Vec3 point=new Vec3(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5);
        if(eye.distanceTo(point)>mc.player.blockInteractionRange()-.3)return null;
        var hit=mc.level.clip(new ClipContext(eye,point.add(0,-.01,0),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,mc.player));
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(floor) && hit.getDirection()==Direction.UP ? hit : null;
    }
    /** True while unpacking. False when there is no box with cover blocks or no room for it. */
    private boolean unpackTick(){
        if(boxStage==0){
            int slot=boxWithCover();
            if(slot<0 || mc.player.getInventory().getFreeSlot()<0)return false;
            Vec3 eye=mc.player.getEyePosition();
            BlockHitResult hit=null;BlockPos at=null;
            for(var c:BlockPos.betweenClosed(Flight.feet(mc.player).offset(-2,-1,-2),Flight.feet(mc.player).offset(2,1,2))){
                if((hit=boxHit(eye,c))!=null){at=c.immutable();break;}
            }
            if(at==null)return false;
            info="Shulkerbox neerzetten";
            int hot=supplies.toHotbar(slot);
            mc.player.getInventory().setSelectedSlot(hot);
            aim(hit.getLocation());
            if(!aimed(hit.getLocation()))return true;
            var held=mc.player.getMainHandItem();
            var result=mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit);
            if(!result.consumesAction())return false;
            mc.player.swing(InteractionHand.MAIN_HAND,held.getAttackAnimation(),false);
            boxAt=at;boxStage=1;boxTicks=0;return true;
        }
        check(++boxTicks<240,"Shulkerbox reageert niet. Pak hem zelf op bij "+(boxAt==null?"?":boxAt.toShortString())+".");
        if(boxStage==1){
            info="Shulkerbox openen";
            if(!(state(boxAt).getBlock() instanceof ShulkerBoxBlock))return true;
            if(boxTicks<6)return true;
            Containers.open(mc,boxAt);boxStage=2;boxMenu=null;return true;
        }
        if(boxStage==2){
            info="Spawnproofblokken uit de shulkerbox halen";
            var menu=mc.player.containerMenu;
            if(!(menu instanceof net.minecraft.world.inventory.ShulkerBoxMenu) || !AutoPilot.ready(menu))return true;
            if(boxMenu==null){boxMenu=menu;boxDelay=3;return true;}
            if(boxDelay>0){boxDelay--;return true;}
            if(mc.player.getInventory().getFreeSlot()>=0 && coverCount()<proofTodo.size()+16)
                for(int i=0;i<menu.slots.size()-36;i++){
                    var st=menu.getSlot(i).getItem();
                    if(st.isEmpty() || !BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().equals(job.block()))continue;
                    Containers.click(mc,menu,i,0,net.minecraft.world.inventory.ContainerInput.QUICK_MOVE);
                    boxDelay=3;boxTicks=0;return true;
                }
            mc.player.closeContainer();boxMenu=null;boxStage=3;hold=0;boxTicks=0;return true;
        }
        if(boxStage==3){
            info="Shulkerbox weer oppakken";
            if(!(state(boxAt).getBlock() instanceof ShulkerBoxBlock)){stopDigging();hold=0;boxStage=4;boxTicks=0;return true;}
            Vec3 eye=mc.player.getEyePosition();
            var hit=line(eye,Vec3.atCenterOf(boxAt),boxAt,null);
            check(hit!=null,"Geen zicht op de shulkerbox bij "+boxAt.toShortString()+".");
            aim(hit.getLocation());
            if(!aimed(hit.getLocation()))return true;
            digging=true;
            boolean ok=++hold==1 ? mc.gameMode.startDestroyBlock(boxAt,hit.getDirection()) : mc.gameMode.continueDestroyBlock(boxAt,hit.getDirection());
            check(ok,"Shulkerbox breken lukt niet.");
            mc.player.swing(InteractionHand.MAIN_HAND,mc.player.getMainHandItem().getAttackAnimation(),false);
            return true;
        }
        // Stage 4: wait for the box to be picked up, step onto it if needed.
        boolean lying=false;
        for(var e:mc.level.getEntitiesOfClass(ItemEntity.class,new AABB(boxAt).inflate(2)))
            if(e.getItem().getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock){lying=true;
                if(boxTicks>20 && goals==null && flight.safe(e.blockPosition()))beginWalk(List.of(e.blockPosition()));}
        if(lying && boxTicks<200)return true;
        check(!lying,"Shulkerbox ligt nog bij "+boxAt.toShortString()+". Pak hem zelf op.");
        boxStage=0;boxAt=null;
        return coverCount()>0;
    }
    private int index(BlockPos p){return strip.index(p.getX(),p.getZ());}
    /** One line at sprinting speed, like a player who holds the button: walk
     *  on without stopping and break each block as soon as it is in reach. */
    private boolean inLine(){
        if(!stations.fly)return true;
        boolean walking=!steps.isEmpty() && sinceBreak<25;
        double away=0;
        if(walking && flat(steps.peekLast())>.3)
            for(var p:strip.front(targets,BlockPos::getX,BlockPos::getZ,FRONT))away=flat(p);
        // Off the floor for a moment, e.g. down onto soul sand: digging now
        // would be five times slower than a tick later.
        boolean drop=walking && !mc.player.onGround() && flight.low();
        if(!drop && sinceHit>=PACE.gap() && Pace.next(away,pending.size()))return true;
        if(walking)mc.player.swing(InteractionHand.MAIN_HAND,mc.player.getMainHandItem().getAttackAnimation(),false);
        return false;
    }
    // ---- Digging a row on foot --------------------------------------------
    private boolean onRow;
    private BlockPos corner,struck;
    private int rowRest,rowStill;
    private Vec3 rowFrom;
    /** Dig the row like a player: hold forward and sprint, look a bit down and
     *  keep the button pressed on whatever block the crosshair is on. The keys
     *  do the moving, so speed and position are what the game itself allows.
     *  False when this spot needs the careful way (gaps, lava, other height). */
    private boolean walkRow(){
        if(!stations.fly || rowRest>0 && rowRest-->0)return false;
        var p=mc.player;var c=Flight.feet(p);
        if(c.getY()!=standY() || !flight.onFoot() && !Flight.supported(mc) || p.isInWater())return false;
        BlockPos n=null;
        for(var q:targets)
            if(n==null || index(q)<index(n) || index(q)==index(n) && q.getY()>n.getY())n=q;
        if(n==null || !mc.level.hasChunkAt(n) || !matches(n) || !safeToRemoveExceptFeet(n))return false;
        int dx=n.getX()-c.getX(),dz=n.getZ()-c.getZ();
        boolean turn=false;
        if(dx!=0 && dz!=0){
            // The next row starts beside the last block: walk up to that first.
            if(corner==null || corner.getY()!=c.getY())return false;
            dx=corner.getX()-c.getX();dz=corner.getZ()-c.getZ();turn=true;
        }
        if((dx==0)==(dz==0))return false;
        var dir=dx!=0 ? dx>0?Direction.EAST:Direction.WEST : dz>0?Direction.SOUTH:Direction.NORTH;
        int length=Math.abs(dx+dz);
        BlockPos block=null;
        for(int i=1;i<=Math.min(length,3);i++){
            var q=c.relative(dir,i);
            if(!mc.level.hasChunkAt(q))return false;
            boolean solid=matches(q) || pair && matches(q.above());
            if(solid ? flight.ground(q) : flight.floorAt(q)){if(solid){block=q;break;}continue;}
            if(i==1)return false;
            break;
        }
        var v=p.getDeltaMovement();
        Vec3 off=p.position().subtract(Vec3.atBottomCenterOf(c));
        boolean alongX=dir.getAxis()==Direction.Axis.X;
        int sign=dir.getStepX()+dir.getStepZ();
        double beside=alongX?off.z:off.x, drift=alongX?v.z:v.x;
        double speed=(alongX?v.x:v.z)*sign, past=(alongX?off.x:off.z)*sign;
        boolean forward;float yaw;
        if(Math.abs(beside)>.25){
            // Not in the middle yet, e.g. just before a turn: finish that first.
            int to=beside>0?-1:1;
            yaw=yaw(alongX?0:to,alongX?to:0);
            forward=Row.push(Math.abs(beside),drift*to);
            if(!forward)yaw=dir.toYRot();
        }else{
            // Which way along the other axis is to the right of the player.
            int right=alongX?sign:-sign;
            yaw=dir.toYRot()-(float)(Row.back(beside)*right);
            forward=(!turn || Row.push(length-past,speed)) && Math.abs(beside+Row.slide(drift))<.3;
        }
        float pitch=Row.PITCH;
        if(pair && block!=null && matches(block.above())){
            Vec3 d=Vec3.atCenterOf(block.above()).subtract(p.getEyePosition());
            pitch=(float)-Math.toDegrees(Math.atan2(d.y,Math.max(.3,d.horizontalDistance()-.4)));
        }
        float y=Steering.turn(p.getYRot(),yaw,44);
        p.setYRot(y);p.setXRot(Steering.turn(p.getXRot(),pitch,38));
        boolean straight=Math.abs(Steering.turn(y,yaw,180)-y)<20;
        flight.walk(forward && straight);
        info="Rij graven bij "+n.toShortString();
        // While turning, the crosshair sweeps over other rows: button up.
        boolean busy=straight && Math.abs(beside)<=.25 && strike(dir);
        if(!straight || Math.abs(beside)>.25){stopDigging();struck=null;}
        // Nothing moves and nothing breaks: let the careful way have a go.
        if(busy || rowFrom==null || rowFrom.distanceToSqr(p.position())>.0025){rowStill=0;rowFrom=p.position();}
        else if(++rowStill>40){rowStill=0;rowRest=100;stopDigging();return false;}
        return true;
    }
    private static float yaw(int x,int z){return (float)Math.toDegrees(Math.atan2(-x,z));}
    /** One tick of the held button, on the block under the crosshair. */
    private boolean strike(Direction dir){
        var p=mc.player;
        var hit=p.pick(p.blockInteractionRange(),1f,false);
        var q=hit instanceof BlockHitResult h && h.getType()==HitResult.Type.BLOCK ? h.getBlockPos().immutable() : null;
        var c=Flight.feet(p);
        // Only this row, not a neighbour the crosshair happens to touch.
        if(q==null || (dir.getAxis()==Direction.Axis.X ? q.getZ()!=c.getZ() : q.getX()!=c.getX()) || !(q.getY()==layer || pair && q.getY()==layer-1) || q.getX()<survey.x || q.getX()>=survey.x+survey.width
                || q.getZ()<survey.z || q.getZ()>=survey.z+survey.depth || skipped.contains(q) || !matches(q) || !safeToRemove(q)){
            stopDigging();struck=null;return false;
        }
        var side=((BlockHitResult)hit).getDirection();
        if(!q.equals(struck) && !supplies.equip(q)){stopDigging();struck=null;return false;}
        struck=q;
        var held=p.getMainHandItem();var was=state(q);
        if(!p.hasCorrectToolForDrops(was)){stopDigging();return false;}
        if(pending.remove(q)!=null){
            // The server kept this one: just hit it again.
            done--;
            if(returned.merge(q,1,Integer::sum)>=8){skip(q,"server zet het blok steeds terug");return false;}
        }
        later.remove(q);targets.add(q);
        digging=true;
        if(mc.gameMode.continueDestroyBlock(q,side))p.swing(InteractionHand.MAIN_HAND,held.getAttackAnimation(),false);
        if(state(q).isAir()){
            pending.put(q,new Break(was));current=q;struck=null;completedBlock();
            if(q.getY()==standY())corner=q;
            return true;
        }
        return mc.gameMode.isDestroying();
    }
    private double flat(BlockPos p){
        return Vec3.atBottomCenterOf(p).subtract(mc.player.position()).horizontalDistance();
    }
    private void followStrip(){
        if(!mining || !stations.fly || steps.isEmpty() || goals!=null || collecting || inPortal()
                || supplies.busy() || returnPoint!=null || exit!=null || ++sinceBreak>25)return;
        // Step into the cell that was just mined, picking up its drop, while
        // already breaking the next block of the strip right in front.
        // Stay on course while a block that came back is in the way.
        if(!flight.stride(steps.peekLast())
                && strip.front(targets,BlockPos::getX,BlockPos::getZ,FRONT).stream().noneMatch(p->index(p)<=index(steps.peekLast())))steps.clear();
    }
    private boolean descend(){
        if(!stations.fly || previousBlock==null || previousBlock.getY()!=standY() ||
                mc.player.getY()<standY()+.8 || mc.player.getY()>standY()+1.6 ||
                Flight.feet(mc.player).distSqr(previousBlock)>10 || !flight.floorAt(previousBlock)
                || visited.contains(previousBlock))return false;
        // A newly cleared cell becomes the work floor for the rest of the row.
        visited.add(previousBlock);
        beginWalk(List.of(previousBlock));return true;
    }
    boolean tick() {
        if(mining && scanned){
            long now=System.nanoTime();
            if(clock!=0)activeNanos+=now-clock;
            clock=now;
        }
        onRow=false;
        boolean finished=workTick();
        if(!onRow)flight.halt();
        if(!finished && !onRow)followStrip();
        return finished;
    }
    private boolean workTick() {
        if(stations.fly){flight.speed(stations.cruise);flight.nearby(mining && scanned);flight.control();}
        if(job.type()==Job.Kind.WAIT) {
            info="Nog "+((total-done+19)/20)+" s"; return ++done>=total;
        }
        if(portalCooldown>0) portalCooldown--;
        if(cooldown>0) {cooldown--;return false;}
        if(collecting && dropTick())return false;
        if(approach!=null && (mc.level.hasChunkAt(approach)
                || mc.level.hasChunkAt(pos(job.a())) && mc.level.hasChunkAt(pos(job.b())))){clearRoute();return false;}
        if(goals!=null) {
            boolean reached=arrived();
            if(!reached && walker==flight && flight.obstacle()!=null){digTick(flight.obstacle());return false;}
            if(digging && job.type()==Job.Kind.PROOF){stopDigging();hold=0;}
            return reached && job.type()==Job.Kind.WALK && !inPortal() && exit==null;
        }
        if(returnPoint!=null){
            var back=returnPoint;
            if(back.distSqr(Flight.feet(mc.player))<=4 || !stations.fly
                || mc.level.hasChunkAt(back) && !flight.safe(back))returnPoint=null;
            else {beginWalk(List.of(back));return false;}
        }
        if(exit!=null) {
            check(exit.distSqr(Flight.feet(mc.player))<256,"Aankomst wijkt af van het gekoppelde portaal.");
            if(!exit.equals(Flight.feet(mc.player))) {flight.gate(exit);beginWalk(List.of(exit));return false;}
            exit=null;flight.stop();
        }
        if(supplies!=null && supplies.busy()) {
            steps.clear();
            if(relocateDimension(supplies.dim()))return false;
            BlockPos p=supplies.destination();
            if(p!=null && !p.equals(Flight.feet(mc.player))) {beginWalk(List.of(p));return false;}
            supplies.atStation(); info=supplies.info; return false;
        }
        if(depot!=null && !depot.done() && depot.started()){
            if(relocateDimension(depot.dimension()))return false;
            BlockPos p=depot.target();
            if(p!=null && !p.equals(Flight.feet(mc.player))){beginWalk(List.of(p));return false;}
            depot.tick();info=depot.info;
            if(storage)done=depot.placed();
            return false;
        }
        if(relocateDimension(dimension))return false;
        verifyProgress();
        if(job.type()==Job.Kind.PROOF) return proofTick();
        if(job.type()==Job.Kind.WALK) {
            BlockPos p=pos(job.a());
            check(mc.level.getWorldBorder().isWithinBounds(p),"Doel buiten de wereldgrens.");
            if(Flight.feet(mc.player).equals(p)) return true;
            beginWalk(List.of(p));return false;
        }
        if(!scanned){
            scannedTotal=0;
            var a=pos(job.a());var b=pos(job.b());
            check(a.getY()>=mc.level.getMinY() && b.getY()>=mc.level.getMinY() && a.getY()<=mc.level.getMaxY() && b.getY()<=mc.level.getMaxY(),"Hoogte buiten de wereld.");
            if(!mc.level.hasChunkAt(a)||!mc.level.hasChunkAt(b)){
                check(stations.fly,"Ga dichterbij of zet vliegen aan.");
                var dest=new BlockPos((a.getX()+b.getX())/2,mc.player.getBlockY(),(a.getZ()+b.getZ())/2);
                // Aim for the area itself, so a recorded route towards it is
                // used. The last part, once it loads, goes in short hops.
                if(!mc.level.hasChunkAt(dest)){beginWalk(List.of(dest));approach=dest;return false;}
                if(Flight.feet(mc.player).distSqr(dest)>64) {
                    var v=Vec3.atBottomCenterOf(dest).subtract(mc.player.position());
                    beginWalk(List.of(BlockPos.containing(mc.player.position().add(v.normalize().scale(Math.min(24,v.length()))))));
                    return false;
                }
            }
            if(depot!=null && !depot.done()){
                check(mc.level.hasChunkAt(a)&&mc.level.hasChunkAt(b),"Ga dichter bij de selectie.");
                depot.tick();info=depot.info;return false;
            }
            if(storage){
                if(!finalDump && job.unload()){
                    finalDump=true;
                    if(supplies.needStorage(true))return false;
                }
                return true;
            }
            scan();
        }
        // Mining: a broken block counts right away and the line goes on. The
        // server's word is checked later. A block that really stays is mined
        // again: at once in front of the player, otherwise after the layer.
        sinceHit++;
        if(mining && !pending.isEmpty()){
            for(var it=pending.entrySet().iterator();it.hasNext();){
                var e=it.next();var q=e.getKey();var b=e.getValue();
                if(!mc.level.hasChunkAt(q)){it.remove();continue;}
                int verdict=Pace.verdict(++b.age,b.gone,b.solid);
                if(verdict==0)continue;
                it.remove();
                if(verdict>0){PACE.confirmed();continue;}
                if(!matches(q))continue;
                if(PACE.refused())log.accept("Server zet blokken terug • iets rustiger");
                if(q.getY()!=layer && !(pair && q.getY()==layer-1))continue;
                done--;
                if(returned.merge(q,1,Integer::sum)>=5){skip(q,"server zet het blok steeds terug");continue;}
                var feet=Flight.feet(mc.player);
                boolean behind=stations.fly && feet.getX()>=survey.x && feet.getX()<survey.x+survey.width
                    && feet.getZ()>=survey.z && feet.getZ()<survey.z+survey.depth && index(q)<index(feet);
                (behind?later:targets).add(q);
            }
        }
        if(sequence>=0) {
            info="Controle op "+current.toShortString();
            if(++ackTicks>=120) {
                sequence=-1;
                if(mining){skip(current,"geen bevestiging");return false;}
                throw new IllegalStateException("Server reageert niet op het laatste blok. Controleer de selectie.");
            }
            if(!acknowledged) return false;
            // Under latency the update and the cumulative ack can be one
            // or two ticks apart. Keep ownership until the state settles.
            boolean accepted=mining ? state(current).isAir() : matches(current);
            if(!accepted && ackTicks<(mining?20:8))return false;
            sequence=-1;
            check(accepted,"Server weigerde de wijziging op "+current.toShortString()+".");
            completedBlock();
            // The previous change is confirmed. Select the next visible block
            // this tick instead of sleeping between every two interactions.
            if(building){cooldown=1;return false;}
        }
        // An authoritative world update can arrive while vanilla is still
        // working on the block (an instant break on the server). Local
        // predictions always take the sequence/ack path above.
        if(mining && digging && current!=null && mc.level.hasChunkAt(current) && state(current).isAir()){
            stopDigging();completedBlock();
        }
        if(mining && current==null) {
            if(!targets.isEmpty() && fillTick())return false;
            if(targets.isEmpty() && !pending.isEmpty()){info="Laatste blokken controleren";return false;}
            if(targets.isEmpty() && !later.isEmpty()){
                for(var q:later)if(mc.level.hasChunkAt(q) && matches(q) && !skipped.contains(q))targets.add(q);
                later.clear();steps.clear();visited.clear();
                if(!targets.isEmpty()){log.accept("Laag "+layer+" • "+targets.size()+" teruggezette blokken opnieuw");return false;}
            }
            // Drops are collected by walking behind the front. Fetch what is
            // left only once, when the layer is done, then go down.
            if(targets.isEmpty() && layer>=survey.bottom && !layerSwept){
                // Keep track of skipped blocks: try each one of this layer
                // once more before the layer counts as done.
                for(var q:List.copyOf(skipped))
                    if((q.getY()==layer || pair && q.getY()==layer-1) && retried.add(q) && mc.level.hasChunkAt(q) && matches(q)){skipped.remove(q);targets.add(q);}
                if(!targets.isEmpty()){visited.clear();log.accept("Laag "+layer+" • "+targets.size()+" overgeslagen blokken opnieuw");return false;}
                if(++settle<9){info="Drops laten landen";return false;}
                if(pickup())return false;
                layerSwept=true;settle=0;
            }
            if(nextLayer())return false;
            if(!targets.isEmpty() && supplies.needStorage(false)) return false;
            if(!targets.isEmpty() && descend())return false;
            if(targets.isEmpty() || done-pickups>=512 && targets.size()>6) {
                if(++settle<9){info="Drops laten landen";return false;}
                if(pickup())return false;
                pickups=done;
                if(targets.isEmpty() && !finalDump) {
                    finalDump=true;
                    if(supplies.needStorage(true))return false;
                }
            }
        }
        if(targets.isEmpty()) {
            info="Eindcontrole";
            if(++settle<6) return false;
            for(var p:BlockPos.betweenClosed(pos(job.a()),pos(job.b()))) {
                if(mining) { if(!mc.level.hasChunkAt(p) || matches(p)) skipped.add(p.immutable()); }
                else check(mc.level.hasChunkAt(p) && matches(p),"Eindcontrole mislukt op "+p.toShortString()+".");
            }
            if(mining)log.accept(String.format(Locale.forLanguageTag("nl-NL"),"Tempo • %.2f blokken/s • %d items opgepakt",rate(),itemsPicked));
            if(mining)log.accept(done+" blokken weg • "+skipped.size()+" overgeslagen • "+lostDrops+" drops genegeerd");
            return true;
        }
        settle=0;
        check(mc.player.mayBuild() && !mc.player.isSpectator(),"Je kunt hier niet bouwen.");
        check(mc.player.onGround() || mc.player.getAbilities().flying || flight.onFoot(),"Ga op een stabiele plek staan.");
        if(building)selectBlock();
        if(mining && current==null && walkRow()){onRow=true;return false;}
        if(mining && current==null && !inLine())return false;
        if(current==null) choose();
        if(current==null) return false;
        workStart=null;
        if(mining && hold==0 && !supplies.equip(current)){current=null;return false;}
        check(mc.level.hasChunkAt(current) && (mining ? matches(current) : state(current).isAir()),"Doel is veranderd.");
        check(available(current), "Onveilige positie bij "+current.toShortString()+".");
        var hit=findHit(mc.player.getEyePosition(),current);
        check(hit!=null,"Geen zicht meer op het blok. Herpositioneer en hervat.");
        info=(mining?"Graven":"Bouwen")+" op "+current.toShortString();
        use(hit);
        return false;
    }
}
