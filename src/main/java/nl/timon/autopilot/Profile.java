package nl.timon.autopilot;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Stores marked infrastructure and movement preferences per player and server.
 * Never persist flight permission, pending jobs, terrain or the browser token. */
final class Profile {
    private static final Gson JSON=new Gson();
    private Profile(){}
    private record Data(List<Stations.Chest> chests,Stations.Farm farm,Map<String,Stations.Portal> portals, int cruise, Boolean reconnect, List<String> blacklist, List<Proof.Zone> zones, Boolean learn) {}
    static Path file(Minecraft c) {
        if(c.player==null || c.getCurrentServer()==null)return null;
        var id=UUID.nameUUIDFromBytes((c.player.getUUID()+"|"+c.getCurrentServer().ip).getBytes(StandardCharsets.UTF_8));
        return FabricLoader.getInstance().getConfigDir().resolve("timon-autopilot").resolve(id+".json");
    }
    static Stations read(Path file) {
        var s=new Stations();
        if(file==null || !Files.isRegularFile(file))return s;
        try {
            var data=JSON.fromJson(Files.readString(file),Data.class);
            if(data.chests.size()>Stations.MAX || data.portals.size()>2) return s;
            if(data.cruise>=1 && data.cruise<=3)s.cruise=data.cruise;
            if(data.reconnect!=null)s.reconnect=data.reconnect;
            if(data.learn!=null)s.learn=data.learn;
            if(data.zones!=null)for(var z:data.zones)if(z!=null && z.dim()!=null && z.a()!=null && z.b()!=null && s.zones.size()<64)
                s.zones.add(new Proof.Zone(z.dim(),z.a(),z.b(),z.name()==null?"Zone":z.name()));
            if(data.blacklist!=null)for(var b:data.blacklist)if(b!=null && b.matches("[a-z0-9_]{1,64}") && s.blacklist.size()<2048)s.blacklist.add(b);
            for(var chest:data.chests) {
                if(chest.box()==null || chest.stand()==null || chest.dim()==null ||
                   chest.type()==null || !chest.type().matches("minecraft:(chest|barrel|([a-z]+_)*shulker_box)"))return new Stations();
                s.chests.add(chest);
            }
            if(data.farm!=null && data.farm.dim()!=null && data.farm.stand()!=null)s.farm=data.farm;
            for(var e:data.portals.entrySet())if(e.getValue().gate()!=null && e.getValue().exit()!=null &&
                    Set.of("minecraft:overworld","minecraft:the_nether").contains(e.getKey()))s.portals.put(e.getKey(),e.getValue());
            return s;
        }catch(Exception e){AutoPilot.LOG.warn("Locaties niet ingelezen",e);return new Stations();}
    }
    static void save(Path file,Stations s) {
        if(file==null)return;
        try{
            Files.createDirectories(file.getParent());
            Path tmp=file.resolveSibling(file.getFileName()+".tmp");
            Files.writeString(tmp,JSON.toJson(new Data(s.chests,s.farm,s.portals,s.cruise,s.reconnect,s.blacklist,s.zones,s.learn)));
            Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
        }catch(Exception ex){AutoPilot.LOG.warn("Locaties alleen in geheugen bewaard",ex);}
    }
}
