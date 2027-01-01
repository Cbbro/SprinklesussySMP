import dev.sprinklesmp.core.*;
import java.util.UUID;

public class CoreTest {
    static int n = 0;
    static void check(boolean ok) { n++; if (!ok) throw new AssertionError("check " + n); }

    public static void main(String[] args) {
        Data d = new Data();
        Economy e = new Economy(d);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        check(Economy.parse("2.5k") == 2500 && Economy.parse("3m") == 3_000_000);
        check(Economy.parse("-5") == -1 && Economy.parse("0") == -1 && Economy.parse("999999999b") == -1);
        check(e.pay(a, b, 100) && e.profile(a).money == 4900 && e.profile(b).money == 5100);
        check(!e.pay(a, b, 4901) && !e.pay(a, a, 1));
        int id = e.list(a, "item", 50, 0).id;
        check("item".equals(e.buy(b, id, 1)) && e.buy(b, id, 1) == null && e.profile(a).money == 4950);
        e.list(a, "old", 50, 0);
        e.expire(Economy.LISTING_MS);
        check(d.listings.isEmpty() && e.profile(a).claims.contains("old"));
        Data.Order o = e.order(a, "x", 10, 10);
        check(o != null && e.profile(a).money == 4850);
        check(e.deliver(a, o, 5) == 0 && e.deliver(b, o, 4) == 4);
        check(e.cancelOrder(a, o.id) && e.profile(a).money == 4910 && !e.cancelOrder(a, o.id));
        check(e.order(a, "x", 100000, Economy.MAX) == null);
        check(e.placeBounty(a, b, 100) && e.kill(a, b) == 100 && e.profile(a).money == 4910);
        check(e.daily(a, 100_000_000L) == 25_000 && e.daily(a, 100_000_001L) == 0);
        Prices.SELL.forEach((k, v) -> check(Prices.buy(k, false) >= v * 3 && Prices.buy(k, true) >= v * 3));
        String[][] packed = {{"iron_block","iron_ingot"},{"gold_block","gold_ingot"},{"diamond_block","diamond"},{"emerald_block","emerald"},
            {"redstone_block","redstone"},{"lapis_block","lapis_lazuli"},{"coal_block","coal"},{"raw_iron_block","raw_iron"},
            {"raw_gold_block","raw_gold"},{"hay_block","wheat"},{"melon","melon_slice"}};
        for (String[] p : packed) check(Prices.buy("minecraft:" + p[0], true) >= 27 * Prices.SELL.get("minecraft:" + p[1]));
        check(Prices.buy("minecraft:elytra", false) == 1_000_000 && Prices.buy("minecraft:totem_of_undying", false) == 50_000);
        check(Prices.buy("minecraft:bedrock", true) == -1 && Prices.buy("minecraft:pig_spawn_egg", false) == -1);
        Data.Spawner s = new Data.Spawner();
        s.type = "pig";
        check(Spawners.collect(s, 59_999) == 0 && Spawners.collect(s, 150_000) == 2000 && Spawners.collect(s, 150_000) == 0);
        s.count = 2;
        check(Spawners.collect(s, 1_000_000_000L) == 2 * 1000 * Spawners.MAX_MINUTES);
        System.out.println("PASS " + n + " checks");
    }
}
