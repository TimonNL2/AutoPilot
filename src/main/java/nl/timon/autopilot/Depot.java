package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import nl.timon.autopilot.mixin.PredictionMixin;
import java.util.*;
import java.util.function.Consumer;
import static nl.timon.autopilot.Containers.require;
import static nl.timon.autopilot.DepotPlan.*;

/** Interruptible storage preparation. Travel uses the same navigator as mining. */
final class Depot {
    private enum Stage { PLAN, SOURCE, READ, HOME, PREPARE, TABLE, CRAFT, BUILD, WAIT, DONE }
    private final Minecraft mc;
    private final Stations stations;
    private final Supplies supplies;
    private final Job job;
    private final String dim;
    private final Atlas atlas;
    private final Craft craft;
    private final Runnable save;
    private final Consumer<String> log;
    private final Set<Stations.Chest> attempted=new HashSet<>();
    private final Map<Stations.Chest,Integer> availableWood=new HashMap<>();
    private final Set<BlockPos> bad=new HashSet<>();
    private Stage stage=Stage.PLAN;
    private Site site;
    private Site.Bench table;
    private Stations.Chest source;
    private AbstractContainerMenu menu;
    private Choice plan;
    private int requested,wanted,slots,delay,timeout,pad,sequence=-1,made,chests,fetches;
    private BlockPos placing;
    private Block expected;
    private Part piece;
    private boolean acknowledged;
    private int recipeRetries;
    String info="Op zoek naar een bouwplek";
    Depot(Minecraft c,Stations st,Supplies supplies,Job j,String dim,Atlas atlas,Runnable save,Consumer<String> log){
        this.mc=c;this.stations=st;this.supplies=supplies;job=j;this.dim=dim;this.atlas=atlas;this.save=save;this.log=log;
        craft=new Craft(mc);requested=j.depot();
    }
    boolean done(){return stage==Stage.DONE;}
    boolean started(){return site!=null;}
    int placed(){return made+chests;}
    void ack(int seq){if(sequence>=0 && seq>=sequence)acknowledged=true;}
    private int steps(){return table==null?-1:table.steps();}
    String dimension(){return stage==Stage.SOURCE || stage==Stage.READ?source.dim():dim;}
    BlockPos target(){
        return switch(stage){
            case SOURCE -> {
                require(stations.chests.contains(source) && source.source(),"Bron uitgezet.");
                yield Work.pos(source.stand());
            }
            case HOME -> site.stand;
            case BUILD -> pad<site.pads.size() && (made<plan.boxes() || chests==0 && plan.overflow())?site.feet(pad):null;
            case PREPARE -> plan.localBench() && pad<site.pads.size()?site.feet(pad):null;
            case TABLE -> table.feet();
            case WAIT -> sequence<0 ? site.feet(pad-1):null;
            default -> null;
        };
    }
    boolean ownsScreen(){
        if(mc.player==null || menu!=null && mc.player.containerMenu!=menu)return false;
        return stage==Stage.READ && source.matches(mc.player.containerMenu)
            || stage==Stage.CRAFT && mc.player.containerMenu instanceof CraftingMenu;
    }
    private void close(){
        craft.cancel();
        if(ownsScreen())mc.player.closeContainer();
        menu=null;timeout=delay=0;
    }
    void disconnected(){
        craft.disconnected();menu=null;timeout=delay=0;
        if(stage==Stage.READ)stage=Stage.SOURCE;
        if(stage==Stage.CRAFT)stage=Stage.TABLE;
        if(stage==Stage.WAIT){sequence=-1;acknowledged=false;}
    }
    void suspend(){
        close();
        if(stage==Stage.READ)stage=Stage.SOURCE;
        if(stage==Stage.CRAFT)stage=Stage.TABLE;
    }
    boolean fail(String message){
        if(done() || site==null)return false;
        boolean menuAtBench=menu instanceof CraftingMenu;
        close();
        log.accept("Opslag • "+message);
        if(stage==Stage.SOURCE || stage==Stage.READ){stage=Stage.HOME;return true;}
        if(stage==Stage.CRAFT && menuAtBench && table!=null){
            if(recipeRetries++<2){
                stage=Stage.TABLE;delay=12;
                log.accept("Ik controleer de materialen opnieuw bij dezelfde werkbank.");
                return true;
            }
            finish();return true;
        }
        if((stage==Stage.TABLE || stage==Stage.CRAFT) && table!=null && bad.size()<2){
            bad.add(table.table());table=null;stage=Stage.HOME;return true;
        }
        finish();return true;
    }
    boolean partial(){return made<requested || chests<1;}
    String result(){return made+" van "+requested+" shulkerboxen en "+chests+" van 1 restkist geplaatst.";}
    private void finish(){
        stage=Stage.DONE;
        info=result();
        log.accept(info);
        if(partial())log.accept("Opslag onvolledig. Controleer ruimte, hout en shulkerschelpen.");
    }
    private void plan(){
        require(!mc.player.isSpectator() && mc.player.mayBuild(),"Je kunt hier niet bouwen.");
        if(job.autoSize()){
            Map<String,Integer> groups=new HashMap<>();
            for(var p:BlockPos.betweenClosed(Work.pos(job.a()),Work.pos(job.b()))){
                require(mc.level.hasChunkAt(p),"Laad het hele mijngebied.");
                String id=Work.id(mc.level.getBlockState(p)).replace("minecraft:","");
                if(job.block().equals("terrain")?!Job.TERRAIN.contains(id):!job.block().equals(id))continue;
                String key=switch(id){
                    case "stone"->"cobblestone";
                    case "deepslate"->"cobbled_deepslate";
                    case "grass_block","podzol"->"dirt";
                    default -> id.startsWith("deepslate_") && id.endsWith("_ore")?id.substring(10):id;
                };
                groups.merge(key,1,Integer::sum);
            }
            requested=DepotPlan.estimate(groups.values(),job.depot());
            log.accept("Laagscan • "+groups.size()+" verwachte materiaalsoorten. Ik plan "+requested+" shulkerbox(en).");
        }
        site=Site.choose(mc,stations,job,requested+2);
        if(site==null){log.accept("Geen vrije, vaste vloer naast de selectie. Bestaande opslag blijft beschikbaar.");finish();return;}
        wanted=Math.min(requested,Math.min(site.pads.size(),Stations.MAX-stations.chests.size()));
        if(wanted<1){log.accept("Geen vrije opslagregistraties.");finish();return;}
        log.accept("Bouwplek naast de mijn • "+site.stand.toShortString());
        stage=Stage.HOME;
    }
    private void choose(){
        table=site.nearest(atlas,job,bad);
        var stock=craft.stock();
        boolean needBench=table==null && stock.benches()==0 && (stock.boxes()<wanted || stock.chests()<1);
        slots=Math.min(site.pads.size()-pad,Stations.MAX-stations.chests.size());
        var decision=DepotPlan.plan(stock,wanted,slots,steps());
        if(decision.boxes()<wanted || !decision.overflow()){
            source=stations.chests.stream().filter(b->b.source() && !attempted.contains(b)
                && (dim.equals(b.dim()) || stations.fly && stations.portals.containsKey(b.dim()) && stations.portals.containsKey(dim)))
                .min(Comparator.comparingDouble(b->b.dim().equals(dim)?site.stand.distSqr(Work.pos(b.stand())):1e15)).orElse(null);
            if(source==null){
                // If shells were found in a second chest, go back for only the
                // extra wood that can now actually be used.
                int canFill=Math.min(wanted,stock.boxes()+stock.shells()/2);
                for(var it=availableWood.entrySet().iterator();it.hasNext();){
                    var entry=it.next();
                    if(entry.getValue()>=canFill || !stations.chests.contains(entry.getKey()))continue;
                    if(DepotPlan.need(Part.PLANK,stock,canFill,steps())>0 || DepotPlan.need(Part.CHEST,stock,canFill,steps())>0){
                        source=entry.getKey();it.remove();break;
                    }
                }
            }
            if(source!=null){
                attempted.add(source);stage=Stage.SOURCE;fetches=0;
                log.accept("Bouwmateriaal zoeken in bron • "+source.box());return;
            }
        }
        if(decision.localBench() && site.pads.size()-pad<=decision.size()){
            if(table!=null)decision=DepotPlan.plan(stock,wanted,slots,0);
            else decision=DepotPlan.plan(stock,wanted,Math.max(0,slots-1),steps());
        }
        plan=decision;
        if(stock.boxes()+stock.shells()/2<wanted)
            log.accept("Voor het volledige plan ontbreken "+(2*(wanted-stock.boxes())-stock.shells())+" shulkerschelpen.");
        if(plan.size()==0){log.accept("Geen bruikbaar materiaal. Neem hout of kisten mee of zet Bron aan.");finish();return;}
        log.accept("Plan • "+plan.boxes()+" shulkerboxen"+(plan.overflow()?" en één restkist":"")+
            " • "+plan.planksNeeded()+" planken en "+(plan.makeBoxes()*2)+" schelpen nodig");
        if(plan.crafting()){
            log.accept(plan.localBench()?(needBench?"Ik maak een eigen werkbank.":"Ik plaats de meegebrachte werkbank."):
                    "Ik gebruik de werkbank op "+table.table().toShortString()+" • "+table.steps()+(table.steps()==1?" blok":" blokken")+" enkele reis");
            if(plan.localBench())table=null;
        }
        stage=Stage.PREPARE;
    }
    private void openSource(){
        require(source.source() && stations.valid(mc,source),"Bron gewijzigd of uitgezet.");
        info="Bron openen";timeout=0;stage=Stage.READ;
        Containers.open(mc,Work.pos(source.box()));
    }
    private void readSource(){
        require(source.source() && stations.valid(mc,source),"Geen toegang meer tot deze bron.");
        if(!ready()){return;}
        info="Bouwmaterialen ophalen";
        require(fetches<100,"Te veel overdrachten bij deze bron.");
        var have=craft.stock();
        var decision=DepotPlan.plan(have,wanted,slots,steps());
        if(decision.boxes()<wanted || !decision.overflow()){
            for(var k:List.of(Part.BOX,Part.SHELL,Part.CHEST,Part.BENCH,Part.PLANK,Part.LOG)){
                int usable=Math.min(wanted,have.boxes()+have.shells()/2);
                int need=DepotPlan.need(k,have,(k==Part.SHELL || k==Part.BOX)?wanted:usable,steps());
                if(need<=0)continue;
                for(int i=0;i<menu.slots.size()-36;i++){
                    var stk=menu.getSlot(i).getItem();
                    if(Craft.part(stk)!=k || !menu.getSlot(i).mayPickup(mc.player))continue;
                    int to=-1;
                    for(int j=menu.slots.size()-36;j<menu.slots.size();j++){
                        var out=menu.getSlot(j);
                        if(out.container!=mc.player.getInventory() || !out.mayPlace(stk))continue;
                        var s=out.getItem();
                        if(s.isEmpty()){if(to<0)to=j;}
                        else if(ItemStack.isSameItemSameComponents(s,stk) && s.getCount()<s.getMaxStackSize()){to=j;break;}
                    }
                    if(to<0)continue;
                    int count=Math.min(Math.min(need,stk.getCount()),menu.getSlot(to).getMaxStackSize(stk)-menu.getSlot(to).getItem().getCount());
                    if(count<=0)continue;
                    if(count!=stk.getCount())count=Math.min(count,8);
                    String name=stk.getHoverName().getString();
                    Containers.split(mc,menu,i,to,count);
                    fetches++;delay=5;log.accept("Uit bron • "+count+" × "+name);return;
                }
            }
        }
        int usable=Math.min(wanted,have.boxes()+have.shells()/2);
        if(usable<wanted)for(int j=0;j<menu.slots.size()-36;j++){
            Part kind=Craft.part(menu.getSlot(j).getItem());
            if(kind==Part.CHEST || kind==Part.LOG || kind==Part.PLANK){availableWood.put(source,usable);break;}
        }
        close();stage=Stage.HOME;
    }
    private boolean ready(){
        require(++timeout<120,"Menu niet bevestigd.");
        if(!ownsScreen() || !AutoPilot.ready(mc.player.containerMenu))return false;
        if(menu==null){menu=mc.player.containerMenu;delay=3;return false;}
        require(menu.getCarried().isEmpty(),"Item aan de muis.");
        timeout=0;return true;
    }
    private void prepare(){
        var s=craft.stock();
        if(!plan.crafting()){stage=Stage.BUILD;return;}
        if(s.planks()<plan.planksNeeded()){
            require(s.logs()>0,"Te weinig hout.");
            info="Stammen omzetten in planken";craft.start(Part.PLANK);return;
        }
        if(plan.localBench()){
            if(s.benches()==0){
                info="Werkbank maken";craft.start(Part.BENCH);
                plan=new Choice(plan.boxes(),plan.overflow(),true,plan.makeBoxes(),plan.makeChests(),plan.planksNeeded()-4);
                return;
            }
            place(Part.BENCH);return;
        }
        stage=Stage.TABLE;
    }
    private void openTable(){
        require(mc.level.hasChunkAt(table.table()) && mc.level.getBlockState(table.table()).getBlock()==Blocks.CRAFTING_TABLE,
           "Werkbank verdwenen.");
        info="Werkbank openen";stage=Stage.CRAFT;timeout=0;
        Containers.open(mc,table.table());
    }
    private void craftAtTable(){
        if(!ready())return;
        var stock=craft.stock();
        int remaining=Math.max(0,plan.boxes()-stock.boxes());
        if(stock.chests()<remaining+(plan.overflow()?1:0)){
            info="Kist craften";craft.start(Part.CHEST);return;
        }
        if(remaining>0){
            info="Shulkerbox craften";craft.start(Part.BOX);return;
        }
        close();stage=Stage.BUILD;
    }
    private int counter(){return ((PredictionMixin)mc.level).autopilot$predictions().currentSequence();}
    private void place(Part part){
        if(part!=Part.BENCH)require(stations.chests.size()<Stations.MAX,"Geen ruimte in de lijst met kisten.");
        var a=mc.player;
        require(a.containerMenu==a.inventoryMenu && a.inventoryMenu.getCarried().isEmpty() && !a.isShiftKeyDown(),"Sluit het menu en laat Shift los.");
        require(pad<site.pads.size(),"Geen vrije bouwplekken meer.");
        BlockPos p=site.pads.get(pad++);
        if(!Site.pad(mc,p) || a.getBoundingBox().intersects(new AABB(p)) || !mc.level.getEntities(a,new AABB(p),e->e.blocksBuilding).isEmpty())return;
        var hit=Containers.line(mc,a.getEyePosition(),Vec3.atBottomCenterOf(p).add(0,-.01,0),p.below());
        if(hit==null || hit.getDirection()!=Direction.UP || !a.isWithinBlockInteractionRange(p.below(),0))return;
        craft.select(part);
        var stack=a.getMainHandItem();
        require(Craft.part(stack)==part && stack.getItem() instanceof BlockItem,"Bouwmateriaal veranderd.");
        expected=((BlockItem)stack.getItem()).getBlock();
        var ctx=new BlockPlaceContext(a,InteractionHand.MAIN_HAND,stack,hit);
        require(ctx.canPlace() && p.equals(ctx.getClickedPos()),"Geen vrij steunvlak.");
        Containers.face(mc,hit.getLocation());
        int before=counter();
        var res=mc.gameMode.useItemOn(a,InteractionHand.MAIN_HAND,hit);
        require(res.consumesAction() && before!=counter(),"Plaatsing geweigerd.");
        placing=p;piece=part;sequence=counter();acknowledged=false;timeout=0;stage=Stage.WAIT;
        info="Plaatsing controleren • "+p.toShortString();
    }
    private void check(){
        require(++timeout<120,"Plaatsing niet bevestigd.");
        if(sequence<0){
            if(!mc.level.hasChunkAt(placing))return;
            var state=mc.level.getBlockState(placing);
            if(state.isAir()){
                pad--;stage=piece==Part.BENCH?Stage.PREPARE:Stage.BUILD;
                return;
            }
            require(state.getBlock()==expected,"Bouwplek is veranderd tijdens het verbinden.");
            acknowledged=true;
        }
        if(!acknowledged)return;
        sequence=-1;
        require(mc.level.hasChunkAt(placing) && mc.level.getBlockState(placing).getBlock()==expected,"Server heeft de plaatsing niet bevestigd.");
        if(piece==Part.BENCH){
            table=new Site.Bench(placing,site.feet(pad-1),0);stage=Stage.TABLE;
            atlas.refreshTables(mc.level,placing);
            log.accept("Werkbank geplaatst • "+placing.toShortString());
        }else{
            require(Stations.other(mc,placing)==null,"Onverwacht verbonden kist. Geen toegang verleend.");
            var b=stations.register(mc,placing,site.feet(pad-1));
            supplies.local(b);stations.labels.put(b,"");save.run();
            if(piece==Part.BOX)made++;else chests++;
            log.accept((piece==Part.BOX?"Shulkerbox":"Restkist")+" geplaatst • "+placing.toShortString());
            stage=Stage.BUILD;
        }
        delay=3;
    }
    void tick(){
        if(delay>0){delay--;return;}
        if(craft.busy()){craft.tick();return;}
        switch(stage){
            case PLAN -> plan();
            case HOME -> choose();
            case SOURCE -> openSource();
            case READ -> readSource();
            case PREPARE -> prepare();
            case TABLE -> openTable();
            case CRAFT -> craftAtTable();
            case WAIT -> check();
            case BUILD -> {
                if(made<plan.boxes())place(Part.BOX);
                else if(chests==0 && plan.overflow())place(Part.CHEST);
                else finish();
            }
            default -> {}
        }
    }
}
