package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.tags.ItemTags;

final class Containers {
    static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    static void face(Minecraft mc,Vec3 target){
        var delta=target.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
    }
    static BlockHitResult line(Minecraft mc,Vec3 eye,Vec3 target,BlockPos block){
        var hit=mc.level.clip(new ClipContext(eye,target,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,mc.player));
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(block)
            && eye.distanceTo(hit.getLocation())<mc.player.blockInteractionRange()-.025 ? hit:null;
    }
    static void open(Minecraft mc,BlockPos p){
        var a=mc.player;
        var hit=line(mc,a.getEyePosition(),Vec3.atCenterOf(p),p);
        require(hit!=null && a.isWithinBlockInteractionRange(p,0),"Geen zicht op opslag of werkbank.");
        require(a.containerMenu==a.inventoryMenu && a.inventoryMenu.getCarried().isEmpty(),"Sluit het menu.");
        var inv=a.getInventory(); int hand=-1;
        for(int i=0;i<9;i++){
            var stack=inv.getItem(i);
            var holder=stack.getItem().builtInRegistryHolder();
            if(stack.isEmpty() || holder.is(ItemTags.PICKAXES) || holder.is(ItemTags.SHOVELS)
               || holder.is(ItemTags.AXES) || holder.is(ItemTags.HOES)){hand=i;break;}
        }
        if(hand<0 && inv.getFreeSlot()>=0){
            int slot=a.inventoryMenu.findSlot(inv,inv.getFreeSlot()).orElseThrow();
            hand=inv.getSelectedSlot();
            click(mc,a.inventoryMenu,slot,hand,ContainerInput.SWAP);
        }
        require(hand>=0 && !a.isShiftKeyDown(),"Houd een houweel of lege plek in je hotbar en laat Shift los.");
        inv.setSelectedSlot(hand);face(mc,hit.getLocation());
        mc.gameMode.useItemOn(a,InteractionHand.MAIN_HAND,hit);
    }
    static void click(Minecraft mc,AbstractContainerMenu m,int slot,int button,ContainerInput input){
        require(m==mc.player.containerMenu && slot>=0 && slot<m.slots.size(),"Menu gewijzigd.");
        mc.gameMode.handleContainerInput(m.containerId,slot,button,input,mc.player);
    }
    // Complete a small atomic stack split before yielding to the next tick.
    static void split(Minecraft mc,AbstractContainerMenu m,int from,int to,int count){
        var out=m.getSlot(to); var stack=m.getSlot(from).getItem();var dest=out.getItem();
        require(m.getCarried().isEmpty() && count>0 && count<=stack.getCount() && out.mayPlace(stack)
            && (dest.isEmpty() || net.minecraft.world.item.ItemStack.isSameItemSameComponents(stack,dest))
            && out.getMaxStackSize(stack)-dest.getCount()>=count,"Slot niet vrij.");
        boolean all=count==stack.getCount();
        click(mc,m,from,0,ContainerInput.PICKUP);
        if(all)click(mc,m,to,0,ContainerInput.PICKUP);
        else for(int i=0;i<count && !m.getCarried().isEmpty();i++)click(mc,m,to,1,ContainerInput.PICKUP);
        if(!m.getCarried().isEmpty())click(mc,m,from,0,ContainerInput.PICKUP);
        require(m.getCarried().isEmpty(),"Controleer het item aan de muis.");
    }
}
