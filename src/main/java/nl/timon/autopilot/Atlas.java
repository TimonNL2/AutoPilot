package nl.timon.autopilot;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import java.util.*;

/** Loaded terrain is read directly from the game. Keep compact block palettes
 * from recently unloaded chunks as route hints only, never as action targets. */
final class Atlas {
    private static final int CAP=768;
    private record Key(String dim,int x,int z) {}
    private record View(int minY,LevelChunkSection[] layers) {}
    private final Map<Key,LevelChunk> live=new HashMap<>();
    private final LinkedHashMap<Key,View> past=new LinkedHashMap<>(128,.75f,true);
    private final Map<String,LinkedHashSet<BlockPos>> tracks=new HashMap<>();
    private final Map<Key,List<BlockPos>> tables=new HashMap<>();
    private final Deque<Key> refresh=new ArrayDeque<>();
    // Chunks with Nether fortress or bastion blocks, or a spawner.
    private final Set<Key> danger=new HashSet<>();
    static boolean dangerous(BlockState s){
        var b=s.getBlock();
        return b==Blocks.NETHER_BRICKS || b==Blocks.NETHER_BRICK_FENCE || b==Blocks.NETHER_BRICK_STAIRS || b==Blocks.SPAWNER
            || b==Blocks.POLISHED_BLACKSTONE_BRICKS || b==Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS || b==Blocks.GILDED_BLACKSTONE
            || b==Blocks.CHISELED_POLISHED_BLACKSTONE || b==Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS || b==Blocks.POLISHED_BLACKSTONE_BRICK_WALL;
    }
    private void index(Key k, LevelChunk chunk){
        var next=new ArrayList<BlockPos>();
        var levels=chunk.getSections();
        int risky=0;
        for(var section:levels){
            if(risky>=24 || section.hasOnlyAir() || !section.maybeHas(Atlas::dangerous))continue;
            for(int j=0;j<4096 && risky<24;j++){
                var st=section.getBlockState(j&15,j>>8,(j>>4)&15);
                if(dangerous(st))risky+=st.getBlock()==Blocks.SPAWNER?24:1;
            }
        }
        if(risky>=24)danger.add(k);else danger.remove(k);
        for(int i=0;i<levels.length;i++){
            var section=levels[i];
            if(section.hasOnlyAir() || !section.maybeHas(s->s.getBlock()==Blocks.CRAFTING_TABLE))continue;
            for(int j=0;j<4096 && next.size()<128;j++){
                int x=j&15, y=j>>8, z=(j>>4)&15;
                if(section.getBlockState(x,y,z).getBlock()==Blocks.CRAFTING_TABLE)
                    next.add(new BlockPos(k.x*16+x,chunk.getMinY()+i*16+y,k.z*16+z));
            }
        }
        if(next.isEmpty())tables.remove(k);else tables.put(k,next);
    }
    /** Within a chunk of a fortress, bastion or spawner seen this session. */
    boolean risky(ClientLevel level,BlockPos p){
        if(danger.isEmpty())return false;
        String dim=level.dimension().identifier().toString();
        int cx=p.getX()>>4,cz=p.getZ()>>4;
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)if(danger.contains(new Key(dim,cx+x,cz+z)))return true;
        return false;
    }
    List<BlockPos> tables(ClientLevel level,BlockPos near,int radius){
        var found=new ArrayList<BlockPos>();
        String dim=level.dimension().identifier().toString();
        tables.forEach((k,group)->{
            if(k.dim.equals(dim))for(var p:group)if(p.distSqr(near)<=radius*radius && level.hasChunkAt(p)
                && level.getBlockState(p).getBlock()==Blocks.CRAFTING_TABLE)found.add(p);
        });
        found.sort(Comparator.comparingDouble(p->p.distSqr(near)));
        return found;
    }
    void refreshTables(ClientLevel level,BlockPos center){
        String dim=level.dimension().identifier().toString();
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            var k=new Key(dim,(center.getX()>>4)+x,(center.getZ()>>4)+z);
            var chunk=live.get(k); if(chunk!=null)index(k,chunk);
        }
    }
    private record Tile(int x,int z,boolean loaded,String cells) {}
    private record Overview(int y,int minX,int minZ,int side,List<Tile> tiles) {}
    private static Key key(ClientLevel level,ChunkPos p) {
        return new Key(level.dimension().identifier().toString(),p.x(),p.z());
    }
    void install(){
        ClientChunkEvents.CHUNK_LOAD.register((world,chunk)->{
            Key k=key(world,chunk.getPos()); if(live.put(k,chunk)==null)refresh.addLast(k);past.remove(k);index(k,chunk);
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((world,chunk)->{
            Key k=key(world,chunk.getPos()); if(live.remove(k,chunk)){refresh.remove(k);save(k,chunk);}
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener,c)->{live.clear();past.clear();tracks.clear();tables.clear();refresh.clear();danger.clear();});
    }
    void changedWorld(ClientLevel newLevel){
        // Some portal transitions do not issue individual unload callbacks.
        // Keep only palettes, not a reference to the old world or its entities.
        live.entrySet().removeIf(e->{
            if(e.getValue().getLevel()==newLevel)return false;
            refresh.remove(e.getKey());if(newLevel!=null)save(e.getKey(),e.getValue());
            return true;
        });
    }
    private void save(Key k,LevelChunk chunk){
        var from=chunk.getSections();
        var copy=new LevelChunkSection[from.length];
        for(int i=0;i<from.length;i++) if(!from[i].hasOnlyAir())copy[i]=from[i].copy();
        past.put(k,new View(chunk.getMinY(),copy));
        if(past.size()>CAP){var expired=past.keySet().iterator().next();past.remove(expired);tables.remove(expired);}
    }
    BlockState known(ClientLevel world,BlockPos p) {
        if(world.hasChunkAt(p))return world.getBlockState(p);
        var v=past.get(new Key(world.dimension().identifier().toString(),p.getX()>>4,p.getZ()>>4));
        if(v==null)return null;
        int idx=(p.getY()-v.minY)>>4;
        if(idx<0 || idx>=v.layers.length)return null;
        var section=v.layers[idx];
        return section==null?Blocks.AIR.defaultBlockState():section.getBlockState(p.getX()&15,p.getY()&15,p.getZ()&15);
    }
    void record(ClientLevel world,BlockPos feet){
        for(int i=0,n=Math.min(2,refresh.size());i<n;i++){
            Key k=refresh.removeFirst();var chunk=live.get(k);
            if(chunk!=null){index(k,chunk);refresh.addLast(k);}
        }
        var visited=tracks.computeIfAbsent(world.dimension().identifier().toString(),k->new LinkedHashSet<>());
        visited.add(feet.immutable());
        if(visited.size()>24576)visited.removeFirst();
    }
    // Fall back to the connected part of the player's trail through tunnels.
    List<BlockPos> trail(ClientLevel world,BlockPos start,BlockPos target){
        var visited=tracks.get(world.dimension().identifier().toString());
        if(visited==null || !visited.contains(start))return List.of();
        var parent=new HashMap<BlockPos,BlockPos>();
        var next=new ArrayDeque<BlockPos>();
        next.add(start);parent.put(start,start);
        BlockPos best=start;
        while(!next.isEmpty() && parent.size()<12000){
            var n=next.removeFirst();
            if(n.distSqr(target)<best.distSqr(target))best=n;
            if(best.equals(target))break;
            for(var d:net.minecraft.core.Direction.values()){
                var q=n.relative(d);
                if(visited.contains(q) && parent.putIfAbsent(q,n)==null)next.addLast(q);
            }
        }
        var result=new ArrayList<BlockPos>();
        for(var n=best;!n.equals(start);n=parent.get(n))result.add(n);
        Collections.reverse(result);return result;
    }
    Object overview(ClientLevel world,BlockPos feet){
        String dim=world.dimension().identifier().toString();
        int cx=feet.getX()>>4,cz=feet.getZ()>>4,y=feet.getY()-1;
        int r=live.keySet().stream().filter(k->k.dim.equals(dim))
            .mapToInt(k->Math.max(Math.abs(k.x-cx),Math.abs(k.z-cz))).max().orElse(4);
        r=Math.min(36,Math.max(4,r+2));
        List<Tile> tiles=new ArrayList<>();
        var keys=new ArrayList<>(live.keySet());keys.addAll(past.keySet());
        for(var k:keys) {
            if(!k.dim.equals(dim) || Math.abs(k.x-cx)>r || Math.abs(k.z-cz)>r) continue;
            var cells=new StringBuilder(16);
            for(int i=0;i<16;i++){
                var p=new BlockPos(k.x*16+(i%4)*4+2,y,k.z*16+(i/4)*4+2);
                var state=known(world,p);
                cells.append((char)('0'+(state==null?6:Survey.classify(state))));
            }
            tiles.add(new Tile(k.x,k.z,live.containsKey(k),cells.toString()));
        }
        return new Overview(y,cx-r,cz-r,r*2+1,tiles);
    }
    int visible(){return live.size();}
    int remembered(){return past.size();}
}
