package nl.timon.autopilot;

import com.google.gson.JsonObject;
import java.util.*;

/** Immutable, fully specified browser request. No chat or console commands. */
record Job(Kind type, Pos a, Pos b, int seconds, String block, int depot, boolean unload, boolean autoSize) {
    enum Kind { WALK, WAIT, MINE, BUILD, DEPOT, PROOF }
    static final List<String> MATERIALS = List.of(
        "stone", "cobblestone", "netherrack", "deepslate", "cobbled_deepslate",
        "dirt", "grass_block", "andesite", "diorite", "granite", "tuff", "basalt",
        "blackstone", "end_stone", "smooth_stone", "stone_bricks", "nether_bricks",
        "glass", "oak_planks", "spruce_planks", "white_concrete", "moss_block");
    static final Set<String> TERRAIN=Set.of(
        "stone","dirt","coarse_dirt","grass_block","podzol","gravel","sand","red_sand",
        "clay","sandstone","red_sandstone","mud","moss_block","tuff","calcite",
        "deepslate","netherrack","blackstone","basalt","smooth_basalt","end_stone",
        "andesite","granite","diorite","soul_sand","soul_soil","nether_quartz_ore",
        "nether_gold_ore","ancient_debris","gilded_blackstone","crimson_nylium","warped_nylium",
        "coal_ore","iron_ore","copper_ore","gold_ore","redstone_ore","lapis_ore","diamond_ore","emerald_ore",
        "deepslate_coal_ore","deepslate_iron_ore","deepslate_copper_ore","deepslate_gold_ore",
        "deepslate_redstone_ore","deepslate_lapis_ore","deepslate_diamond_ore","deepslate_emerald_ore",
        // Fences block the way down and are part of the area to clear.
        "nether_brick_fence","oak_fence","spruce_fence","birch_fence","jungle_fence","acacia_fence",
        "dark_oak_fence","mangrove_fence","cherry_fence","pale_oak_fence","bamboo_fence","crimson_fence","warped_fence");
    record Pos(int x, int y, int z) {
        @Override public String toString() { return x + " " + y + " " + z; }
    }

