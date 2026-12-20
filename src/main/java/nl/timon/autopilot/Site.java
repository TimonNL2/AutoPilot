package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import java.util.*;

/** Choose a single row with a parallel aisle outside the excavation. */
final class Site {
    final BlockPos stand;
    final List<BlockPos> pads;
    final Minecraft mc;
    BlockPos feet(int i){return stand.offset(pads.get(i).subtract(pads.getFirst()));}
    private Site(Minecraft mc,BlockPos stand,List<BlockPos> pads){this.mc=mc;this.stand=stand;this.pads=pads;}
    private static boolean floor(Minecraft mc,BlockPos p){
        var level=mc.level;
        if(!level.hasChunkAt(p) || p.getY()<level.getMinY()+1 || p.getY()+1>level.getMaxY()
            || !level.getWorldBorder().isWithinBounds(p) || !level.getBlockState(p).isAir()
            || !level.getBlockState(p.above()).isAir())return false;
        BlockPos base=p.below();var s=level.getBlockState(base);
        String key=Work.id(s).replace("minecraft:","");
        return (Job.TERRAIN.contains(key)||Job.MATERIALS.contains(key) || key.endsWith("_planks") || key.equals("bedrock"))
            && !s.hasBlockEntity() && !(s.getBlock() instanceof FallingBlock)
            && s.getFluidState().isEmpty() && s.isCollisionShapeFullBlock(level,base)
            && !(level.getBlockState(p.above(2)).getBlock() instanceof FallingBlock);
    }
    static boolean pad(Minecraft mc,BlockPos p){
        if(!floor(mc,p))return false;
        for(var d:Direction.Plane.HORIZONTAL){
            var n=p.relative(d);
            if(!mc.level.hasChunkAt(n))return false;
            var state=mc.level.getBlockState(n);
            if(!state.getFluidState().isEmpty() || !mc.level.getBlockState(n.above()).getFluidState().isEmpty()
               || state.getBlock()==Blocks.CHEST || state.getBlock()==Blocks.NETHER_PORTAL ||
               state.getBlock()==Blocks.FIRE || state.getBlock()==Blocks.SOUL_FIRE)return false;
        }
        return true;
    }
    private static boolean outside(BlockPos p,Job j){
        return p.getX()<Math.min(j.a().x(),j.b().x()) || p.getX()>Math.max(j.a().x(),j.b().x())
            || p.getZ()<Math.min(j.a().z(),j.b().z()) || p.getZ()>Math.max(j.a().z(),j.b().z());
    }
    private static boolean reserved(Stations st,String dim,BlockPos p){
        var point=Stations.point(p);
        if(st.farm!=null && st.farm.dim().equals(dim) && point.equals(st.farm.stand()))return true;
        if(st.portals.containsKey(dim) && Work.pos(st.portals.get(dim).gate()).distSqr(p)<=9)return true;
        for(var b:st.chests)if(b.dim().equals(dim) && (b.stand().equals(point) || b.contains(dim,point)))return true;
        return false;
    }
    static Site choose(Minecraft mc,Stations st,Job j,int want){
        String dim=Stations.dim(mc);
        int x0=Math.min(j.a().x(),j.b().x()),x1=Math.max(j.a().x(),j.b().x());
        int z0=Math.min(j.a().z(),j.b().z()),z1=Math.max(j.a().z(),j.b().z());
        int y0=Math.min(j.a().y(),j.b().y()),y1=Math.max(j.a().y(),j.b().y());
        int y=Math.clamp(mc.player.getBlockY(),y0-1,y1+2);
        var here=mc.player.blockPosition();
        var candidates=new ArrayList<BlockPos>();
        for(int x=x0-5;x<=x1+5;x++)for(int z=z0-5;z<=z1+5;z++){
            if(x>=x0 && x<=x1 && z>=z0 && z<=z1)continue;
            for(int dy=-3;dy<=3;dy++){
                var p=new BlockPos(x,y+dy,z);
                if(floor(mc,p) && !reserved(st,dim,p))candidates.add(p);
            }
        }
        candidates.sort(Comparator.comparingDouble(p->p.distSqr(here)+2*Math.abs(p.getY()-y)));
        Site best=null;
        for(var start:candidates.subList(0,Math.min(256,candidates.size()))){
            for(var d:Direction.Plane.HORIZONTAL){
                for(int sign:new int[]{1,-1}){
                    var pads=new ArrayList<BlockPos>();
                    var next=d.getClockWise();
                    for(int i=0;i<want;i++){
                        var feet=start.relative(next,i*sign);
                        var p=feet.relative(d);
                        if(!outside(feet,j) || !outside(p,j) || !floor(mc,feet) || !pad(mc,p)
                           || reserved(st,dim,p) || p.equals(here) || p.distSqr(start)>110
                           || p.getX()<x0-6 || p.getX()>x1+6 || p.getZ()<z0-6 || p.getZ()>z1+6)break;
                        if(st.chests.stream().anyMatch(b->b.dim().equals(dim)
                          && Work.pos(b.box()).distSqr(p)<4))break;
                        pads.add(p);
                    }
                    if(!pads.isEmpty() && (best==null || pads.size()>best.pads.size())){
                        best=new Site(mc,start,pads);
                        if(pads.size()>=want)return best;
                    }
                }
            }
        }
        return best;
    }
    record Bench(BlockPos table,BlockPos feet,int steps){}
    Bench nearest(Atlas atlas,Job job,Set<BlockPos> bad){
        atlas.refreshTables(mc.level,stand);
        Bench best=null;
        for(var p:atlas.tables(mc.level,stand,96)){
            if(bad.contains(p))continue;
            for(var tmp:BlockPos.betweenClosed(p.offset(-3,-1,-3),p.offset(3,1,3))){
                if(!floor(mc,tmp) || !outside(tmp,job))continue;
                int steps=stand.distManhattan(tmp);
                if(best!=null && steps>=best.steps())continue;
                var eye=Vec3.atBottomCenterOf(tmp).add(0,1.62,0);
                if(Containers.line(mc,eye,Vec3.atCenterOf(p),p)!=null)best=new Bench(p,tmp.immutable(),steps);
            }
        }
        return best;
    }
}
