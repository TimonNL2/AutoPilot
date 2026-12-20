package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.*;
import java.util.function.Consumer;

/** Inventory work interrupts a mining task. The task and exact return point survive an interruption. */
final class Supplies {
    private final Minecraft mc;
    private final Stations stations;
    private final Consumer<String> log;
    private final Map<Item,Integer> reserve;
    private final Set<String> drops=new HashSet<>();
    private enum Phase { WORK, STORAGE, OPENING, TRANSFER, REPAIR, RETURN }
    private Phase phase=Phase.WORK;
    private BlockPos back;
    private final List<Stations.Chest> order=new ArrayList<>();
    private final Set<Stations.Chest> local=new HashSet<>();
    void local(Stations.Chest b){local.add(b);}
    private int box, ticks, transferred, pendingCount, beforeMove, toolSlot, wear, moved, hitDelay;
    private int sword=-1, storageRetry;
    private String returnDim;
    String dim() {
        return switch(phase){
            case STORAGE -> box<order.size()?order.get(box).dim():returnDim;
            case OPENING, TRANSFER -> destination.dim();
            case REPAIR -> stations.farm==null?returnDim:stations.farm.dim();
            default -> returnDim;
        };
    }
    boolean skipStorage(String reason) {
        if(phase!=Phase.OPENING && phase!=Phase.TRANSFER && phase!=Phase.STORAGE) return false;
        log.accept(reason); closeBox(); box++; phase=Phase.STORAGE;
        if(box>=order.size()) {
            storageRetry=600; phase=Phase.RETURN;
            log.accept("Geen geschikte opslag meer. Gelost • "+transferred+" items. Rest blijft bij je.");
        }
        return true;
    }
    boolean canResume(String dim,BlockPos feet){
        if(phase==Phase.RETURN && dim.equals(returnDim) && feet.distSqr(back)<=144){
            phase=Phase.WORK;log.accept("Terugweg versperd. Verder vanaf de huidige positie.");return true;
        }
        return false;
    }
    private boolean swapped, anyDrop;
    private Item tool;
    private AbstractContainerMenu opened;
    private Stations.Chest destination;
    String info="";
    Supplies(Minecraft mc, Stations stations, Consumer<String> log, Job job) {
        this.mc=mc; this.stations=stations; this.log=log;
        anyDrop=job.block().equals("all");
        if(job.block().equals("terrain")) drops.addAll(Job.TERRAIN);
        else drops.add(job.block());
        drops.addAll(List.of("cobblestone","cobbled_deepslate","dirt","flint","clay_ball","raw_copper","raw_iron",
            "raw_gold","gold_nugget","diamond","lapis_lazuli","emerald","coal","redstone","quartz","blackstone","netherrack"));
        reserve=job.unload()?Map.of():totals();
    }
    private Inventory inv(){return mc.player.getInventory();}
    private ItemStack item(int slot){return inv().getItem(slot);}
    private static void require(boolean value,String msg){if(!value)throw new IllegalStateException(msg);}
    private boolean plain(ItemStack s) {
        if(s.isEmpty() || s.isDamageableItem() || !s.getComponentsPatch().isEmpty()) return false;
        var id=BuiltInRegistries.ITEM.getKey(s.getItem());
        return id.getNamespace().equals("minecraft") && (anyDrop || drops.contains(id.getPath()));
    }
    boolean isDrop(ItemStack s){return plain(s);}
    private Map<Item,Integer> totals() {
        Map<Item,Integer> out=new HashMap<>();
        for(var s:inv().getNonEquipmentItems()) if(plain(s)) out.merge(s.getItem(),s.getCount(),Integer::sum);
        return out;
    }
    private int free(){
        return (int)inv().getNonEquipmentItems().stream().filter(ItemStack::isEmpty).count();
    }
    // The reserve is per material, even if a pickup merged with an existing stack.
    private String material(int i){return BuiltInRegistries.ITEM.getKey(item(i).getItem()).toString();}
    private int source(){return source("");}
    private int source(String kind) {
        var all=totals();
        int best=-1,n=0;
        for(int i=35;i>=0;i--) {
            var s=item(i);
            if(!plain(s) || !kind.isEmpty() && !material(i).equals(kind))continue;
            int extra=all.get(s.getItem())-reserve.getOrDefault(s.getItem(),0);
            if(extra>n || extra>0 && extra==n && s.getCount()<=extra){best=i;n=extra;}
        }
        return best;
    }
    boolean needStorage(boolean finish) {
        if(storageRetry>0) { storageRetry--;return false; }
        if(!finish && free()>2) return false;
        if(stations.chests.isEmpty() || source()<0) {

            return false;
        }
        order.clear();
        for(var b:stations.chests)if(!b.source())order.add(b);
        if(order.isEmpty())return false;
        // A known matching box is filled before opening a fresh one. Normal chests take overflow.
        order.sort(Comparator.comparingInt((Stations.Chest b)->{
            String tag=stations.labels.get(b);
            int kind=!b.shulker()?4:tag==null?1:tag.isEmpty()?2:source(tag)>=0?0:3;
            return (Stations.dim(mc).equals(b.dim())?0:100)+(b.shulker()?0:40)
                +(local.contains(b)?0:10)+kind;
        }));
        returnDim=Stations.dim(mc); box=0; transferred=0; back=Flight.feet(mc.player); phase=Phase.STORAGE;
        log.accept("Naar opslag • "+free()+" vrije plekken");
        return true;
    }
    boolean busy(){return phase!=Phase.WORK;}
    boolean ownsScreen(){
        return (phase==Phase.OPENING || phase==Phase.TRANSFER)
            && mc.player!=null && destination!=null && destination.matches(mc.player.containerMenu)
            && (opened==null || opened==mc.player.containerMenu);
    }
    private void closeBox(){
        if(ownsScreen()) mc.player.closeContainer();
        opened=null; ticks=0;
    }
    void disconnected(){
        // Re-open and re-read actual contents. The pre-task reserve survives.
        if(phase==Phase.OPENING || phase==Phase.TRANSFER)phase=Phase.STORAGE;
        opened=null;pendingCount=ticks=hitDelay=0;
    }
    void suspend() {
        if(phase==Phase.OPENING || phase==Phase.TRANSFER) { closeBox(); phase=Phase.STORAGE; }
        if(swapped && mc.player!=null && mc.player.containerMenu==mc.player.inventoryMenu
                && mc.player.getOffhandItem().getItem()==tool && mc.player.inventoryMenu.getCarried().isEmpty()) {
            swap(toolSlot,40); swapped=false;
        }
        ticks=hitDelay=0;
        if(phase==Phase.STORAGE) box=0;
    }
    private void swap(int from,int key){
        var menu=mc.player.inventoryMenu;
        require(mc.player.containerMenu==menu && menu.getCarried().isEmpty(),"Sluit eerst je inventory.");
        int slot=menu.findSlot(inv(),from).orElseThrow(()->new IllegalStateException("Inventoryslot ontbreekt."));
        mc.gameMode.handleContainerInput(menu.containerId,slot,key,ContainerInput.SWAP,mc.player);
    }
    int toHotbar(int slot){
        if(slot<9) return slot;
        int target=inv().getSelectedSlot();
        for(int i=0;i<9;i++) if(item(i).isEmpty()){target=i;break;}
        swap(slot,target);
        return target;
    }
    private boolean isTool(ItemStack s) {
        var holder=s.getItem().builtInRegistryHolder();
        return holder.is(ItemTags.PICKAXES)||holder.is(ItemTags.AXES)||holder.is(ItemTags.SHOVELS)||holder.is(ItemTags.HOES);
    }
    private boolean low(ItemStack s){return s.getMaxDamage()-s.getDamageValue()<=Math.max(4,s.getMaxDamage()*15/100);}
    private boolean mend(ItemStack s){return s.getEnchantments().keySet().stream().anyMatch(h->h.is(Enchantments.MENDING));}

