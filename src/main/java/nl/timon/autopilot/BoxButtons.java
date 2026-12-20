package nl.timon.autopilot;

import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.*;
import java.util.Objects;

/** Bind only a screen opened by a recent use of an actual storage block.
 * A menu title or whatever the player happens to look at later isn't proof of identity. */
final class BoxButtons {
    private final AutoPilot pilot;
    private Stations.Chest used;
    private long until;
    private AbstractContainerMenu bound;
    BoxButtons(AutoPilot pilot){this.pilot=pilot;ScreenEvents.AFTER_INIT.register(this::init);}
    void reset(){used=null;bound=null;}
    void used(Minecraft c,BlockPos pos,boolean success){
        reset();
        if(!success || c.level==null || c.player==null || pilot.running() || !Stations.supported(c.level.getBlockState(pos).getBlock()))return;
        used=new Stations.Chest(Stations.dim(c),Stations.point(c.player.blockPosition()),Stations.point(pos),
            Work.id(c.level.getBlockState(pos)),Stations.other(c,pos),false);
        until=System.nanoTime()+3_000_000_000L;
    }
    private void init(Minecraft c,Screen screen,int w,int h){
        if(used==null || c.player==null || c.level==null || pilot.running())return;
        if(!(screen instanceof ContainerScreen || screen instanceof ShulkerBoxScreen))return;
        var menu=((AbstractContainerScreen<?>)screen).getMenu();
        if((bound==null?System.nanoTime()>until:bound!=menu) || !used.matches(menu))return;
        bound=menu;
        var handle=used;
        var s=pilot.stations();
        var pos=Work.pos(handle.box());
        var old=s.find(handle.dim(),handle.box());
        if(old!=null && !s.valid(c,old)){
            s.remove(old);pilot.saveStations("Gewijzigde kist uitgezet • "+pos.toShortString());
        }
        var btn=new Button[2];
        Runnable refresh=()->{
            var b=s.find(handle.dim(),handle.box());
            btn[0].setMessage(Component.literal("Bot "+(b==null?"UIT":"AAN")).withColor(b==null?0xffffff:0xc2ff98));
            btn[1].setMessage(Component.literal("Bron "+(b!=null && b.source()?"AAN":"UIT")).withColor(b!=null && b.source()?0xffd18e:0xffffff));
            btn[1].active=b!=null;
        };
        int x=w/2+90,y=Math.max(2,h/2-22);
        for(int i=0;i<2;i++){
            boolean source=i==1;
            btn[i]=Button.builder(Component.empty(),pressed->{
                if(pilot.running() || c.player==null || c.level==null || c.player.containerMenu!=menu || used!=handle ||
                   pilot.stations()!=s || !Stations.dim(c).equals(handle.dim()) || !c.level.hasChunkAt(pos)
                   || !Work.id(c.level.getBlockState(pos)).equals(handle.type())
                   || !Objects.equals(Stations.other(c,pos),handle.other())) return;
                var b=s.find(handle.dim(),handle.box());
                try{
                    if(source) { if(b!=null)b=s.setSource(b,!b.source()); }
                    else if(b==null) b=s.register(c,pos,Work.pos(handle.stand()));
                    else { s.remove(b); b=null; }
                    if(b!=null)s.labels.put(b,Stations.label(menu));
                    pilot.saveStations("Bot "+(b==null?"uit":b.source()?"aan als materiaalbron":"aan voor opslag")+" • "+pos.toShortString());
                    refresh.run();
                }catch(IllegalArgumentException ex){c.player.sendSystemMessage(Component.literal(ex.getMessage()));}
            }).bounds(x,y+i*22,Math.max(56,Math.min(78,w-x-2)),20)
              .tooltip(Tooltip.create(Component.literal(source?
              "Alleen als materiaalbron gebruiken. De bot mag hout, kisten, werkbanken, lege shulkers en schelpen meenemen.":
              "Geef AutoPilot toegang tot deze opslag. UIT trekt alle toegang in."))).build();
            Screens.getWidgets(screen).add(btn[i]);
        }
        refresh.run();
    }
}
