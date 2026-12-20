package nl.timon.autopilot;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** One cell per voxel, ordered high to low, then north to south, then west to east.
 * Unknown chunks have a distinct class and are never interpreted as air. */
final class Survey {
    final int x,z,top,bottom,width,depth;
    final String dimension;
    private final String[] layers;
    private final int[] counts=new int[8];
    Survey(Job j, ClientLevel world) {
        dimension=world.dimension().identifier().toString();
        x=Math.min(j.a().x(),j.b().x());z=Math.min(j.a().z(),j.b().z());
        top=Math.max(j.a().y(),j.b().y());bottom=Math.min(j.a().y(),j.b().y());
        width=Math.abs(j.a().x()-j.b().x())+1;depth=Math.abs(j.a().z()-j.b().z())+1;
        layers=new String[top-bottom+1];
        for(int y=top;y>=bottom;y--) refresh(world,y,Set.of());
    }
    void refresh(ClientLevel world,int y,Set<BlockPos> skipped) {
        if(y>top || y<bottom || !dimension.equals(world.dimension().identifier().toString())) return;
        char[] layer=new char[width*depth];
        String prev=layers[top-y];
        for(int i=0;i<layer.length;i++){
            BlockPos p=new BlockPos(x+i%width,y,z+i/width);
            int kind=!world.hasChunkAt(p)?6:skipped.contains(p)?7:classify(world.getBlockState(p));
            layer[i]=(char)('0'+kind);
            if(prev!=null) counts[prev.charAt(i)-'0']--;
            counts[kind]++;
        }
        layers[top-y]=new String(layer);
    }
    static int classify(BlockState state){
        if(state.isAir())return 0;
        if(!state.getFluidState().isEmpty())return state.getFluidState().is(FluidTags.LAVA)?3:2;
        if(state.getBlock() instanceof FallingBlock)return 4;
        if(state.hasBlockEntity() || state.getBlock().defaultDestroyTime()<0)return 5;
        return 1;
    }
}
