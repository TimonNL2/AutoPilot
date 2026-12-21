package nl.timon.autopilot;

import com.google.gson.JsonObject;
import static nl.timon.autopilot.DepotPlan.*;
import java.net.*;
import java.net.http.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CompletableFuture;

public class Tests {
    static int checks;
    static void ok(boolean b) {
        checks++;
        if(!b)throw new AssertionError("Controle "+checks);
    }
    static void reject(JsonObject o) {
        try {Job.parse(o,-64,319);throw new AssertionError("Onverwacht geaccepteerd: "+o);}
        catch(IllegalArgumentException expected){checks++;}
    }
    static void pace(){
        var p=new Pace();
        ok(p.gap()==Pace.FAST && p.refused() && p.gap()==4 && !p.refused());
        // Slower after each new refusal up to a limit, faster when it goes well.
        for(int k=0;k<9;k++){p.confirmed();p.refused();}
        ok(p.gap()==Pace.SLOW);
        for(int k=0;k<Pace.GOOD*(Pace.SLOW-Pace.FAST);k++)p.confirmed();
        ok(p.gap()==Pace.FAST);
        ok(Pace.next(0,0) && Pace.next(2.2,2) && !Pace.next(2.3,0) && !Pace.next(1,3));
        ok(Pace.verdict(3,true,false)==1 && Pace.verdict(19,false,true)==0 && Pace.verdict(20,false,true)==-1
            && Pace.verdict(39,false,false)==0 && Pace.verdict(40,false,false)==-1);
        // On foot: 40 blocks with the keys held. The crosshair breaks a block
        // about 1.9 ahead at most, so a sprinting player never has to stop.
        double at=0,speed=0;int ticks=0,face=1;
        double low=1.62/Math.tan(Math.toRadians(Row.PITCH)),high=.62/Math.tan(Math.toRadians(Row.PITCH));
        ok(high<.3+1 && low>1.3 && low<4.5);
        while(at<40){
            if(face-.5-at<=low)face++;
            speed+=Row.PUSH;
            double free=face-.5-at-.3;
            if(speed>free)speed=Math.max(0,free);
            at+=speed;speed*=Row.SLIP;ticks++;
        }
        ok(40*20d/ticks>5.4 && 40*20d/ticks<5.7);
        // Letting go of the keys in time ends in the middle of the last cell.
        for(double way=1;way<6;way+=.07){
            at=speed=0;
            for(int i=0;i<80;i++){if(Row.push(way-at,speed))speed+=Row.PUSH;at+=speed;speed*=Row.SLIP;}
            ok(Math.abs(at-way)<.2);
        }
        ok(Row.back(0)==0 && Row.back(.2)>5 && Row.back(-.2)<-5);
    }
    static void routes(){
        var r=new Routes();
        // An L-shaped trip flown by hand, then a second trip 2 blocks beside it.
        for(int x=0;x<=200;x++)r.record("n",x,70,0);
        for(int z=0;z<=200;z++)r.record("n",200,70,z);
        int first=r.points();
        r.pause();
        for(int x=0;x<=200;x++)r.record("n",x,70,2);
        ok(first>90 && r.points()<first+10);
        var path=r.find("n",new int[]{0,70,0},new int[]{200,70,200});
        ok(path!=null && path.size()>80 && Routes.d2(path.getLast(),200,70,200)<=64*64 && Routes.d2(path.getFirst(),0,70,0)<=24*24);
        ok(r.find("n",new int[]{0,70,0},new int[]{-300,70,-300})==null && r.find("o",new int[]{0,70,0},new int[]{200,70,200})==null);
        int before=r.points();
        ok(r.erase("n",-5,-5,50,5)>5 && r.points()<before && r.export().get("n").get("e").length%2==0);
        ok(r.eraseRoute("n",200,100)>0 && r.points()==0 && r.eraseRoute("n",0,0)==0);
        // Two separate routes: the one that leads to the goal wins, also when
        // the other one passes closer to the start. The exit is the point
        // nearest to the goal, and the route is followed in full.
        var two=new Routes();
        for(int z=0;z<=60;z++)two.record("n",2,70,-z);
        two.pause();
        for(int x=0;x<=300;x++)two.record("n",x,70,x<150?40+x/3:90);
        var way=two.find("n",new int[]{0,70,0},new int[]{300,70,130});
        ok(way!=null && way.getFirst()[2]>=40 && Routes.d2(way.getLast(),300,70,90)<=9 && way.size()>90);
        for(int i=1;i<way.size();i++)ok(Routes.d2(way.get(i),way.get(i-1)[0],way.get(i-1)[1],way.get(i-1)[2])<=36);
        ok(two.find("n",new int[]{300,70,92},new int[]{300,70,150})==null);
        // Straight pieces go in one line, corners are not cut off.
        var bend=java.util.List.of(new int[]{4,0,0},new int[]{8,0,0},new int[]{12,0,0},new int[]{12,0,4},new int[]{12,0,8});
        ok(Routes.reach(0,0,0,bend,.75)==2 && Routes.reach(0,0,0,bend.subList(0,1),.75)==0);
        r.pause();r.record("n",500,70,500);r.record("n",900,70,900);
        ok(r.find("n",new int[]{500,70,500},new int[]{900,70,900})==null);
    }
    static void meals(){
        ok(Flight.band(70)==0 && Flight.band(65)==0 && Flight.band(90)==0 && Flight.band(40)>Flight.band(60) && Flight.band(110)>0);
        ok(Meal.hungry(14,20f) && !Meal.hungry(15,20f) && Meal.hungry(19,10f) && !Meal.hungry(20,5f));
        ok(Meal.safe("cooked_beef") && Meal.safe("bread") && !Meal.safe("rotten_flesh") && !Meal.safe("chorus_fruit")
            && !Meal.safe("enchanted_golden_apple") && !Meal.safe("chicken"));
    }
    static void flight(){
        var m=new FlightMotion();
        double y=81.25, excursion=0;
        boolean alwaysReturned=true;
        for(int i=0;i<12000;i++){
            double before=y;
            y+=m.next(y,0,false,true,true);
            excursion=Math.max(excursion,Math.abs(y-81.25));
            if(Math.abs(before-81.25)>1e-6 && Math.abs(y-81.25)>1e-6)alwaysReturned=false;
        }
        ok(excursion>0 && excursion<=.051);
        ok(alwaysReturned && Math.abs(y-81.25)<1e-6);
        m.reset();
        double dy=0;
        for(int i=0;i<18;i++)dy=m.next(85,0,false,false,true);
        ok(dy<0);
        ok(Math.abs(m.next(85+dy,0,false,true,true)+dy)<1e-6);
        m.reset();
        for(int i=0;i<50;i++)dy=m.next(85,0,false,true,false);
        ok(dy==0);
        ok(m.next(85,0,true,true,true)==0);
        m.reset();
        for(int i=0;i<18;i++)dy=m.next(85+i*.2,.2,false,true,true);
        ok(dy<0);
        ok(m.next(91,.2,false,true,true)==.2);
        m.reset();
        for(int i=0;i<11;i++)dy=m.next(85-i*.2,-.2,false,true,true);
        ok(dy>0);
        ok(m.next(83.05,-.2,false,true,true)==-.2);
        m.reset();
        for(int i=0;i<18;i++)dy=m.next(85,0,false,true,true);
        ok(dy>0);
        ok(m.next(115,0,false,true,true)==0);
    }
    static void cruiseAndRejoin(){
        ok(Steering.limit(1)<Steering.limit(2) && Steering.limit(2)<Steering.limit(3));
        ok(Steering.turn(178,-175,8)==185 && Steering.turn(-178,175,8)==-185);
        ok(Steering.turn(0,178,60)==60 && Steering.turn(0,-178,60)==-60);
        ok(Steering.step(.03,.54,.54)==.03);
        for(int mode=1;mode<=3;mode++){
            double x=0,last=0;
            int ticks=0;
            boolean smooth=true;
            while(x<36-.00001 && ++ticks<200){
                double v=Steering.step(36-x,last,Steering.limit(mode));
                if(v<=0 || v>Steering.limit(mode) || v>last+.12001 || x+v>36.00001)smooth=false;
                x+=v;last=v;
            }
            ok(smooth && Math.abs(36-x)<.00001);
            ok(ticks<=(mode==1?130:mode==2?90:72));
        }
        ok(Rejoin.delay(0)==5 && Rejoin.delay(1)==10 && Rejoin.delay(2)==20);
        ok(Rejoin.delay(3)==40 && Rejoin.delay(4)==60 && Rejoin.delay(5)<0);
        ok(Rejoin.blocked("multiplayer.disconnect.banned.reason",""));
        ok(Rejoin.blocked("multiplayer.disconnect.not_whitelisted",""));
        ok(Rejoin.blocked("","Invalid session"));
        ok(!Rejoin.blocked("disconnect.timeout","Connection lost"));
        ok(!Rejoin.blocked("multiplayer.disconnect.flying","Flying is not enabled on this server"));
        var a=java.util.UUID.randomUUID();var b=java.util.UUID.randomUUID();
        ok(Rejoin.matching("A:1234",a,b,"a:1234",a,b));
        ok(!Rejoin.matching("a:1234",a,b,"a:2345",a,b));
        ok(!Rejoin.matching("a",a,b,"a",b,b));
        ok(!Rejoin.matching("a",a,b,"a",a,a));
        ok(!Rejoin.matching("a",a,b,null,a,b));
    }
    static void miningRoute(){
        for(int w:new int[]{1,5,6,64})for(int d:new int[]{1,4,8,64})
            for(boolean east:new boolean[]{false,true})for(boolean south:new boolean[]{false,true}){
                int x=-997,z=-1603;
                int ox=x+(east?w-1:0),oz=z+(south?d-1:0);
                var strip=Strip.near(x,z,w,d,ox,oz);
                int[] ordered=new int[w*d];
                for(int dx=0;dx<w;dx++)for(int dz=0;dz<d;dz++)
                    ordered[strip.index(x+dx,z+dz)]=dx+dz*w;
                boolean adjacent=strip.index(ox,oz)==0;
                for(int i=1;i<ordered.length;i++){
                    int a=ordered[i],b=ordered[i-1];
                    adjacent&=Math.abs(a%w-b%w)+Math.abs(a/w-b/w)==1;
                }
                ok(adjacent);
            }
        // Mining follows the strip: the front is the next open cells in
        // serpentine order, whatever order the targets were found in.
        var strip=Strip.near(0,0,5,3,0,0);
        var cells=new java.util.ArrayList<int[]>();
        for(int z=2;z>=0;z--)for(int x=4;x>=0;x--)if(!(z==0 && x<2))cells.add(new int[]{x,z});
        var front=strip.front(cells,c->c[0],c->c[1],3);
        ok(front.size()==3 && front.get(0)[0]==2 && front.get(0)[1]==0 && front.get(2)[0]==4 && front.get(2)[1]==0);
        cells.removeIf(c->c[1]==0);
        front=strip.front(cells,c->c[0],c->c[1],2);
        ok(front.get(0)[0]==4 && front.get(0)[1]==1 && front.get(1)[0]==3 && front.get(1)[1]==1);
        ok(strip.front(java.util.List.<int[]>of(),c->c[0],c->c[1],3).isEmpty());
        for(int i=1;i<=3;i++){
            boolean safe=Steering.pace(0,i)==0;
            for(double d=.01;d<5;d+=.01){
                double speed=Steering.pace(d,i);
                safe&=speed>0 && speed<=Math.min(d,.285);
            }
            ok(safe);
        }
    }
    static void jobs(){
        var o=new JsonObject();reject(o);
        o.addProperty("type","WAIT");o.addProperty("seconds",0);reject(o);
        o.addProperty("seconds",86400);ok(Job.parse(o,-64,319).seconds()==86400);
        o.addProperty("seconds",86401);reject(o);
        o.addProperty("type","MINE");o.addProperty("block","terrain");
        o.addProperty("x",12);o.addProperty("z",-45);o.addProperty("y",23);
        o.addProperty("x2",-19);o.addProperty("y2",-8);o.addProperty("z2",-76);
        reject(o);o.addProperty("confirm","true");reject(o);
        o.addProperty("confirm",true);ok(Job.parse(o,-64,319).a().x()==12);
        o.addProperty("block","chest");reject(o);o.addProperty("block","minecraft:air");reject(o);
        // Large areas are split into pieces instead of refused.
        o.addProperty("block","gravel");o.addProperty("y2",-9);
        var big=Job.parse(o,-64,319);
        ok(big.pieces().size()==2 && big.pieces().get(0).a().y()==23 && big.pieces().get(1).b().y()==-9);
        o.addProperty("x2",12+299);o.addProperty("z2",-45-199);o.addProperty("y2",-40);
        var huge=Job.parse(o,-64,319).pieces();
        long cells=0;boolean fits=true;int lastTop=Integer.MAX_VALUE;boolean down=true;
        for(var p:huge){
            int w=1+Math.abs(p.a().x()-p.b().x()),h=1+Math.abs(p.a().y()-p.b().y()),d=1+Math.abs(p.a().z()-p.b().z());
            cells+=(long)w*h*d;fits&=w<=64 && d<=64 && h<=64 && w*h*d<=32768;
            down&=p.a().y()<=lastTop;lastTop=p.a().y();
        }
        ok(fits && down && cells==300L*200*64 && huge.size()<=Job.MAX_PIECES);
        ok(huge.stream().filter(p->p.depot()>0).count()==0);
        o.addProperty("x2",12+5000);reject(o);
        o.addProperty("x2",-19);o.addProperty("z2",-76);o.addProperty("y2",-8);o.addProperty("type","BUILD");reject(o);
        o.addProperty("type","WALK");o.addProperty("x","");reject(o);
        o.addProperty("x",25);o.addProperty("y",320);reject(o);
        o.addProperty("y",319);ok(Job.parse(o,-64,319).type()==Job.Kind.WALK);
        o.addProperty("x",29999985);reject(o);
        o.addProperty("type","EXEC");reject(o);
        // Every block can be mined with "all"; building with it is refused.
        o.addProperty("type","MINE");o.addProperty("block","all");o.addProperty("x",0);o.addProperty("y",0);o.addProperty("z",0);
        o.addProperty("x2",3);o.addProperty("y2",3);o.addProperty("z2",3);
        ok(Job.parse(o,-64,319).block().equals("all") && Job.parse(o,-64,319).title().contains("alle blokken"));
        o.addProperty("type","BUILD");reject(o);
        // Spawnproofing: a centre, a radius from 24 to 128 and a cover block.
        o.addProperty("type","PROOF");o.addProperty("radius",128);o.addProperty("block","stone");reject(o);
        o.addProperty("radius",129);o.addProperty("block","stone_slab");reject(o);
        o.addProperty("radius",23);reject(o);
        o.addProperty("radius",128);
        ok(Job.parse(o,-64,319).seconds()==128 && Job.parse(o,-64,319).block().equals("stone_slab"));
        var zone=new Proof.Zone("minecraft:overworld",new Job.Pos(10,60,10),new Job.Pos(0,70,0),"farm");
        ok(zone.contains("minecraft:overworld",5,65,5) && !zone.contains("minecraft:the_nether",5,65,5)
            && !zone.contains("minecraft:overworld",11,65,5));
    }
    static void plans(){
        var logs=new Stock(0,0,0,4,0,7);
        var far=plan(logs,2,3,33);
        ok(far.size()==3 && far.localBench() && far.planksNeeded()==28 && far.makeChests()==3);
        ok(plan(logs,2,3,3).planksNeeded()==24);
        ok(!plan(logs,2,3,12).localBench());
        ok(plan(logs,2,3,13).localBench());
        var tight=plan(new Stock(0,0,0,4,0,6),2,3,50);
        ok(!tight.localBench() && tight.boxes()==2 && tight.overflow());
        ok(plan(new Stock(0,0,0,0,0,3),4,5,-1).overflow());
        ok(plan(new Stock(0,0,0,0,0,2),4,5,-1).size()==0);
        ok(plan(new Stock(1,0,0,0,0,0),2,2,-1).size()==1);
        ok(plan(new Stock(0,0,1,2,4,0),2,2,-1).boxes()==1);
        ok(plan(new Stock(3,0,1,0,0,0),3,4,-1).planksNeeded()==0);
        ok(need(Part.SHELL,logs,2,-1)==0);
        ok(need(Part.SHELL,logs,4,-1)==4);
        ok(need(Part.LOG,new Stock(0,0,0,0,0,0),2,-1)==7);
        ok(need(Part.LOG,new Stock(0,0,0,0,0,0),2,3)==6);
        ok(need(Part.CHEST,new Stock(1,0,1,2,0,0),2,3)==1);
        ok(estimate(java.util.List.of(1728,1,1729),8)==4);
        ok(estimate(java.util.List.of(32768),8)==8);
        var o=new JsonObject();o.addProperty("type","DEPOT");o.addProperty("confirm",true);
        for(String key:java.util.List.of("x","y","z","x2","y2","z2"))o.addProperty(key,42);
        reject(o);o.addProperty("depot",9);reject(o);
        o.addProperty("depot",1);ok(!Job.parse(o,-64,319).unload());
        o.addProperty("unload","true");ok(!Job.parse(o,-64,319).unload());
        o.addProperty("unload",true);ok(Job.parse(o,-64,319).unload());
        o.addProperty("type","MINE");o.addProperty("block","terrain");o.addProperty("autoSize",true);
        var j=Job.parse(o,-64,319);ok(j.autoSize() && !j.unload());
        o.addProperty("depot",-1);reject(o);
        o.addProperty("depot",0);ok(!Job.parse(o,-64,319).autoSize());
    }
    static void access() throws Exception {
        var st=new Stations();
        var a=new Job.Pos(1,2,3);var b=new Job.Pos(2,2,3);
        var chest=new Stations.Chest("minecraft:overworld",a,a,"minecraft:chest",b,false);
        ok(st.find(chest.dim(),a)==null);st.chests.add(chest);
        ok(st.find(chest.dim(),b)==chest && st.find("minecraft:the_nether",b)==null);
        var src=st.setSource(chest,true);
        ok(st.find(chest.dim(),b).source() && !st.chests.contains(chest));
        var file=java.nio.file.Files.createTempFile("ap-test",".json");
        try{
            st.fly=true;st.cruise=3;st.reconnect=false;st.blacklist.add("glowstone");Profile.save(file,st);
            var copy=Profile.read(file);
            ok(!copy.fly && copy.flySpeed==2 && copy.find(chest.dim(),a).source());
            ok(copy.cruise==3 && !copy.reconnect && copy.blacklist.equals(java.util.List.of("glowstone")));
            copy.remove(src);ok(copy.find(chest.dim(),a)==null && copy.find(chest.dim(),b)==null);
            java.nio.file.Files.writeString(file,"{\"chests\":[{\"dim\":\"minecraft:overworld\",\"stand\":{\"x\":1},\"box\":{\"x\":2},\"type\":\"minecraft:chest\"}],\"portals\":{}}");
            ok(!Profile.read(file).chests.getFirst().source());
            ok(Profile.read(file).cruise==2 && Profile.read(file).reconnect);
        }finally{java.nio.file.Files.deleteIfExists(file);}
    }
    static void http() throws Exception {
        try(var w=new Web();var client=HttpClient.newHttpClient()) {
            String origin=w.address(),bearer="Bearer "+w.link().getFragment();
            var get=HttpRequest.newBuilder(URI.create(origin+"/api/state"));
            var read=HttpResponse.BodyHandlers.ofString();
            ok(client.send(get.build(),read).statusCode()==401);
            var view=client.send(HttpRequest.newBuilder(URI.create(origin)).build(),read);
            ok(view.statusCode()==200 && !view.body().contains(w.link().getFragment()));
            ok(view.headers().firstValue("Content-Security-Policy").isPresent());
            w.publish(java.util.Map.of("online",true));
            ok(client.send(get.header("Authorization",bearer).build(),read).body().contains("online"));
            var post=HttpRequest.newBuilder(URI.create(origin+"/api/action")).header("Authorization",bearer)
                .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString("{\"action\":\"stop\"}"));
            ok(client.send(post.build(),read).statusCode()==400);
            ok(client.send(post.setHeader("Origin","https://example.org").build(),read).statusCode()==403);
            ok(!w.emergency.get());
            ok(client.send(post.setHeader("Origin",origin).build(),read).statusCode()==202);
            ok(w.emergency.getAndSet(false));
            ok(client.send(post.POST(HttpRequest.BodyPublishers.ofString("{bad")).build(),read).statusCode()==400);
            ok(client.send(post.POST(HttpRequest.BodyPublishers.ofString("a".repeat(2200))).build(),read).statusCode()==413);
            var result=client.sendAsync(post.POST(HttpRequest.BodyPublishers.ofString("{\"action\":\"pause\"}")).build(),read);
            Web.Request r=null;
            for(int i=0;i<100 && r==null;i++){Thread.sleep(10);r=w.poll();}
            ok(r!=null && r.body().get("action").getAsString().equals("pause"));
            r.result().complete("");
            ok(result.get(2,TimeUnit.SECONDS).statusCode()==200);
        }
    }
    public static void main(String[] args) throws Exception {
        jobs();plans();pace();meals();routes();flight();cruiseAndRejoin();miningRoute();access();http();System.out.println(checks+" controles geslaagd.");
    }
}
