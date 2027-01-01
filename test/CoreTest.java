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
        check(e.pay(a, b, 100) && e.profile(a).money == 400 && e.profile(b).money == 600);
        check(!e.pay(a, b, 401) && !e.pay(a, a, 1));
        int id = e.list(a, "item", 50, 0).id;
        check("item".equals(e.buy(b, id, 1)) && e.buy(b, id, 1) == null && e.profile(a).money == 450);
        e.list(a, "old", 50, 0);
        e.expire(Economy.LISTING_MS);
        check(d.listings.isEmpty() && e.profile(a).claims.contains("old"));
        Data.Order o = e.order(a, "x", 10, 10);
        check(o != null && e.profile(a).money == 350);
        check(e.deliver(a, o, 5) == 0 && e.deliver(b, o, 4) == 4);
        check(e.cancelOrder(a, o.id) && e.profile(a).money == 410 && !e.cancelOrder(a, o.id));
        check(e.order(a, "x", 100000, Economy.MAX) == null);
        check(e.placeBounty(a, b, 100) && e.kill(a, b) == 100 && e.profile(a).money == 410);
        check(e.daily(a, 100_000_000L) == 1000 && e.daily(a, 100_000_001L) == 0);
        Prices.SHOP.forEach((k, v) -> check(!Prices.SELL.containsKey(k) || v >= Prices.SELL.get(k) * 3));
        System.out.println("PASS " + n + " checks");
    }
}
