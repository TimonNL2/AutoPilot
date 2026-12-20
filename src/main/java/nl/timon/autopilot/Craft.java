package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import java.util.*;
import static nl.timon.autopilot.DepotPlan.*;
import static nl.timon.autopilot.Containers.require;

/** One normal vanilla recipe at a time. Never shift-click an unverified result. */
final class Craft {
    private final Minecraft mc;
    private AbstractContainerMenu menu;
    private Part product;
    private int[] grid;
    private int step, delay, wait, before;
    private boolean taken;
    Craft(Minecraft mc){this.mc=mc;}
    static Part part(ItemStack s){
        if(s.isEmpty() || !s.getComponentsPatch().isEmpty())return Part.NONE;
        Item item=s.getItem();
        if(!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft"))return Part.NONE;
        if(item==Items.CHEST)return Part.CHEST;
        if(item==Items.CRAFTING_TABLE)return Part.BENCH;
        if(item==Items.SHULKER_SHELL)return Part.SHELL;
        if(item instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock)return Part.BOX;
        if(item.builtInRegistryHolder().is(ItemTags.PLANKS))return Part.PLANK;
        if(item.builtInRegistryHolder().is(ItemTags.LOGS))return Part.LOG;
        return Part.NONE;
    }
    Stock stock(){
        int[] counts=new int[Part.values().length];
        for(var s:mc.player.getInventory().getNonEquipmentItems())counts[part(s).ordinal()]+=s.getCount();
        return new Stock(counts[0],counts[1],counts[2],counts[3],counts[4],counts[5]);
    }
    private int count(Part k){
        int n=0;
        for(var s:mc.player.getInventory().getNonEquipmentItems())if(part(s)==k)n+=s.getCount();
        return n;
    }
    int find(Part kind){
        for(int i=0;i<36;i++)if(part(mc.player.getInventory().getItem(i))==kind)return i;
        return -1;
    }
    void select(Part kind){
        int i=find(kind);require(i>=0,"Bouwmateriaal ontbreekt.");
        var inv=mc.player.getInventory();
        if(i>8){
            var menu=mc.player.inventoryMenu;
            int hot=inv.getSelectedSlot();
            for(int j=0;j<9;j++)if(inv.getItem(j).isEmpty()){hot=j;break;}
            Containers.click(mc,menu,menu.findSlot(inv,i).orElseThrow(),hot,ContainerInput.SWAP);
            i=hot;
        }
        inv.setSelectedSlot(i);
    }
    boolean busy(){return product!=null;}
    void start(Part which){
        var m=mc.player.containerMenu;
        boolean table=m instanceof CraftingMenu;
        require(!busy() && (table || m==mc.player.inventoryMenu) && m.getCarried().isEmpty(),"Craftingmenu gewijzigd.");
        for(int i=0;i<=(table?9:4);i++)require(m.getSlot(i).getItem().isEmpty(),"Maak het craftingveld leeg.");
        require(mc.player.getInventory().getFreeSlot()>=0,"Een vrij slot nodig om te craften.");
        grid=switch(which){
            case PLANK -> new int[]{1};
            case BENCH -> table?new int[]{1,2,4,5}:new int[]{1,2,3,4};
            case CHEST -> new int[]{1,2,3,4,6,7,8,9};
            case BOX -> new int[]{2,5,8};
            default -> throw new IllegalStateException("Onbekend recept.");
        };
        require(table || grid[grid.length-1]<=4,"Werkbank vereist.");
        product=which;menu=m;before=count(which);step=delay=wait=0;taken=false;
    }
    private Part ingredient(int i){
        return switch(product){
            case PLANK -> Part.LOG;
            case BENCH,CHEST -> Part.PLANK;
            case BOX -> i==1?Part.CHEST:Part.SHELL;
            default -> Part.NONE;
        };
    }
    void tick(){
        require(menu==mc.player.containerMenu,"Craftingmenu gesloten.");
        require(++wait<180,"Server bevestigt het recept niet.");
        if(delay>0){delay--;return;}
        if(!menu.getCarried().isEmpty())return;
        if(taken){
            if(count(product)<before+(product==Part.PLANK?4:1))return;
            for(int i:grid)if(!menu.getSlot(i).getItem().isEmpty())return;
            if(!menu.getSlot(0).getItem().isEmpty())return;
            product=null;menu=null;return;
        }
        for(int i=0;i<step;i++){
            var stack=menu.getSlot(grid[i]).getItem();
            // The server may reconcile several predicted slots in separate packets.
            // Never put down a second ingredient while that update is in flight.
            if(part(stack)!=ingredient(i) || stack.getCount()!=1)return;
        }
        if(step<grid.length){
            int src=find(ingredient(step));require(src>=0,"Onvoldoende ingrediënten.");
            int from=menu.findSlot(mc.player.getInventory(),src).orElseThrow();
            int to=grid[step];
            require(menu.getSlot(to).getItem().isEmpty(),"Craftingveld bezet.");
            Containers.split(mc,menu,from,to,1);step++;delay=3;return;
        }
        ItemStack result=menu.getSlot(0).getItem();
        if(result.isEmpty())return;
        require(part(result)==product && result.getCount()==(product==Part.PLANK?4:1),"Onverwacht craftingresultaat.");
        Containers.click(mc,menu,0,0,ContainerInput.QUICK_MOVE);
        taken=true;delay=6;
    }
    void disconnected(){product=null;menu=null;}
    void cancel(){
        if(product!=null && mc.player!=null && menu==mc.player.containerMenu
            && menu==mc.player.inventoryMenu && menu.getCarried().isEmpty()){
            for(int i=0;i<step;i++){
                var stack=menu.getSlot(grid[i]).getItem();
                if(part(stack)==ingredient(i) && stack.getCount()==1)
                    Containers.click(mc,menu,grid[i],0,ContainerInput.QUICK_MOVE);
            }
        }
        product=null;menu=null;
    }
}