    /** Prefer a healthy effective tool, even from the backpack. */
    boolean equip(BlockPos p){
        if(mc.player.getAbilities().instabuild) return true;
        var state=mc.level.getBlockState(p);
        int best=-1, repair=-1;
        float speed=0,repairSpeed=0;
        for(int i=0;i<36;i++) {
            var s=item(i);
            if(s.isEmpty() || !isTool(s) || state.requiresCorrectToolForDrops() && !s.isCorrectToolForDrops(state)) continue;
            float v=s.getDestroySpeed(state);
            if(v<=1 && !state.requiresCorrectToolForDrops()) continue;
            if(v>1)for(var enchantment:s.getEnchantments().keySet()){
                if(enchantment.is(Enchantments.EFFICIENCY)){
                    int level=s.getEnchantments().getLevel(enchantment);
                    v+=level*level+1;
                    break;
                }
            }
            if(low(s)) {
                if(mend(s) && v>repairSpeed) {repair=i;repairSpeed=v;}
            } else if(v>speed || v==speed && i==inv().getSelectedSlot()) {best=i;speed=v;}
        }
        if(best>=0) {
            inv().setSelectedSlot(toHotbar(best)); return true;
        }
        if(repair>=0 && phase!=Phase.WORK) {
            // Already on the way to storage or the XP farm: keep digging the route with it.
            inv().setSelectedSlot(toHotbar(repair)); return true;
        }
        if(repair>=0) {
            require(stations.farm!=null,"Gereedschap bijna stuk. Registreer een XP-plek of pak een reservetool.");
            toolSlot=toHotbar(repair); tool=item(toolSlot).getItem(); wear=item(toolSlot).getDamageValue();
            returnDim=Stations.dim(mc); back=Flight.feet(mc.player); phase=Phase.REPAIR; ticks=hitDelay=0; settle=0;
            log.accept("Naar XP-farm • "+item(toolSlot).getHoverName().getString());
            return false;
        }
        require(!state.requiresCorrectToolForDrops(),"Geen geschikte, veilige tool voor "+Work.id(state)+".");
        for(int i=0;i<9;i++) if(!item(i).isDamageableItem()) { inv().setSelectedSlot(i);return true; }
        throw new IllegalStateException("Maak één hotbarslot vrij of pak het juiste gereedschap.");
    }
    BlockPos destination() {
        return switch(phase) {
            case STORAGE -> {
                require(box<order.size(),"Opslag vol. Maak ruimte of registreer nog een kist.");
                destination=order.get(box);
                require(stations.chests.contains(destination) && !destination.source(),"Kist uitgeschakeld.");
                yield Work.pos(destination.stand());
            }
            case REPAIR -> {
                require(stations.farm!=null,"Stel je XP-plek opnieuw in.");
                yield Work.pos(stations.farm.stand());
            }
            case RETURN -> back;
            default -> null;
        };
    }
    private void deposit(){
        require(stations.valid(mc,destination) && !destination.source(),"Opslag gewijzigd of uitgeschakeld.");
        phase=Phase.OPENING;ticks=0;info="Opslag openen";
        Containers.open(mc,Work.pos(destination.box()));
    }
    private void transfer(){
        require(stations.valid(mc,destination) && !destination.source(),"Toegang ingetrokken.");
        require(opened==mc.player.containerMenu && opened.getCarried().isEmpty(),"Kist gesloten of item aan de muis.");
        if(++ticks<5) return;
        ticks=0;
        if(pendingCount>0){
            int now=item(moved).getCount();
            int diff=beforeMove-now;
            if(diff<=0) { nextBox();return; }
            transferred+=diff; pendingCount=0;
        }
        String label=Stations.label(opened);
        stations.labels.put(destination,label);
        int i=source(destination.shulker()?label:"");
        if(i<0 && source()>=0){nextBox();return;}
        if(i<0) {
            closeBox(); phase=Phase.RETURN; log.accept("Gelost • "+transferred+" items");
            return;
        }
        int menuSlot=opened.findSlot(inv(),i).orElseThrow(()->new IllegalStateException("Spelersslot ontbreekt."));
        require(opened.getSlot(menuSlot).container==inv(),"Ongeldige inventory.");
        beforeMove=item(i).getCount();moved=i;pendingCount=1;
        ItemStack stack=item(i);
        int extra=totals().get(stack.getItem())-reserve.getOrDefault(stack.getItem(),0);
        if(extra>=beforeMove){
            mc.gameMode.handleContainerInput(opened.containerId,menuSlot,0,ContainerInput.QUICK_MOVE,mc.player);
        }else{
            int target=-1;
            for(int j=0;j<opened.slots.size()-36;j++){
                var dst=opened.getSlot(j);
                if(!dst.mayPlace(stack))continue;
                if(dst.getItem().isEmpty()){if(target<0)target=j;}
                else if(ItemStack.isSameItemSameComponents(stack,dst.getItem()) && dst.getItem().getCount()<dst.getMaxStackSize(stack)){target=j;break;}
            }
            if(target<0){nextBox();return;}
            var to=opened.getSlot(target);
            Containers.split(mc,opened,menuSlot,target,Math.min(8,Math.min(extra,to.getMaxStackSize(stack)-to.getItem().getCount())));
        }
    }
    private void nextBox(){
        closeBox(); box++; phase=Phase.STORAGE;
        if(box>=order.size()) {storageRetry=600;phase=Phase.RETURN;log.accept("Geen passende ruimte meer. Gelost • "+transferred+" items. Rest blijft bij je.");}
    }
    private int settle;
    private void repair(){
        var player=mc.player;
        var f=stations.farm;
        player.setYRot(f.yaw());player.setXRot(f.pitch());
        if(f.exact() && settle<100){
            // Take the exact saved position, to the centimetre.
            var off=new Vec3(f.x(),f.y(),f.z()).subtract(player.position());
            if(off.lengthSqr()>.0016){
                settle++;
                if(off.y>.01 || !player.onGround())player.getAbilities().flying=true;
                var v=off.scale(.5);
                if(v.length()>.25)v=v.normalize().scale(.25);
                player.setDeltaMovement(v);
                info="Op de slagplek gaan staan";
                return;
            }
            settle=100;
        }
        if(f.exact())player.setDeltaMovement(Vec3.ZERO);
        if(ticks==0 && !swapped) {
            sword=-1;
            if(player.getOffhandItem().isEmpty()) for(int i=0;i<9;i++) {
                if(item(i).getItem().builtInRegistryHolder().is(ItemTags.SWORDS) && !low(item(i))) { sword=i;break; }
            }
            if(sword>=0) { swap(toolSlot,40); swapped=true; }
        }
        ItemStack fixing=swapped?player.getOffhandItem():item(toolSlot);
        require(fixing.getItem()==tool && mend(fixing),"Mending-tool verplaatst. Controleer je inventory.");
        inv().setSelectedSlot(swapped?sword:toolSlot);
        if(fixing.getDamageValue()<wear) { wear=fixing.getDamageValue();ticks=1; }
        int percent=100-(100*fixing.getDamageValue()/fixing.getMaxDamage());
        info="Repareren • "+percent+"%";
        if(percent>=95){
            if(swapped) {
                swap(toolSlot,40); swapped=false;
            }
            log.accept("Gerepareerd • "+item(toolSlot).getHoverName().getString());
            int next=-1;
            for(int i=0;i<36;i++){
                var s=item(i);
                if(i!=toolSlot && s.isDamageableItem() && mend(s) && s.getDamageValue()*100>=s.getMaxDamage()*20){next=i;break;}
            }
            if(next>=0){
                // Mend every worn Mending item while standing at the farm.
                toolSlot=toHotbar(next);tool=item(toolSlot).getItem();wear=item(toolSlot).getDamageValue();ticks=0;
                log.accept("Ook repareren • "+item(toolSlot).getHoverName().getString());return;
            }
            phase=Phase.RETURN;ticks=0;return;
        }
        require(++ticks<=20*120,"Twee minuten zonder reparatie. Controleer de XP-plek en Mending.");
        if(ticks<8 || --hitDelay>0 || player.getAttackStrengthScale(0)<.99f) return;
        var main=player.getMainHandItem();
        require(!swapped || (main.getItem().builtInRegistryHolder().is(ItemTags.SWORDS) && !low(main)),
            "Controleer je zwaard.");
        require(main.getMaxDamage()-main.getDamageValue()>5,"Te weinig duurzaamheid om veilig te slaan. Zet een zwaard in de hotbar en maak de tweede hand vrij.");
        Mob mob=null;
        if(mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Mob m && farmTarget(m,main))mob=m;
        if(mob==null){
            // A crowd in a guardian or mob farm: take the monster closest to
            // the saved view direction that is within reach.
            var eye=player.getEyePosition();var look=player.getViewVector(1);double best=.9;
            for(var e:mc.level.getEntitiesOfClass(Mob.class,player.getBoundingBox().inflate(4.5))){
                if(!farmTarget(e,main))continue;
                double dot=e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
                if(dot>best){best=dot;mob=e;}
            }
        }
        if(mob!=null){
            mc.gameMode.attack(player,mob);
            player.swing(InteractionHand.MAIN_HAND,main.getAttackAnimation(),false);
            hitDelay=10;
        }
    }
    private boolean farmTarget(Mob mob,ItemStack main){
        var player=mc.player;
        return mob.getType().getCategory()==MobCategory.MONSTER && mob.isAlive() && !mob.hasCustomName()
            && player.hasLineOfSight(mob) && player.isWithinAttackRange(main,mob.getBoundingBox(),0);
    }
    void atStation(){
        switch(phase) {
            case STORAGE -> deposit();
            case OPENING -> {
                if(++ticks>80){ nextBox();break; }
                if(destination!=null && destination.matches(mc.player.containerMenu) && AutoPilot.ready(mc.player.containerMenu)) {
                    opened=mc.player.containerMenu; phase=Phase.TRANSFER; ticks=0; pendingCount=0;
                    info="Sorteren • "+destination.box();
                }
            }
            case TRANSFER -> transfer();
            case REPAIR -> repair();
            case RETURN -> { phase=Phase.WORK; log.accept("Terug op de werkplek."); }
            default -> {}
        }
    }
}