    private static String text(JsonObject o, String k) {
        if (!o.has(k) || !o.get(k).isJsonPrimitive()) throw new IllegalArgumentException("Vul " + k + " in.");
        return o.get(k).getAsString();
    }
    static int number(JsonObject o, String k, int lo, int hi) {
        String s = text(o, k);
        if (!s.matches("-?[0-9]{1,9}")) throw new IllegalArgumentException("Ongeldig geheel getal voor " + k + ".");
        int v = Integer.parseInt(s);
        if (v < lo || v > hi) throw new IllegalArgumentException(k + " moet tussen " + lo + " en " + hi + " liggen.");
        return v;
    }
    private static Pos point(JsonObject o, String s, int minY, int maxY) {
        return new Pos(number(o, "x"+s, -29999984, 29999984), number(o, "y"+s, minY, maxY),
                       number(o, "z"+s, -29999984, 29999984));
    }
    static Job parse(JsonObject o, int minY, int maxY) {
        Kind k;
        try { k = Kind.valueOf(text(o,"type")); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Onbekende taak."); }
        if (k == Kind.WAIT) return new Job(k, null, null, number(o, "seconds", 1, 86400), "",0,false,false);
        Pos a = point(o, "", minY, maxY);
        if (k == Kind.WALK) return new Job(k, a, null, 0, "",0,false,false);
        if (k == Kind.PROOF) {
            String cover=text(o,"block").replace("minecraft:","");
            if (!Proof.cover(cover)) throw new IllegalArgumentException("Kies een blok waarop niets kan spawnen, zoals een slab of knop.");
            return new Job(k, a, null, number(o,"radius",Proof.NEAR,128), cover,0,false,false);
        }
        Pos b = point(o, "2", minY, maxY);
        String material = k==Kind.DEPOT?"terrain":text(o, "block");
        if (k==Kind.MINE && material.equals("all")) material="all";
        else if (!MATERIALS.contains(material) && !((k==Kind.MINE || k==Kind.DEPOT) && (material.equals("terrain") || TERRAIN.contains(material)))) throw new IllegalArgumentException("Kies een ondersteund blok.");
        long w = 1L + Math.abs(a.x-b.x), h = 1L + Math.abs(a.y-b.y), d = 1L + Math.abs(a.z-b.z);
        if (k==Kind.DEPOT && (Math.max(w,Math.max(h,d))>64 || w*h*d>32768))
            throw new IllegalArgumentException("Maximaal 32.768 plekken en 64 blokken per as.");
        if (k==Kind.MINE && count((int)w,(int)h,(int)d)>MAX_PIECES)
            throw new IllegalArgumentException("Gebied te groot: maximaal "+MAX_PIECES+" delen van 64 × 64 blokken.");
        if (k==Kind.BUILD && (Math.max(w,Math.max(h,d)) > 32 || w*h*d > 512))
            throw new IllegalArgumentException("Maximaal 512 plekken en 32 blokken per as.");
        if (!o.has("confirm") || !o.get("confirm").isJsonPrimitive()
                || !o.getAsJsonPrimitive("confirm").isBoolean() || !o.get("confirm").getAsBoolean())
            throw new IllegalArgumentException("Controleer en bevestig het gebied.");
        int boxes=(k==Kind.MINE || k==Kind.DEPOT) && o.has("depot") ? number(o,"depot",0,8):0;
        if(k==Kind.DEPOT && boxes==0) throw new IllegalArgumentException("Kies 1 tot 8 shulkerboxen.");
        boolean unload=k==Kind.DEPOT && o.has("unload") && o.get("unload").isJsonPrimitive()
            && o.getAsJsonPrimitive("unload").isBoolean() && o.get("unload").getAsBoolean();
        boolean auto=k==Kind.MINE && boxes>0 && o.has("autoSize") && o.get("autoSize").isJsonPrimitive()
            && o.getAsJsonPrimitive("autoSize").isBoolean() && o.get("autoSize").getAsBoolean();
        return new Job(k, a, b, 0, material,boxes,unload,auto);
    }
    /** One mining piece: at most 64 blocks wide and deep and 32.768 cells. */
    static final int SIDE=64, VOLUME=32768, MAX_PIECES=256;
    private static int parts(int n){return (n+SIDE-1)/SIDE;}
    private static int slab(int w,int d){
        int tw=(w+parts(w)-1)/parts(w), td=(d+parts(d)-1)/parts(d);
        return Math.max(1,Math.min(SIDE,VOLUME/(tw*td)));
    }
    static long count(int w,int h,int d){
        return (long)parts(w)*parts(d)*((h+slab(w,d)-1)/slab(w,d));
    }
    /** Split a mining area of any size into pieces. Slabs run from the top
     *  down; within a slab the tiles follow a serpentine from corner a. So
     *  the whole area is still cleared layer by layer, slab by slab. Only the
     *  first piece builds storage. */
    List<Job> pieces(){
        if(type!=Kind.MINE)return List.of(this);
        int x0=Math.min(a.x,b.x),x1=Math.max(a.x,b.x),y0=Math.min(a.y,b.y),y1=Math.max(a.y,b.y),z0=Math.min(a.z,b.z),z1=Math.max(a.z,b.z);
        int w=x1-x0+1,h=y1-y0+1,d=z1-z0+1;
        if(w<=SIDE && d<=SIDE && h<=SIDE && (long)w*h*d<=VOLUME)return List.of(this);
        int px=parts(w),pz=parts(d),sh=slab(w,d);
        boolean east=a.x>b.x, south=a.z>b.z;
        var out=new ArrayList<Job>();
        for(int top=y1;top>=y0;top-=sh){
            int bottom=Math.max(y0,top-sh+1);
            for(int r=0;r<pz;r++){
                int zi=south?pz-1-r:r;
                int za=z0+(int)((long)zi*d/pz), zb=z0+(int)((long)(zi+1)*d/pz)-1;
                for(int c=0;c<px;c++){
                    int col=(r&1)==0?c:px-1-c;
                    int xi=east?px-1-col:col;
                    int xa=x0+(int)((long)xi*w/px), xb=x0+(int)((long)(xi+1)*w/px)-1;
                    boolean first=out.isEmpty();
                    out.add(new Job(type,new Pos(xa,top,za),new Pos(xb,bottom,zb),0,block,first?depot:0,false,first && autoSize));
                }
            }
        }
        return out;
    }
    String title() {
        return switch(type) {
            case WAIT -> "Wacht " + seconds + " s";
            case WALK -> "Reis naar " + a;
            case MINE -> "Graaf • " + (block.equals("terrain")?"terrein":block.equals("all")?"alle blokken":block)+(depot>0?" + opslag ("+(autoSize?"auto":depot)+")":"");
            case DEPOT -> "Opslag naast de mijn ("+depot+")"+(unload?" + lossen":"");
            case BUILD -> "Bouw • " + block;
            case PROOF -> "Spawnproof • " + seconds + " blokken rond " + a + " • " + block;
        };
    }
}
