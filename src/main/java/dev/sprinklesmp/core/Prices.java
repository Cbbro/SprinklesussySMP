package dev.sprinklesmp.core;

import java.util.*;

/**
 * The whole economy is built around two anchors: elytra $1,000,000 and totem $50,000.
 * Shop prices must stay at least 3x above anything they can be turned into and sold.
 */
public final class Prices {
    public static final Map<String, Long> SELL = new LinkedHashMap<>();
    private static final Map<String, Long> BUY = new HashMap<>();

    private static void load(Map<String, Long> map, String list) {
        for (String s : list.split(",")) {
            String[] a = s.trim().split(" ");
            map.put("minecraft:" + a[0], Long.parseLong(a[1]));
        }
    }

    static {
        load(SELL, "cobblestone 5,stone 10,dirt 5,sand 10,gravel 10,oak_log 20,spruce_log 20,birch_log 20,"
            + "wheat 25,carrot 15,potato 15,sugar_cane 20,pumpkin 40,melon_slice 10,cactus 20,nether_wart 30,"
            + "coal 40,raw_iron 100,iron_ingot 125,raw_gold 150,gold_ingot 175,redstone 25,lapis_lazuli 30,"
            + "diamond 1000,emerald 300,netherite_scrap 4500,rotten_flesh 10,bone 30,string 25,gunpowder 60,"
            + "ender_pearl 100,blaze_rod 200,cooked_porkchop 50");

        load(BUY, "elytra 1000000,totem_of_undying 50000,"
            + "enchanted_golden_apple 150000,golden_apple 2500,golden_carrot 200,cooked_beef 100,"
            + "nether_star 250000,beacon 300000,trident 150000,heavy_core 400000,mace 450000,"
            + "shulker_shell 75000,heart_of_the_sea 50000,wither_skeleton_skull 50000,dragon_head 250000,"
            + "netherite_ingot 75000,netherite_block 675000,netherite_upgrade_smithing_template 100000,"
            + "ancient_debris 15000,"
            + "diamond 5000,diamond_block 45000,emerald 1000,emerald_block 9000,"
            + "iron_ingot 500,iron_block 4000,gold_ingot 700,gold_block 6000,"
            + "raw_iron 400,raw_iron_block 3500,raw_gold 600,raw_gold_block 5000,"
            + "coal 150,coal_block 1200,redstone 100,redstone_block 800,lapis_lazuli 120,lapis_block 1000,"
            + "hay_block 800,melon 300,pumpkin 150,cobweb 100,ender_pearl 500,blaze_rod 800,"
            + "cooked_porkchop 250,gunpowder 250,rotten_flesh 100,bone 250,string 250,wheat 250,nether_wart 100,netherite_scrap 15000,"
            + "obsidian 1000,end_crystal 5000,experience_bottle 500,sponge 5000,arrow 50");
    }

    private static final Set<String> BANNED = Set.of("air", "barrier", "bedrock", "light", "jigsaw", "debug_stick",
        "knowledge_book", "structure_block", "structure_void", "command_block", "chain_command_block",
        "repeating_command_block", "command_block_minecart", "end_portal_frame", "reinforced_deepslate",
        "spawner", "trial_spawner", "vault", "dragon_egg", "test_block", "test_instance_block", "petrified_oak_slab",
        "potion", "splash_potion", "lingering_potion", "tipped_arrow", "enchanted_book", "written_book",
        "filled_map", "player_head");

    /** Price in the /shop, or -1 if it is not for sale. */
    public static long buy(String id, boolean block) {
        String name = id.substring(id.indexOf(':') + 1);
        if (BANNED.contains(name) || name.endsWith("_spawn_egg")) return -1;
        Long fixed = BUY.get(id);
        if (fixed != null) return fixed;
        if (name.endsWith("_ore")) return name.contains("diamond") ? 20_000 : 5_000;
        if (name.endsWith("shulker_box")) return 200_000;
        if (name.startsWith("netherite_")) return 100_000;
        if (name.startsWith("diamond_")) return 25_000;
        return block ? 100 : 250;
    }
}
