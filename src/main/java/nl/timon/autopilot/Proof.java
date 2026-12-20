package nl.timon.autopilot;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.LightLayer;
import java.nio.file.*;
import java.util.*;

/** Spawnproofing: finds every block a mob could spawn on inside a despawn
 *  sphere, in small steps per tick. Only loaded chunks are read. */
final class Proof {
    /** Blocks that can be put on a spawn spot so nothing spawns there. */
    private static List<String> covers;
    static List<String> blocks(){
        if(covers!=null)return covers;
        var out=new ArrayList<String>();
        for(var b:AutoPilot.blocks())if(cover(b))out.add(b);
        return covers=List.copyOf(out);
    }
    /** True for an id that can cover a spawn spot. Needs no game registry. */
    static boolean cover(String b){
        return b.matches("[a-z0-9_]{1,64}") && (b.endsWith("_slab") || b.endsWith("_carpet") || b.endsWith("_button") || b.endsWith("_pressure_plate")
            || b.equals("glass") || b.endsWith("_stained_glass") || b.equals("tinted_glass") || b.endsWith("_glass_pane")
            || b.equals("glass_pane") || b.equals("rail") || b.equals("snow"));
    }
    /** A region the user keeps as is, such as a farm. Never proofed, never dug. */
    record Zone(String dim,Job.Pos a,Job.Pos b,String name){
        boolean contains(String d,BlockPos p){return contains(d,p.getX(),p.getY(),p.getZ());}
        boolean contains(String d,int x,int y,int z){
            return dim.equals(d) && x>=Math.min(a.x(),b.x()) && x<=Math.max(a.x(),b.x())
                && y>=Math.min(a.y(),b.y()) && y<=Math.max(a.y(),b.y())
                && z>=Math.min(a.z(),b.z()) && z<=Math.max(a.z(),b.z());
        }
    }
    /** Mobs never spawn closer than 24 blocks to the player. */
    static final int NEAR=24;
    final BlockPos center;
    final int radius;
    private final ClientLevel level;
    private final String dim;
    private final List<Zone> zones;
    private final int[] columns;
    private int next;
    final List<BlockPos> spots=new ArrayList<>();
    final Set<Long> unloaded=new HashSet<>();
    Proof(ClientLevel level,BlockPos center,int radius,List<Zone> zones){
        this.level=level;this.center=center.immutable();this.radius=radius;this.zones=zones;
        dim=level.dimension().identifier().toString();
        var list=new ArrayList<int[]>();
        for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)
            if(dx*dx+dz*dz<=radius*radius)list.add(new int[]{dx,dz});
        // Nearest columns first, so a partial scan is still useful.
        list.sort(Comparator.comparingInt(c->c[0]*c[0]+c[1]*c[1]));
        columns=new int[list.size()*2];
        for(int i=0;i<list.size();i++){columns[2*i]=list.get(i)[0];columns[2*i+1]=list.get(i)[1];}
    }
    boolean done(){return next*2>=columns.length;}
    int percent(){return (int)(100L*next*2/Math.max(1,columns.length));}
    /** Scan up to the given number of columns. True once the whole sphere is read. */
    boolean step(int budget){
        boolean nether=dim.endsWith("the_nether");
        var p=new BlockPos.MutableBlockPos();
        while(budget-->0 && !done()){
            int dx=columns[2*next],dz=columns[2*next+1];next++;
            int x=center.getX()+dx,z=center.getZ()+dz;
            if(!level.hasChunkAt(p.set(x,center.getY(),z))){unloaded.add(((long)(x>>4)<<32)^((z>>4)&0xffffffffL));continue;}
            int h=(int)Math.floor(Math.sqrt(radius*(double)radius-dx*dx-dz*dz));
            int lo=Math.max(level.getMinY()+1,center.getY()-h),hi=Math.min(level.getMaxY()-1,center.getY()+h);
            for(int y=hi;y>=lo;y--){
                int dy=y-center.getY();
                if(dx*dx+dy*dy+dz*dz<NEAR*NEAR)continue;
                p.set(x,y,z);
                if(spawnable(level,p,nether) && !excluded(p))spots.add(p.immutable());
            }
        }
        return done();
    }
    private boolean excluded(BlockPos p){
        for(var zone:zones)if(zone.contains(dim,p))return true;
        return false;
    }
        private static boolean empty(ClientLevel level,BlockPos p){
        var s=level.getBlockState(p);
        return s.isAir() || s.getCollisionShape(level,p).isEmpty() && s.getFluidState().isEmpty() && !s.isSignalSource()
            && !s.is(BlockTags.PREVENT_MOB_SPAWNING_INSIDE);
    }
    /** At least two free blocks above a valid floor: only there do the usual mobs fit. */
    static boolean spawnable(ClientLevel level,BlockPos p,boolean nether){
        if(!empty(level,p) || !empty(level,p.above()))return false;
        var below=p.below();
        var floor=level.getBlockState(below);
        if(!floor.isValidSpawn(level,below,nether?EntityTypes.ZOMBIFIED_PIGLIN:EntityTypes.ZOMBIE))return false;
        return level.getBrightness(LightLayer.BLOCK,p)<=(nether?11:0);
    }
    /** Despawn spheres from MiniHUD in this game instance, for this dimension. */
    record Sphere(int x,int y,int z,int radius){}
    static List<Sphere> minihud(Minecraft mc){
        var out=new ArrayList<Sphere>();
        var folder=FabricLoader.getInstance().getConfigDir().resolve("minihud");
        if(mc.level==null || !Files.isDirectory(folder))return out;
        String suffix="_dim_"+mc.level.dimension().identifier().toString().replace(':','_')+".json";
        var server=mc.getCurrentServer();
        String host=server==null?null:server.ip.replace(':','_');
        try(var files=Files.list(folder)){
            var list=files.filter(f->f.getFileName().toString().endsWith(suffix)).toList();
            // Prefer the file of this server; otherwise the most recent one.
            var pick=list.stream().filter(f->host!=null && f.getFileName().toString().startsWith(host+"_dim_")).findFirst()
                .or(()->list.stream().max(Comparator.comparingLong(f->f.toFile().lastModified())));
            if(pick.isEmpty())return out;
            var root=JsonParser.parseString(Files.readString(pick.get())).getAsJsonObject();
            var shapes=root.getAsJsonObject("shapes").getAsJsonArray("shapes");
            for(var e:shapes){
                var o=e.getAsJsonObject();
                if(!o.has("type") || !o.get("type").getAsString().equals("despawn_sphere"))continue;
                if(o.has("enabled") && !o.get("enabled").getAsBoolean())continue;
                var c=o.getAsJsonArray("center");
                int r=o.has("radius")?(int)Math.round(o.get("radius").getAsDouble()):128;
                out.add(new Sphere((int)Math.floor(c.get(0).getAsDouble()),(int)Math.floor(c.get(1).getAsDouble()),
                    (int)Math.floor(c.get(2).getAsDouble()),Math.max(NEAR,Math.min(128,r))));
            }
        }catch(Exception ex){AutoPilot.LOG.warn("MiniHUD-vormen niet gelezen",ex);}
        return out;
    }
}
