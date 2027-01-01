package dev.sprinklesmp.core;

import java.util.*;

/** Everything that gets saved. Plain Java so it can be tested without Minecraft. */
public class Data {
    public Map<UUID, Profile> players = new HashMap<>();
    public Map<String, Team> teams = new HashMap<>();
    public List<Listing> listings = new ArrayList<>();
    public List<Order> orders = new ArrayList<>();
    public Loc spawn;
    /** Keyed by "dimension x y z". */
    public Map<String, Spawner> spawners = new HashMap<>();
    public int nextId = 1;

    public static class Profile {
        public String name = "?";
        public long money = 5_000, shards = 50, bounty = 0, lastDaily = 0, playSeconds = 0;
        public int kills = 0, deaths = 0, streak = 0;
        public String team;
        public Map<String, Loc> homes = new LinkedHashMap<>();
        /** Items waiting for /claim, as item JSON. */
        public List<String> claims = new ArrayList<>();
    }

    public record Loc(String dim, double x, double y, double z, float yaw, float pitch) {}

    public static class Team {
        public UUID owner;
        public Set<UUID> members = new HashSet<>();
        public Loc home;
        public boolean friendlyFire = false;
    }

    public static class Listing {
        public int id;
        public UUID seller;
        public String item;
        public long price, expires;
    }

    public static class Spawner {
        public UUID owner;
        public String type;
        public int count = 1;
        public long since, banked;
    }

    public static class Order {
        public int id;
        public UUID buyer;
        public String itemId;
        public int remaining;
        public long each;
    }
}
