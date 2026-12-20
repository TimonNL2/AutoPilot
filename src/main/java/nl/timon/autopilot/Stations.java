package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.*;

/** Calibrated by the user, scoped to this player and this dimension. */
final class Stations {
    static final int MAX=128;
    record Chest(String dim,Job.Pos stand,Job.Pos box,String type,Job.Pos other,boolean source) {
        boolean shulker(){return type.endsWith("shulker_box");}
        boolean contains(String world,Job.Pos at){return world.equals(dim) && (box.equals(at)||at.equals(other));}
        boolean matches(AbstractContainerMenu menu){
            return shulker()? menu instanceof ShulkerBoxMenu
                : menu instanceof ChestMenu chest && chest.getRowCount()==(other==null?3:6);
        }
    }
    // A hint only. The contents are checked again after every open.
    final transient Map<Chest,String> labels=new HashMap<>();
    static String label(AbstractContainerMenu menu){
        String name=null;
        for(int i=0;i<menu.slots.size()-36;i++) {
            ItemStack stack=menu.getSlot(i).getItem();
            if(stack.isEmpty()) continue;
            String id=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            if(!stack.getComponentsPatch().isEmpty() || name!=null && !name.equals(id))return "*";
            name=id;
        }
        return name==null?"":name;
    }
    record Farm(String dim,Job.Pos stand,float yaw,float pitch,double x,double y,double z) {
        boolean exact(){return x!=0 || y!=0 || z!=0;}
    }
    final ArrayList<Chest> chests=new ArrayList<>();
    /** Block ids (without minecraft:) that are never mined. */
    final ArrayList<String> blacklist=new ArrayList<>();
    /** Regions that are never spawnproofed or dug through, such as farms. */
    final ArrayList<Proof.Zone> zones=new ArrayList<>();
    Farm farm;
    record Portal(Job.Pos gate, Job.Pos exit) {}
    final Map<String,Portal> portals=new HashMap<>();
    boolean fly;
    int flySpeed=2,cruise=2;
    boolean reconnect=true;
    // Remember the routes the player flies by hand and reuse them for travel.
    boolean learn=true;
    static String dim(Minecraft c){return c.level.dimension().identifier().toString();}
    void addPortal(Minecraft c) {
        BlockPos here=c.player.blockPosition();
        String key=dim(c);
        if(!key.equals("minecraft:overworld") && !key.equals("minecraft:the_nether"))
            throw new IllegalArgumentException("Gebruik een Netherportaal.");
        if(!Flight.supported(c) || c.level.getBlockState(here).getBlock()==Blocks.NETHER_PORTAL)
            throw new IllegalArgumentException("Ga op de grond vlak voor het portaal staan.");
        BlockPos best=null;
        for(var p:BlockPos.betweenClosed(here.offset(-4,-2,-4),here.offset(4,2,4))){
            if(c.level.getBlockState(p).getBlock()==Blocks.NETHER_PORTAL
               && c.level.getBlockState(p.below()).getBlock()==Blocks.OBSIDIAN
               && (best==null || p.distSqr(here)<best.distSqr(here))) best=p.immutable();
        }
        if(best==null) throw new IllegalArgumentException("Geen actief portaal binnen vier blokken.");
        portals.put(key,new Portal(point(best),point(here)));
    }
    static Job.Pos point(BlockPos p) { return new Job.Pos(p.getX(),p.getY(),p.getZ()); }
    static boolean supported(Block block) {
        return block==Blocks.CHEST || block==Blocks.BARREL || block instanceof ShulkerBoxBlock;
    }
    static Job.Pos other(Minecraft c,BlockPos block){
        var s=c.level.getBlockState(block);
        if(s.getBlock()!=Blocks.CHEST || s.getValue(ChestBlock.TYPE)==ChestType.SINGLE)return null;
        return point(block.relative(ChestBlock.getConnectedDirection(s)));
    }
    Chest find(String dim,Job.Pos p){
        for(var b:chests) if(b.contains(dim,p))return b;
        return null;
    }
    void remove(Chest b){chests.remove(b);labels.remove(b);}
    void clear(){chests.clear();labels.clear();}
    Chest setSource(Chest b,boolean source){
        int i=chests.indexOf(b);
        if(i<0)throw new IllegalArgumentException("Opslagpunt is gewijzigd.");
        Chest n=new Chest(b.dim,b.stand,b.box,b.type,b.other,source);
        chests.set(i,n);labels.remove(b);return n;
    }
    boolean valid(Minecraft c,Chest b){
        if(!chests.contains(b) || !dim(c).equals(b.dim))return false;
        BlockPos at=Work.pos(b.box);
        return c.level.hasChunkAt(at) && Work.id(c.level.getBlockState(at)).equals(b.type)
            && Objects.equals(other(c,at),b.other)
            && (b.other==null || c.level.hasChunkAt(Work.pos(b.other)) && b.box.equals(other(c,Work.pos(b.other))));
    }
    Chest addChest(Minecraft c,BlockPos block) {
        if(block==null || !supported(c.level.getBlockState(block).getBlock()))
            throw new IllegalArgumentException("Kies een gewone kist, vat of shulkerbox.");
        if(!c.player.onGround() && !c.player.getAbilities().flying)
            throw new IllegalArgumentException("Ga op de grond staan of vlieg stil.");
        return register(c,block,c.player.blockPosition());
    }
    Chest register(Minecraft c,BlockPos block,BlockPos feet){
        var s=c.level.getBlockState(block);
        String d=dim(c); Job.Pos partner=other(c,block);
        Chest old=find(d,point(block));
        if(old!=null)remove(old);
        if(partner!=null && (old=find(d,partner))!=null)remove(old);
        if(chests.size()>=MAX)throw new IllegalArgumentException("Maximaal "+MAX+" opslagpunten.");
        Chest b=new Chest(d,point(feet),point(block),Work.id(s),partner,false);
        chests.add(b);return b;
    }
    void setFarm(Minecraft c) {
        // Take the exact position and view, also while hovering or on a slab.
        var p=c.player;
        farm=new Farm(dim(c),point(Flight.feet(p)),p.getYRot(),p.getXRot(),p.getX(),p.getY(),p.getZ());
    }
}
