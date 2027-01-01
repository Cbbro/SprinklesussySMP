package dev.sprinklesmp.core;

import java.util.*;

/** All money movement lives here. Every method either fully happens or does nothing. */
public final class Economy {
    public static final long MAX = 1_000_000_000_000L;
    public static final long LISTING_MS = 48L * 60 * 60 * 1000;
    private final Data data;

    public Economy(Data data) { this.data = data; }

    public Data.Profile profile(UUID id) { return data.players.computeIfAbsent(id, k -> new Data.Profile()); }

    /** Accepts 500, 2.5k, 3m, 1b. Returns -1 if invalid. */
    public static long parse(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (!s.matches("\\d{1,13}(\\.\\d{1,3})?[kmb]?")) return -1;
        long mult = 1;
        char last = s.charAt(s.length() - 1);
        if (last == 'k') mult = 1_000L;
        if (last == 'm') mult = 1_000_000L;
        if (last == 'b') mult = 1_000_000_000L;
        if (mult > 1) s = s.substring(0, s.length() - 1);
        long value = new java.math.BigDecimal(s).multiply(java.math.BigDecimal.valueOf(mult)).longValue();
        return value > 0 && value <= MAX ? value : -1;
    }

    public static String money(long v) { return "$" + String.format(Locale.US, "%,d", v); }

    public void add(UUID id, long amount) {
        Data.Profile p = profile(id);
        p.money = Math.min(MAX, p.money + amount);
    }

    public boolean take(UUID id, long amount) {
        Data.Profile p = profile(id);
        if (amount < 0 || p.money < amount) return false;
        p.money -= amount;
        return true;
    }

    public boolean pay(UUID from, UUID to, long amount) {
        if (from.equals(to) || amount <= 0 || !take(from, amount)) return false;
        add(to, amount);
        return true;
    }

    public Data.Listing list(UUID seller, String item, long price, long now) {
        if (price <= 0 || price > MAX) return null;
        if (data.listings.stream().filter(l -> l.seller.equals(seller)).count() >= 18) return null;
        Data.Listing l = new Data.Listing();
        l.id = data.nextId++;
        l.seller = seller;
        l.item = item;
        l.price = price;
        l.expires = now + LISTING_MS;
        data.listings.add(l);
        return l;
    }

    /** Buys a listing, or cancels it if the clicker is the seller. Returns the item, or null. */
    public String buy(UUID buyer, int id, long now) {
        for (Data.Listing l : data.listings) {
            if (l.id != id) continue;
            if (!l.seller.equals(buyer)) {
                if (now >= l.expires || !pay(buyer, l.seller, l.price)) return null;
            }
            data.listings.remove(l);
            return l.item;
        }
        return null;
    }

    public void expire(long now) {
        data.listings.removeIf(l -> {
            if (now < l.expires) return false;
            profile(l.seller).claims.add(l.item);
            return true;
        });
    }

    /** The money is held up front so the order can always pay. */
    public Data.Order order(UUID buyer, String itemId, int amount, long each) {
        if (amount <= 0 || amount > 100_000 || each <= 0 || each > MAX / amount) return null;
        if (data.orders.stream().filter(o -> o.buyer.equals(buyer)).count() >= 10) return null;
        if (!take(buyer, each * amount)) return null;
        Data.Order o = new Data.Order();
        o.id = data.nextId++;
        o.buyer = buyer;
        o.itemId = itemId;
        o.remaining = amount;
        o.each = each;
        data.orders.add(o);
        return o;
    }

    /** Pays the seller for up to 'offered' items. Returns how many were accepted. */
    public int deliver(UUID seller, Data.Order o, int offered) {
        if (!data.orders.contains(o) || o.buyer.equals(seller) || offered <= 0) return 0;
        int used = Math.min(offered, o.remaining);
        o.remaining -= used;
        add(seller, o.each * used);
        if (o.remaining == 0) data.orders.remove(o);
        return used;
    }

    public boolean cancelOrder(UUID buyer, int id) {
        for (Data.Order o : data.orders) {
            if (o.id == id && o.buyer.equals(buyer)) {
                data.orders.remove(o);
                add(buyer, o.each * o.remaining);
                return true;
            }
        }
        return false;
    }

    public boolean placeBounty(UUID from, UUID target, long amount) {
        if (from.equals(target) || amount < 100 || !take(from, amount)) return false;
        Data.Profile t = profile(target);
        t.bounty = Math.min(MAX, t.bounty + amount);
        return true;
    }

    /** Records a PvP kill and returns the bounty collected. Teammates collect nothing. */
    public long kill(UUID killer, UUID victim) {
        Data.Profile k = profile(killer), v = profile(victim);
        k.kills++;
        k.streak++;
        v.deaths++;
        v.streak = 0;
        if (k.team != null && k.team.equals(v.team)) return 0;
        long reward = v.bounty;
        v.bounty = 0;
        add(killer, reward);
        return reward;
    }

    public long daily(UUID id, long now) {
        Data.Profile p = profile(id);
        if (now - p.lastDaily < 20L * 60 * 60 * 1000) return 0;
        p.lastDaily = now;
        add(id, 25_000);
        p.shards += 100;
        return 25_000;
    }
}
