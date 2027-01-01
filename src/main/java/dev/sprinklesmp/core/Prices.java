package dev.sprinklesmp.core;

import java.util.*;

/** Change the economy here. Shop prices must stay well above sell prices. */
public final class Prices {
    public static final Map<String, Long> SELL = new LinkedHashMap<>();
    public static final Map<String, Long> SHOP = new LinkedHashMap<>();
    public static final Map<String, Long> SHARD_SHOP = new LinkedHashMap<>();

    private static void put(Map<String, Long> map, String id, long price) { map.put("minecraft:" + id, price); }

    static {
        String sell = "cobblestone 1,stone 2,dirt 1,sand 2,gravel 2,oak_log 4,spruce_log 4,birch_log 4,"
            + "wheat 5,carrot 3,potato 3,sugar_cane 4,pumpkin 8,melon_slice 2,cactus 4,nether_wart 6,"
            + "coal 8,raw_iron 20,iron_ingot 25,raw_gold 30,gold_ingot 35,redstone 5,lapis_lazuli 6,"
            + "diamond 150,emerald 60,netherite_scrap 900,rotten_flesh 2,bone 6,string 5,gunpowder 12,"
            + "ender_pearl 20,blaze_rod 40";
        for (String s : sell.split(",")) { String[] a = s.split(" "); put(SELL, a[0], Long.parseLong(a[1])); }
        String shop = "cooked_beef 15,golden_carrot 40,oak_log 20,stone 10,sand 12,glass 15,torch 5,"
            + "arrow 8,ender_pearl 100,experience_bottle 60,obsidian 100,totem_of_undying 5000,end_crystal 1500";
        for (String s : shop.split(",")) { String[] a = s.split(" "); put(SHOP, a[0], Long.parseLong(a[1])); }
        String shards = "enchanted_golden_apple 250,elytra 1500,shulker_shell 200,netherite_upgrade_smithing_template 600,nether_star 1200,trident 800";
        for (String s : shards.split(",")) { String[] a = s.split(" "); put(SHARD_SHOP, a[0], Long.parseLong(a[1])); }
    }
}
