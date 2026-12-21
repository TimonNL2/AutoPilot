package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import java.util.*;

/** Continuous flight with a grid search around obstacles. No teleport or custom movement packets. */
final class Flight implements Walker {
    private final Minecraft mc;
    private final Deque<BlockPos> path=new ArrayDeque<>();
    private BlockPos target,gate;
    private LocalPlayer held;
    private final FlightMotion motion=new FlightMotion();
    private boolean originalFly,landing,automatic,walking;
    private float originalSpeed,assignedSpeed;
    private net.minecraft.world.level.GameType mode;
    private int stuck,blocked,cruise=2;
    // Travelling far: stricter about lava under the route.
    private boolean cautious;
    private Vec3 velocity=Vec3.ZERO,previous;
    void speed(int value){cruise=value;}
    // Digging: short moves inside the area go in a straight line.
    private boolean nearby;
    void nearby(boolean on){nearby=on;}
    private record Node(BlockPos p,Node prev,int cost,int h) {}
    private final Atlas atlas;
    // Spawnproofing may tunnel through natural blocks to reach a cave.
    private java.util.function.Predicate<BlockPos> dig;
    private BlockPos obstacle;
    void dig(java.util.function.Predicate<BlockPos> allowed){dig=allowed;obstacle=null;}
    BlockPos obstacle(){return obstacle;}
    private boolean passable(BlockPos p){
        if(safe(p))return true;
        if(dig==null)return false;
        for(int i=0;i<2;i++){
            var q=p.above(i);var s=atlas.known(mc.level,q);
            if(s==null || !s.isAir() && !dig.test(q))return false;
        }
        var below=atlas.known(mc.level,p.below());
        return below!=null && below.getBlock()!=Blocks.LAVA;
    }
    private int solid(BlockPos p){
        int n=0;
        for(int i=0;i<2;i++){var s=atlas.known(mc.level,p.above(i));if(s!=null && !s.isAir())n++;}
        return n;
    }
    Flight(Minecraft c,Atlas atlas){mc=c;this.atlas=atlas;}
    void gate(BlockPos p){gate=p;}
    public boolean busy(){return target!=null;}
    public boolean running(){return target!=null;}
    public void begin(List<BlockPos> goals){
        target=goals.getFirst();blocked=stuck=0;path.clear();velocity=Vec3.ZERO;previous=null;noRoute=told=false;trail.clear();detours=0;news=null;holding=waited=0;
        control();
    }
    /** The cell the body stands in. On soul sand, mud, slabs or a path the
     *  feet are inside the floor block's cell, which is not where the body is. */
    static BlockPos feet(net.minecraft.world.entity.Entity p){
        // Round the height: on a slab (y .5), soul sand (.875) or a path
        // block the body is in the cell above, also at the edge of the block
        // where the centre hangs over air next to it.
        return BlockPos.containing(p.getX(),Math.floor(p.getY()+.5),p.getZ());
    }
    static boolean supported(Minecraft c){
        return c.player.onGround() || !room(c,-.006);
    }
    private static boolean room(Minecraft c,double delta){
        return c.level.noBlockCollision(c.player,c.player.getBoundingBox().move(0,delta,0).deflate(.0001));
    }
    /** Less than a step above a floor, e.g. over soul sand next to full blocks. */
    boolean low(){return !room(mc,-.6);}
    // On the floor last tick, or dropping a small step since then.
    private boolean grounded;
    // On foot with the ordinary keys, see Row. Vanilla does all the moving.
    private boolean foot,ownSprint;
    boolean onFoot(){return foot;}
    void walk(boolean forward){
        if(!foot){foot=true;ownSprint=!mc.options.keySprint.isDown();}
        mc.options.keyUp.setDown(forward);
        if(ownSprint)sprint(forward);
    }
    // With "toggle sprint" on, every press flips the key instead.
    private void sprint(boolean on){
        var key=mc.options.keySprint;
        if(key.isDown()==on)return;
        key.setDown(on);
        if(key.isDown()!=on)key.setDown(true);
    }
    /** Let go of the keys. */
    void halt(){
        if(!foot)return;
        foot=false;
        mc.options.keyUp.setDown(false);
        if(ownSprint)sprint(false);
        if(held!=null && held==mc.player){var v=held.getDeltaMovement();held.setDeltaMovement(0,v.y,0);}
    }
    boolean landing(){return landing;}
    boolean needsLanding(){
        return held!=null && held==mc.player && !(originalFly && held.getAbilities().mayfly) && !supported(mc);
    }
    void detach(){
        stop();
        if(held!=null && held==mc.player){
            var a=held.getAbilities();
            if(a.getFlyingSpeed()==assignedSpeed) a.setFlyingSpeed(originalSpeed);
            if(mc.gameMode!=null && mc.gameMode.getPlayerMode()==mode) a.flying=originalFly && a.mayfly && !held.onGround();
        }
        held=null;
        landing=automatic=false;
        motion.reset();
    }
    // Called before vanilla input and physics. The same controller runs while
    // flying by hand, waiting for a job, travelling or servicing a container.
    void update(boolean enabled,boolean job,int speed){
        LocalPlayer p=mc.player;
        if(held!=null && (p!=held || mc.gameMode==null || mc.gameMode.getPlayerMode()!=mode)) detach();
        if(p==null || mc.level==null || !p.isAlive() || p.isPassenger() || p.isSpectator() || mc.gameMode==null) {
            if(held!=null) detach();
            return;
        }
        if(!enabled && held==null)return;
        var a=p.getAbilities();
        boolean floor=supported(mc);
        if(!enabled && (floor || originalFly && a.mayfly)) {detach();return;}
        if(held==null){
            held=p;
            mode=mc.gameMode.getPlayerMode();
            originalFly=a.flying;
            assignedSpeed=originalSpeed=a.getFlyingSpeed();
            if(!floor)p.setDeltaMovement(p.getDeltaMovement().multiply(1,0,1));
        }
        landing=!enabled;
        automatic=job && enabled;
        if(a.getFlyingSpeed()!=assignedSpeed)originalSpeed=a.getFlyingSpeed();
        assignedSpeed=automatic ? originalSpeed : switch(speed){
            case 1 -> .025f;
            case 3 -> .075f;
            default -> originalSpeed;
        };
        a.setFlyingSpeed(assignedSpeed);
        boolean jump=mc.options.keyJump.isDown(), down=mc.options.keyShift.isDown();
        if(foot && automatic && !jump && !down){
            walking=false;grounded=floor;a.flying=false;motion.reset();
            return;
        }
        // From a full block down onto soul sand, a slab or a path is only a
        // small step. Do not hover there: without floor contact digging is
        // five times slower and the next full block cannot be stepped onto.
        if(!floor && !jump && !originalFly && (automatic?walking:grounded) && low()){
            walking=false;grounded=true;
            a.flying=false;
            var now=p.getDeltaMovement();
            p.setDeltaMovement(now.x,-.2,now.z);
            motion.reset();
            return;
        }
        grounded=floor;
        if(walking && automatic && floor && !jump && !down){
            walking=false;
            a.flying=false;
            var speedNow=p.getDeltaMovement();
            p.setDeltaMovement(speedNow.x,-.015,speedNow.z);
            motion.reset();
            return;
        }
        walking=false;
        // Avoid restarting vanilla flight every tick while standing on a floor.
        if(floor && !jump && !originalFly && (!automatic ||
                p.getDeltaMovement().lengthSqr()<1e-10)) {
            a.flying=false;
            // Make actual contact when working from a solid floor. Vanilla
            // applies a large mining penalty if the player is still hovering.
            if(automatic)p.setDeltaMovement(0,-.015,0);
            motion.reset();
            return;
        }
        a.flying=true;
        if(mc.isPaused())return;
        // Vanilla applies this vertical key acceleration after the tick callback.
        double keys=((jump?1:0)-(down?1:0))*(assignedSpeed*3f);
        Vec3 v=p.getDeltaMovement();
        double desired=automatic ? v.y : jump==down ? 0 : v.y+keys;
        if(!a.mayfly && !p.isInWater() && !p.isInLava())
            desired=motion.next(p.getY(),desired,floor,room(mc,.05),room(mc,-.05));
        else motion.reset();
        p.setDeltaMovement(v.x,desired-keys,v.z);
    }
    void control(){
        if(held==null || held!=mc.player || landing)throw new IllegalStateException("Vliegen is nu niet beschikbaar.");
        automatic=true;
        if(foot)return;
        held.getAbilities().flying=!held.onGround();
        held.setDeltaMovement(Vec3.ZERO);
    }
    void release(){
        stop();
        automatic=false;
    }
    public void stop(){
        halt();
        if(held!=null && held==mc.player && automatic) held.setDeltaMovement(Vec3.ZERO);
        walking=false;path.clear();trail.clear();target=null;gate=null;velocity=Vec3.ZERO;previous=null;obstacle=null;
    }
    boolean safe(BlockPos p) {
        if(p.getY()<mc.level.getMinY() || p.getY()>=mc.level.getMaxY()
            || !mc.level.getWorldBorder().isWithinBounds(p))return false;
        for(int i=0;i<2;i++){
            var q=p.above(i);var s=atlas.known(mc.level,q);
            if(s==null)return false;
            if(!s.isAir() && !(s.getBlock()==Blocks.NETHER_PORTAL && gate!=null && q.distSqr(gate)<40) && !open(s,q))return false;
        }
        var below=atlas.known(mc.level,p.below());
        if(below==null || below.getBlock()==Blocks.LAVA || below.is(Blocks.MAGMA_BLOCK) || below.is(Blocks.FIRE) || below.is(Blocks.CACTUS))return false;
        // Fences, walls and closed gates stick 0.5 into the cell above them.
        var shape=below.getCollisionShape(mc.level,p.below());
        return shape.isEmpty() || shape.max(Direction.Axis.Y)<=1.0;
    }
    /** Where the feet rest in cell p: on top of soul sand, a slab or a path
     *  block that is lower than the cell, otherwise the bottom of the cell. */
    Vec3 point(BlockPos p){
        var c=Vec3.atBottomCenterOf(p);
        if(mc.level==null || !mc.level.hasChunkAt(p.below()))return c;
        var below=p.below();
        var shape=mc.level.getBlockState(below).getCollisionShape(mc.level,below);
        if(shape.isEmpty())return c;
        double top=shape.max(Direction.Axis.Y);
        return top>=.5 && top<1 ? new Vec3(c.x,below.getY()+top,c.z) : c;
    }
    private int dist(BlockPos p) {
        return Math.abs(p.getX()-target.getX())+Math.abs(p.getY()-target.getY())+Math.abs(p.getZ()-target.getZ());
    }
    /** Weighted A* over everything the bot has seen: loaded chunks and the
     *  remembered palettes of chunks it visited before. Unknown space is never
     *  treated as air. If the target is not reachable through known space,
     *  fly to the known cell closest to it and plan again from there. */
    static final int BUDGET=60000;
    private Routes routes;
    // Points of a recorded route still ahead. Followed point by point; the
    // grid search only bridges the way to the route and blocked pieces.
    private final Deque<BlockPos> trail=new ArrayDeque<>();
    private boolean noRoute,told,edge;
    private int detours;
    private double beyond;
    private String news;
    boolean following(){return !trail.isEmpty();}
    int trailLeft(){return trail.size();}
    /** One message for the log about the route choice, or null. */
    String news(){var n=news;news=null;return n;}
    // Ticks to wait for chunks ahead to load, and how long we waited.
    private int holding,waited;
    void routes(Routes r){routes=r;}
    private void plan(BlockPos start){
        if(routes!=null && !noRoute && dist(start)>48){
            var known=routes.find(Stations.dim(mc),new int[]{start.getX(),start.getY(),start.getZ()},
                new int[]{target.getX(),target.getY(),target.getZ()});
            if(known!=null){
                path.clear();trail.clear();detours=0;
                for(var q:known)trail.addLast(new BlockPos(q[0],q[1],q[2]));
                news="Volgt je opgenomen route • "+known.size()+" punten";
                return;
            }
            if(!told && routes.has(Stations.dim(mc)))news="Geen opgenomen route dicht genoeg bij start en doel. Zoekt zelf een weg.";
            told=true;
        }
        search(start);
    }
    /** Next point to fly to on the recorded route. Null when a way around must
     *  be flown first (path), chunks must load (holding) or the route ended. */
    private Vec3 followTrail(Vec3 here){
        while(trail.size()>1 && here.distanceToSqr(Vec3.atBottomCenterOf(trail.peekFirst()))<.12)trail.removeFirst();
        var first=trail.peekFirst();
        double away=here.distanceTo(Vec3.atBottomCenterOf(first));
        if(trail.size()==1 && away<1){trail.clear();return null;}
        boolean far=away>24;
        var window=new ArrayList<BlockPos>();
        for(var q:trail){if(window.size()==9)break;window.add(q);}
        for(var q:window)if(!around(q)){edge=true;break;}
        if(!far){
            if(!around(first)){holding=2;return null;}
            var line=new ArrayList<int[]>();
            for(var q:window.subList(0,Math.min(8,window.size())))line.add(new int[]{q.getX(),q.getY(),q.getZ()});
            for(int i=Routes.reach(here.x-.5,here.y,here.z-.5,line,.75);i>=0;i--){
                var goal=Vec3.atBottomCenterOf(window.get(i));
                if(!around(window.get(i)) || !clear(here,goal))continue;
                for(int k=0;k<i;k++)trail.removeFirst();
                if(i>0)detours=0;
                if(i+1<window.size()){
                    // Keep the speed when the route goes straight on.
                    var on=Vec3.atBottomCenterOf(window.get(i+1)).subtract(goal);
                    double same=Math.max(0,goal.subtract(here).normalize().dot(on.normalize()));
                    beyond=same*same*on.length();
                }
                return goal;
            }
        }
        // Too far from the route, or this piece is blocked: fly around to the
        // first point that is free, then go on along the route.
        if(++detours>12){
            trail.clear();noRoute=true;news="Opgenomen route is geblokkeerd bij "+first.toShortString()+". Zoekt zelf een weg.";
            return null;
        }
        if(!far){
            int drop=0;
            while(drop<window.size() && around(window.get(drop)) && !safe(window.get(drop)))drop++;
            for(int i=0;i<drop;i++)trail.removeFirst();
            if(trail.isEmpty())return null;
        }
        var real=target;
        try{target=trail.peekFirst();search(feet(mc.player));}
        catch(IllegalStateException unreachable){path.clear();trail.removeFirst();}
        finally{target=real;}
        return null;
    }
    /** The body near this cell touches loaded chunks only. */
    private boolean around(BlockPos p){
        return mc.level.hasChunkAt(p.offset(1,0,1)) && mc.level.hasChunkAt(p.offset(-1,0,-1))
            && mc.level.hasChunkAt(p.offset(1,0,-1)) && mc.level.hasChunkAt(p.offset(-1,0,1));
    }
    private void search(BlockPos start) {
        path.clear();
        var open=new PriorityQueue<Node>(Comparator.<Node>comparingInt(n->n.cost+n.h*3/2).thenComparingInt(Node::h));
        var seen=new HashSet<BlockPos>();
        boolean nether=mc.level.dimension().identifier().getPath().equals("the_nether");
        Node best=new Node(start,null,0,dist(start)); open.add(best);seen.add(start);
        for(int i=0;i<BUDGET && !open.isEmpty();i++){
            Node n=open.remove();
            if(n.h<best.h || n.h==best.h && n.cost<best.cost) best=n;
            if(n.h==0) break;
            for(var d:Direction.values()){
                BlockPos p=n.p.relative(d);
                if(!seen.add(p) || !passable(p)) continue;
                // Slightly prefer open space over hugging walls and floors.
                // Digging is allowed but costs much more than flying around.
                int extra=(snug(p)?1:0)+12*solid(p)+(hugs(p)?4:0)+lava(p)+(nether?band(p.getY()):0)
                    +(dist(p)>40 && atlas.risky(mc.level,p)?25:0);
                open.add(new Node(p,n,n.cost+2+extra,2*dist(p)));
            }
        }
        if(best.prev==null) {
            var trail=atlas.trail(mc.level,start,target);
            for(var p:trail){ if(!safe(p))break; path.addLast(p); }
            if(!path.isEmpty())return;
            // At the edge of the loaded world with the target further on:
            // hover until the server sends the next chunks, never give up.
            if(!mc.level.hasChunkAt(target)){holding=10;return;}
            throw new IllegalStateException("Geen vrije vliegroute naar "+target.toShortString()+".");
        }
        for(var n=best;n.prev!=null;n=n.prev) path.addFirst(n.p);
    }
    /** Nether travel stays between y 65 and 90 where it can: above the
     *  lava lakes at 31, below the crowded upper caves and the roof. */
    static int band(int y){return y<65?(65-y+3)/4:y>90?(y-90+3)/4:0;}
    /** Keep away from lava lakes: a rubber band from the server could
     *  otherwise drop the player into one. */
    private int lava(BlockPos p){
        if(target!=null && dist(p)<=2)return 0;
        int cost=0;
        for(int i=1;i<=6;i++){
            var s=atlas.known(mc.level,p.below(i));
            if(s==null)break;
            if(s.getBlock()==Blocks.LAVA){cost+=i<=3?30:10;break;}
            if(!s.isAir())break;
        }
        for(var d:Direction.Plane.HORIZONTAL)for(int i=0;i<2;i++){
            var s=atlas.known(mc.level,p.relative(d).below(i));
            if(s!=null && s.getBlock()==Blocks.LAVA){cost+=10;return cost;}
        }
        return cost;
    }
    /** Right on the ground while there is room to fly a block higher. */
    private boolean hugs(BlockPos p){
        if(target!=null && dist(p)<=3)return false;
        var below=atlas.known(mc.level,p.below());
        if(below==null || below.isAir())return false;
        var top=atlas.known(mc.level,p.above(2));
        return top!=null && top.isAir();
    }
    private boolean snug(BlockPos p){
        for(var d:Direction.values()){
            if(d==Direction.UP)continue;
            var s=atlas.known(mc.level,p.relative(d));
            if(s==null || !s.isAir())return true;
        }
        return false;
    }
    // Conservative swept player volume. Each short span contains the entire
    // body between samples, including both shoulders when turning a corner.
    private boolean clear(Vec3 from,Vec3 to){
        var level=mc.level;
        var probe=new BlockPos.MutableBlockPos();
        double width=mc.player.getBbWidth()*.5-.00001;
        double height=mc.player.getBbHeight()-.00001;
        int n=Math.max(1,(int)Math.ceil(from.distanceTo(to)*2.5));
        double x=from.x,y=from.y,z=from.z;
        for(int i=1;i<=n;i++){
            double t=(double)i/n;
            double X=from.x+(to.x-from.x)*t,Y=from.y+(to.y-from.y)*t,Z=from.z+(to.z-from.z)*t;
            int first=(int)Math.floor(Math.min(y,Y)+.00001);
            int top=(int)Math.floor(Math.max(y,Y)+height);
            if(first<level.getMinY() || top>level.getMaxY())return false;
            for(int bx=(int)Math.floor(Math.min(x,X)-width);bx<=Math.floor(Math.max(x,X)+width);bx++)
                for(int bz=(int)Math.floor(Math.min(z,Z)-width);bz<=Math.floor(Math.max(z,Z)+width);bz++){
                    probe.set(bx,first-1,bz);
                    if(!level.hasChunkAt(probe) || !level.getWorldBorder().isWithinBounds(probe))return false;
                    var base=level.getBlockState(probe);
                    if(cautious)for(int k=2;k<=3 && base.isAir();k++){
                        var deeper=level.getBlockState(probe.below(k-1));
                        if(deeper.is(Blocks.LAVA))return false;
                        if(!deeper.isAir())break;
                    }
                    if(base.is(Blocks.LAVA) || base.is(Blocks.MAGMA_BLOCK) || base.is(Blocks.FIRE)
                        || base.is(Blocks.SOUL_FIRE) || base.is(Blocks.CACTUS) || base.is(Blocks.CAMPFIRE))return false;
                    for(int by=first;by<=top;by++){
                        probe.set(bx,by,bz);
                        var block=level.getBlockState(probe);
                        // Grass, flowers, torches and the like are no obstacle,
                        // liquids always are.
                        if(!block.getFluidState().isEmpty())return false;
                    }
                }
            // Use the real collision shapes: slabs, soul sand, carpets, fences
            // and stairs are judged by their actual size.
            var body=new AABB(Math.min(x,X)-width,Math.min(y,Y)+.001,Math.min(z,Z)-width,
                Math.max(x,X)+width,Math.max(y,Y)+height,Math.max(z,Z)+width);
            if(!level.noBlockCollision(mc.player,body))return false;
            x=X;y=Y;z=Z;
        }
        return true;
    }
    // A work step never jumps between platforms or walks on an unconfirmed
    // block. Stay grounded so normal survival tool speed and pickups work.
    /** Grass, flowers, torches, buttons: no collision, no harm. */
    private boolean open(net.minecraft.world.level.block.state.BlockState s,BlockPos q){
        return s.getFluidState().isEmpty() && s.getCollisionShape(mc.level,q).isEmpty()
            && !s.is(Blocks.COBWEB) && !s.is(Blocks.SWEET_BERRY_BUSH) && !s.is(Blocks.FIRE) && !s.is(Blocks.SOUL_FIRE)
            && !s.is(Blocks.WITHER_ROSE) && !s.is(Blocks.POWDER_SNOW) && !s.is(Blocks.NETHER_PORTAL) && !s.is(Blocks.END_PORTAL);
    }
    boolean floorAt(BlockPos p){
        return safe(p) && ground(p);
    }
    /** Something to stand on below this cell, whatever is in the cell. */
    boolean ground(BlockPos p){
        BlockPos b=p.below();
        var floor=mc.level.getBlockState(b);
        var shape=floor.getCollisionShape(mc.level,b);
        // Full blocks, but also soul sand, mud and slabs: anything at least half high.
        return !shape.isEmpty() && shape.max(Direction.Axis.Y)>=.5 && floor.getFluidState().isEmpty()
            && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CAMPFIRE) && !floor.is(Blocks.SOUL_CAMPFIRE);
    }
    boolean stride(BlockPos goal){
        if(!automatic || target!=null || !supported(mc) && !low() || !floorAt(goal))return false;
        Vec3 here=mc.player.position();
        Vec3 delta=point(goal).subtract(here);
        double length=delta.horizontalDistance();
        if(Math.abs(delta.y)>.55 || length>4.5)return false;
        if(length<.035)return true;
        double pace=Steering.pace(length,cruise);
        // From soul sand, mud or a slab up onto a full block: lift a little
        // while stepping, otherwise the edge of the higher floor blocks us.
        double rise=delta.y>.01?delta.y+.02:0;
        var move=new Vec3(delta.x*pace/length,rise,delta.z*pace/length);
        var up=here.add(0,rise,0);
        var next=here.add(move);
        if(rise>0 && !clear(here,up) || !clear(up,next) || !floorAt(BlockPos.containing(next.add(0,.5,0))))return false;
        var body=mc.player.getBoundingBox().move(0,rise,0).expandTowards(move.x,0,move.z).deflate(.0001);
        if(!mc.level.noBlockCollision(mc.player,body))return false;
        walking=true;
        mc.player.setDeltaMovement(move);
        return true;
    }
    private Vec3 waypoint(Vec3 here){
        beyond=0;edge=false;
        // The player chose this route, also where it passes over lava.
        if(!trail.isEmpty())cautious=false;
        BlockPos stand=feet(mc.player);
        if(stand.getY()>here.y+.001){
            var top=new Vec3(here.x,stand.getY()+.001,here.z);
            if(clear(here,top))here=top;
        }
        Vec3 end=point(target);
        double length=here.distanceTo(end);
        Vec3 ahead=length<=16 ? end : here.lerp(end,16.0/length);
        // Fly straight only without a planned route, or when the target
        // itself is in sight. Otherwise keep following the route, so the
        // bot does not turn back into the same dead end.
        // Longer trips follow the route, which keeps a block of air under
        // the player where there is room instead of skimming the ground.
        if(length<=(nearby?16:6) && clear(here,ahead)){
            path.clear();trail.clear();
            return ahead;
        }
        while(!path.isEmpty() && here.distanceToSqr(Vec3.atBottomCenterOf(path.peekFirst()))<.008)
            path.removeFirst();
        // Back in sight of the recorded route: leave the way around.
        if(!path.isEmpty() && !trail.isEmpty()){
            var join=Vec3.atBottomCenterOf(trail.peekFirst());
            if(here.distanceToSqr(join)<16*16 && clear(here,join))path.clear();
        }
        // The next point of the route is not loaded yet: wait for it.
        if(!path.isEmpty() && !mc.level.hasChunkAt(path.peekFirst())){holding=Math.max(holding,5);return null;}
        for(int i=0;i<2 && path.isEmpty();i++){
            if(trail.isEmpty()){
                if(holding>0 && --holding>0)return null;
                holding=0;plan(feet(mc.player));
            }
            if(path.isEmpty() && !trail.isEmpty()){
                holding=0;cautious=false;
                var next=followTrail(here);
                if(next!=null)return next;
            }
            if(path.isEmpty() && holding>0)return null;
        }
        obstacle=null;
        if(dig!=null && !path.isEmpty()){
            // The next cell of a tunnel still has a block in it: let the task
            // break it first, then continue.
            var cell=path.peekFirst();
            for(int i=1;i>=0;i--){
                var q=cell.above(i);
                if(mc.level.hasChunkAt(q) && !mc.level.getBlockState(q).isAir()){obstacle=q;return null;}
            }
        }
        // String pulling on the local A* path. Bounded lookahead keeps long
        // trips independent of world size. Never follow a stale map blindly.
        BlockPos best=null;
        int count=0;
        for(BlockPos b:path){
            if(++count>24)break;
            if(!clear(here,Vec3.atBottomCenterOf(b)))break;
            best=b;
        }
        if(best!=null){
            holding=0;
            while(!path.peekFirst().equals(best))path.removeFirst();
            return Vec3.atBottomCenterOf(best);
        }
        // A door or lid may be moving, or the previous target was at an edge.
        path.clear();
        Vec3 center=Vec3.atBottomCenterOf(feet(mc.player));
        if(here.distanceToSqr(center)>.001 && clear(here,center))return center;
        // Standing on the edge of a slab or another low block: rise to a whole
        // block height first, where the grid route starts.
        Vec3 real=mc.player.position();
        for(double up:new double[]{Math.ceil(real.y)-real.y+.001,1.001}){
            var lift=real.add(0,up,0);
            if(up>.002 && clear(real,lift))return lift;
        }
        return null;
    }
    boolean drive(){
        if(target==null)return false;
        var player=mc.player;
        Vec3 here=player.position(),end=point(target);
        cautious=here.distanceToSqr(end)>12*12;
        // Do not finish a descent a few centimetres above a solid work
        // floor. Even a small gap would cause the airborne mining penalty.
        double flat=(here.x-end.x)*(here.x-end.x)+(here.z-end.z)*(here.z-end.z);
        if(flat<.005 && here.y>=end.y-.55 && here.y<=end.y+.05 && supported(mc)
                && (feet(player).equals(target) || feet(player).equals(target.below())))return true;
        if(here.distanceToSqr(end)<.005 && feet(player).equals(target)){
            if(!floorAt(target) || supported(mc))return true;
            // Small velocities may be rounded away by vanilla. Let normal
            // collision handling settle the last fraction onto the known floor.
            if(++blocked>12)throw new IllegalStateException("Landen op de werkvloer lukt niet.");
            player.setDeltaMovement(0,-.08,0);
            return false;
        }
        BlockPos cell=feet(player);
        if(flat<.01 && here.y>=end.y-.05 && here.y<=end.y+1.2 && floorAt(target)
                && (cell.equals(target) || cell.equals(target.above()))){
            if(supported(mc) && cell.equals(target))return true;
            // Settle onto a lower floor (soul sand, slab, path) in this column.
            if(++blocked>60)throw new IllegalStateException("Landen op de werkvloer lukt niet.");
            velocity=Vec3.ZERO;
            player.setDeltaMovement((end.x-here.x)*.5,-Math.min(.2,Math.max(.04,here.y-end.y)),(end.z-here.z)*.5);
            return false;
        }
        Vec3 goal=waypoint(here);
        if(goal==null && obstacle!=null){velocity=Vec3.ZERO;player.setDeltaMovement(Vec3.ZERO);blocked=0;return false;}
        if(goal==null && holding>0){
            velocity=Vec3.ZERO;player.setDeltaMovement(Vec3.ZERO);blocked=0;
            if(++waited>20*30)throw new IllegalStateException("Chunks op de route laden niet. Kom dichterbij of verhoog je render distance.");
            return false;
        }
        if(goal!=null)waited=0;
        if(goal==null){
            velocity=Vec3.ZERO;
            if(++blocked>24)throw new IllegalStateException("Geen vrije doorgang bij "+feet(player).toShortString()+".");
            return false;
        }
        Vec3 delta=goal.subtract(here);
        double length=delta.length();
        if(previous!=null && previous.distanceToSqr(here)<.0001 && velocity.lengthSqr()>.001) {
            if(++stuck>22)throw new IllegalStateException("De server houdt de speler tegen. Controleer de route.");
        } else stuck=0;
        previous=here;
        double limit=Steering.limit(cruise);
        // Near the end of what is loaded: slow down so the server can send
        // the next chunks before we get there, instead of stopping dead.
        if(!path.isEmpty() && !path.peekLast().equals(target) && !mc.level.hasChunkAt(target)
                && here.distanceToSqr(Vec3.atBottomCenterOf(path.peekLast()))<32*32 || edge)limit=Math.min(limit,.45);
        if(Math.abs(delta.y)>.001)limit=Math.min(limit,.36*length/Math.abs(delta.y));
        double speed=Math.min(length,Steering.step(length+beyond,velocity.length(),limit));
        Vec3 v=delta.normalize().scale(speed);
        if(length>speed*1.6 && velocity.lengthSqr()>.0001 && velocity.dot(v)>0){
            Vec3 blended=velocity.normalize().lerp(v.normalize(),.58).normalize().scale(speed);
            Vec3 next=here.add(blended);
            if(clear(here,next) && clear(next,goal))v=blended;
        }
        if(!mc.level.noBlockCollision(player,player.getBoundingBox().expandTowards(v).deflate(.0001))){
            // A low step such as soul sand to a full block: rise first.
            var box=player.getBoundingBox();
            var flatMove=new Vec3(v.x,0,v.z);
            for(double up=.15;up<=.61;up+=.15){
                var raised=box.move(0,up,0).deflate(.0001);
                if(mc.level.noBlockCollision(player,box.expandTowards(0,up,0).deflate(.0001))
                        && mc.level.noBlockCollision(player,raised.expandTowards(flatMove))){
                    velocity=Vec3.ZERO;player.setDeltaMovement(0,Math.min(up,.2),0);
                    if(++blocked>40) throw new IllegalStateException("Obstakel bij "+feet(player).toShortString()+".");
                    return false;
                }
            }
            path.clear();velocity=Vec3.ZERO;
            if(++blocked>20) throw new IllegalStateException("Obstakel bij "+feet(player).toShortString()+".");
            return false;
        }
        blocked=0;velocity=v;
        player.setDeltaMovement(v);
        return false;
    }
}
