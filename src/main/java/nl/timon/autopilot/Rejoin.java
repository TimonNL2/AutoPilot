package nl.timon.autopilot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.contents.TranslatableContents;
import nl.timon.autopilot.mixin.DisconnectInfo;
import java.util.*;

/** One short-lived recovery ticket for the running queue. Never saved to disk.
 * The endpoint and account are captured from the active game, never from HTTP. */
final class Rejoin {
    private static final int[] DELAYS={5,10,20,40,60};
    private ServerData server;
    private UUID account,player;
    private String dimension;
    private long due,expiry,grace,stable;
    private boolean dialing,manual,sawDisconnect;
    private int attempts;
    private DisconnectedScreen handled;
    private String message="";
    static int delay(int previous){
        return previous>=0 && previous<DELAYS.length?DELAYS[previous]:-1;
    }
    static boolean blocked(String key,String text) {
        String s=(" "+key+" "+text+" ").toLowerCase(Locale.ROOT);
        for(String word:List.of("banned","ban.ip","ban.reason"," ban ","verbannen","geblokkeerd","geband","whitelist",
            "white-list","not_whitelisted","invalid_session","invalid session","invalidsession","invalid public key",
            "duplicate_login","logged in from another","outdated","incompatible","incompatible_version",
            "access denied","no permission","not allowed to join","not permitted","unverified_username",
            "failed to verify username","invalid profile","authentication failed","kicked by an operator"))
            if(s.contains(word))return true;
        return false;
    }
    static boolean matching(String ip,UUID account,UUID player,String current,UUID user,UUID actual){
        return ip!=null && ip.equalsIgnoreCase(current) && account!=null && account.equals(user) && player!=null && player.equals(actual);
    }
    boolean pending(){return server!=null;}
    String message(){return message;}
    int attempts(){return attempts;}
    void clear(){
        server=null;handled=null;player=account=null;dimension=null;message="";
        manual=dialing=sawDisconnect=false;
    }
    void reset(){clear();attempts=0;stable=0;}
    void online(){
        if(stable!=0 && System.nanoTime()-stable>90_000_000_000L){attempts=0;stable=0;}
    }
    void capture(Minecraft c,ServerData previous,UUID id,String dim){
        clear();
        server=new ServerData(previous.name,previous.ip,previous.type());
        server.copyFrom(previous);
        account=c.getUser().getProfileId();player=id;dimension=dim;
        long now=System.nanoTime();
        grace=now+2_000_000_000L;expiry=now+600_000_000_000L;
        message="Verbinding verbroken. Taak bewaard.";
    }
    boolean matches(Minecraft c){
        var s=c.getCurrentServer();
        return pending() && s!=null && !s.isRealm() && System.nanoTime()<expiry
            && matching(server.ip,account,player,s.ip,c.getUser().getProfileId(),c.player.getUUID());
    }
    boolean sameWorld(String dim){return dim.equals(dimension);}
    void joined(){clear();stable=System.nanoTime();}
    /** False discards the queue. Leaving the disconnect screen stops retries. */
    boolean tick(Minecraft c) {
        long now=System.nanoTime();
        if(now>=expiry || !account.equals(c.getUser().getProfileId()))return false;
        if(manual)return true;
        var screen=c.gui.screen();
        if(screen instanceof DisconnectedScreen d){
            if(handled!=d){
                var reason=((DisconnectInfo)d).autopilot$details().reason();
                String key=reason.getContents() instanceof TranslatableContents t?t.getKey():"";
                if(blocked(key,reason.getString()))return false;
                sawDisconnect=true;dialing=false;handled=d;
                int seconds=delay(attempts);
                if(seconds<0){
                    manual=true;
                    message="Vijf pogingen gedaan. Verbind zelf met dezelfde server om te hervatten.";
                    return true;
                }
                due=now+seconds*1_000_000_000L;
            }
            if(dialing)return true;
            if(now<due){
                message="Taak bewaard. Opnieuw verbinden over "+((due-now+999_999_999L)/1_000_000_000L)
                    +" s (poging "+(attempts+1)+"/5).";
                return true;
            }
            dialing=true;attempts++;
            message="Opnieuw verbinden • "+attempts+"/5";
            try {
                ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()),c,
                    ServerAddress.parseString(server.ip),server,false,null);
            } catch(RuntimeException ex) {
                AutoPilot.LOG.warn("Verbinden mislukt",ex);
                dialing=false;handled=null;
            }
            return true;
        }
        if(!sawDisconnect && now>grace && !(screen instanceof ConnectScreen))return false;
        if(sawDisconnect && (screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen)){
            manual=true;message="Automatisch verbinden gestopt. Verbind zelf binnen tien minuten of kies Noodstop.";
        }
        return true;
    }
}
