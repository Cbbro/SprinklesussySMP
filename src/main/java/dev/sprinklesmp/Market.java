package dev.sprinklesmp;

import dev.sprinklesmp.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;

/** Shop, selling, auction house, orders and claims. */
public final class Market {
    private static String name(UUID id) { return Store.eco.profile(id).name; }

    public static void shop(ServerPlayer p, boolean shards) {
        List<Menu.Button> list = new ArrayList<>();
        (shards ? Prices.SHARD_SHOP : Prices.SHOP).forEach((id, price) -> list.add(Menu.button(
            new ItemStack(Store.item(id)), null, () -> {
                var prof = Store.eco.profile(p.getUUID());
                if (shards) {
                    if (prof.shards < price) { SprinkleSmp.tell(p, "Not enough shards."); return; }
                    prof.shards -= price;
                } else if (!Store.eco.take(p.getUUID(), price)) { SprinkleSmp.tell(p, "Not enough money."); return; }
                Store.give(p, new ItemStack(Store.item(id)));
                shop(p, shards);
            }, "Buy 1 for " + (shards ? price + " shards" : Economy.money(price)))));
        Menu.open(p, shards ? "Shard Shop" : "Shop", list, 0);
    }

    public static void sell(ServerPlayer p, boolean all) {
        var inv = p.getInventory();
        long total = 0;
        for (int i = 0; i < 36; i++) {
            if (!all && i != inv.getSelectedSlot()) continue;
            ItemStack s = inv.getItem(i);
            Long price = Store.plain(s) ? Prices.SELL.get(Store.id(s.getItem())) : null;
            if (price == null) continue;
            total += price * s.getCount();
            inv.setItem(i, ItemStack.EMPTY);
        }
        if (total == 0) { SprinkleSmp.tell(p, "Nothing sellable there. See /worth."); return; }
        Store.eco.add(p.getUUID(), total);
        SprinkleSmp.tell(p, "Sold for " + Economy.money(total));
    }

    public static void auctionSell(ServerPlayer p, long price) {
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty()) { SprinkleSmp.tell(p, "Hold the item you want to sell."); return; }
        if (Store.eco.list(p.getUUID(), Store.encode(held), price, System.currentTimeMillis()) == null) {
            SprinkleSmp.tell(p, "Bad price, or you already have 18 listings.");
            return;
        }
        p.getInventory().setItem(p.getInventory().getSelectedSlot(), ItemStack.EMPTY);
        SprinkleSmp.tell(p, "Listed for " + Economy.money(price));
    }

    public static void auction(ServerPlayer p, String search) {
        Store.eco.expire(System.currentTimeMillis());
        List<Menu.Button> list = new ArrayList<>();
        for (Data.Listing l : Store.data.listings) {
            ItemStack s = Store.decode(l.item);
            if (s.isEmpty() || !Store.id(s.getItem()).contains(search.toLowerCase(Locale.ROOT))) continue;
            boolean mine = l.seller.equals(p.getUUID());
            list.add(Menu.button(s, null, () -> {
                String bought = Store.eco.buy(p.getUUID(), l.id, System.currentTimeMillis());
                if (bought == null) SprinkleSmp.tell(p, "Sold out, expired, or too expensive.");
                else Store.give(p, Store.decode(bought));
            }, Economy.money(l.price), "Seller: " + name(l.seller), mine ? "Click to cancel" : "Click to buy"));
        }
        Menu.open(p, "Auction House", list, 0);
    }

    public static void createOrder(ServerPlayer p, int amount, long each) {
        ItemStack held = p.getMainHandItem();
        if (!Store.plain(held)) { SprinkleSmp.tell(p, "Hold a normal, unmodified example of the item."); return; }
        if (Store.eco.order(p.getUUID(), Store.id(held.getItem()), amount, each) == null) {
            SprinkleSmp.tell(p, "Can't place that order. Check your balance (max 10 orders).");
            return;
        }
        SprinkleSmp.tell(p, "Order placed. Money is held until it's filled.");
    }

    public static void orders(ServerPlayer p) {
        List<Menu.Button> list = new ArrayList<>();
        for (Data.Order o : Store.data.orders) {
            boolean mine = o.buyer.equals(p.getUUID());
            list.add(Menu.button(new ItemStack(Store.item(o.itemId)), null, () -> {
                if (mine) Store.eco.cancelOrder(p.getUUID(), o.id);
                else fill(p, o);
            }, "Wanted: " + o.remaining, Economy.money(o.each) + " each", "Buyer: " + name(o.buyer),
                mine ? "Click to cancel and refund" : "Click to deliver from inventory"));
        }
        Menu.open(p, "Orders", list, 0);
    }

    private static void fill(ServerPlayer p, Data.Order o) {
        var inv = p.getInventory();
        int total = 0;
        for (int i = 0; i < 36 && o.remaining > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!Store.plain(s) || !Store.id(s.getItem()).equals(o.itemId)) continue;
            int used = Store.eco.deliver(p.getUUID(), o, s.getCount());
            if (used == 0) break;
            var claims = Store.eco.profile(o.buyer).claims;
            claims.add(Store.encode(s.copyWithCount(used)));
            s.shrink(used);
            total += used;
        }
        SprinkleSmp.tell(p, total == 0 ? "Nothing to deliver." : "Delivered " + total + " for " + Economy.money(total * o.each));
    }

    public static void claim(ServerPlayer p) {
        var claims = Store.eco.profile(p.getUUID()).claims;
        List<Menu.Button> list = new ArrayList<>();
        for (String json : claims) {
            ItemStack s = Store.decode(json);
            if (s.isEmpty()) continue;
            list.add(Menu.button(s, null, () -> {
                if (claims.remove(json)) Store.give(p, Store.decode(json));
                claim(p);
            }));
        }
        if (list.isEmpty()) list.add(Menu.button(new ItemStack(Items.BARRIER), "Nothing to claim", () -> {}));
        Menu.open(p, "Claims", list, 0);
    }
}
