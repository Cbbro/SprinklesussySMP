package dev.sprinklesmp.core;

import java.util.List;

/** Money spawners: bought with shards, earn money over time, even while you are offline. */
public final class Spawners {
    public static final int MAX_STACK = 64;
    public static final long MAX_MINUTES = 12 * 60;

    public record Type(String key, String name, String icon, long shards, long perMinute) {}

    public static final List<Type> TYPES = List.of(
        new Type("pig", "Pig Spawner", "minecraft:cooked_porkchop", 50, 1_000),
        new Type("skeleton", "Skeleton Spawner", "minecraft:bone", 150, 4_000),
        new Type("creeper", "Creeper Spawner", "minecraft:gunpowder", 300, 10_000),
        new Type("blaze", "Blaze Spawner", "minecraft:blaze_rod", 600, 25_000),
        new Type("golem", "Iron Golem Spawner", "minecraft:iron_ingot", 1500, 60_000));

    public static Type type(String key) {
        for (Type t : TYPES) if (t.key().equals(key)) return t;
        return null;
    }

    /** Banks whole minutes of earnings. Always call before changing the count. */
    public static void settle(Data.Spawner s, long now) {
        Type t = type(s.type);
        long minutes = (now - s.since) / 60_000;
        if (t == null || minutes <= 0) return;
        long cap = t.perMinute() * s.count * MAX_MINUTES;
        s.banked = Math.min(cap, s.banked + t.perMinute() * s.count * Math.min(minutes, MAX_MINUTES));
        s.since += minutes * 60_000;
    }

    public static long collect(Data.Spawner s, long now) {
        settle(s, now);
        long money = s.banked;
        s.banked = 0;
        return money;
    }
}
