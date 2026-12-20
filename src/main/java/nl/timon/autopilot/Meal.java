package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import java.util.Set;
import java.util.function.Consumer;

/** Eats safe food from the inventory while a task runs, then gives the hand back to the task. */
final class Meal {
    /** Food that poisons, teleports, gives hunger or is too valuable to eat on autopilot. */
    static final Set<String> AVOID=Set.of("rotten_flesh","spider_eye","poisonous_potato","pufferfish","chorus_fruit",
        "suspicious_stew","chicken","golden_apple","enchanted_golden_apple");
    private final Consumer<String> log;
    private boolean eating, warned;
    private int ticks, previous=-1, waitFood;

    Meal(Consumer<String> log){this.log=log;}

    boolean busy(){return eating;}

    /** True when hunger or a low health bar with room to regenerate asks for food. */
    static boolean hungry(int food,float health){return food<=14 || food<20 && health<14;}

    static boolean safe(String id){return !AVOID.contains(id);}

    /** @return true while eating, so the task waits this tick. */
    boolean tick(Minecraft mc){
        var p=mc.player;
        if(p==null || mc.gameMode==null){stop(mc);return false;}
        if(eating){
            if(p.isUsingItem() && ++ticks<=80){mc.options.keyUse.setDown(true);return true;}
            boolean ate=ticks>0 && !p.isUsingItem();
            stop(mc);
            if(!ate || !hungry(p.getFoodData().getFoodLevel(),p.getHealth()))return false;
            ticks=0;
        }
        if(waitFood>0){waitFood--;return false;}
        if(!hungry(p.getFoodData().getFoodLevel(),p.getHealth()) || mc.gui.screen()!=null)return false;
        var inv=p.getInventory();
        int best=-1,value=0;
        for(int i=0;i<36;i++){
            ItemStack s=inv.getItem(i);
            var food=s.isEmpty()?null:s.get(DataComponents.FOOD);
            if(food==null || !safe(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()))continue;
            int v=food.nutrition()*10+(i<9?1:0);
            if(v>value){value=v;best=i;}
        }
        if(best<0){
            if(!warned){warned=true;log.accept("Honger, maar geen veilig eten in je inventory.");}
            waitFood=200;return false;
        }
        warned=false;
        if(best>=9){
            var menu=p.inventoryMenu;
            if(p.containerMenu!=menu || !menu.getCarried().isEmpty()){waitFood=20;return false;}
            int target=inv.getSelectedSlot();
            for(int i=0;i<9;i++)if(inv.getItem(i).isEmpty()){target=i;break;}
            int slot=menu.findSlot(inv,best).orElse(-1);
            if(slot<0){waitFood=20;return false;}
            mc.gameMode.handleContainerInput(menu.containerId,slot,target,ContainerInput.SWAP,p);
            best=target;
        }
        previous=inv.getSelectedSlot();
        inv.setSelectedSlot(best);
        var result=mc.gameMode.useItem(p,InteractionHand.MAIN_HAND);
        if(!result.consumesAction() || !p.isUsingItem()){
            inv.setSelectedSlot(previous);previous=-1;waitFood=100;return false;
        }
        eating=true;ticks=0;mc.options.keyUse.setDown(true);
        log.accept("Eten • "+p.getMainHandItem().getHoverName().getString());
        return true;
    }

    /** Release the use key and restore the hotbar slot. */
    void stop(Minecraft mc){
        if(!eating)return;
        eating=false;
        if(mc.options!=null)mc.options.keyUse.setDown(false);
        if(mc.player!=null){
            if(mc.player.isUsingItem() && mc.gameMode!=null)mc.gameMode.releaseUsingItem(mc.player);
            if(previous>=0)mc.player.getInventory().setSelectedSlot(previous);
        }
        previous=-1;
    }
}
