package dev.sprinklesmp;

import dev.sprinklesmp.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;

/** Shop, selling, auction house, orders and claims. */
public final class Market {
    private static String name(UUID id) { return Store.eco.profile(id).name; }

    public static void shop(ServerPlayer p) {
        List<Menu.Button> list = new ArrayList<>();
        String[][] tabs = {{"Blocks", "grass_block"}, {"Gear", "diamond_sword"}, {"Food", "cooked_beef"}, {"Everything else", "ender_pearl"}};
        for (String[] t : tabs)
            list.add(Menu.button(new ItemStack(Store.item("minecraft:" + t[1])), t[0], () -> browse(p, t[0], "")));
        Menu.open(p, "Shop", list, 0);
    }

    private static String category(Item item) {
        ItemStack s = new ItemStack(item);
        if (s.isDamageableItem()) return "Gear";
        if (s.has(DataComponents.FOOD)) return "Food";
        return item instanceof BlockItem ? "Blocks" : "Everything else";
    }

    public static void browse(ServerPlayer p, String tab, String search) {
        List<Menu.Button> list = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            String id = Store.id(item);
            long price = Prices.buy(id, item instanceof BlockItem);
            if (price < 0 || !id.contains(search.toLowerCase(Locale.ROOT).replace(' ', '_'))) continue;
            if (!tab.isEmpty() && !category(item).equals(tab)) continue;
            list.add(Menu.button(new ItemStack(item), null, () -> amounts(p, item, price), Economy.money(price) + " each"));
        }
        Menu.open(p, tab.isEmpty() ? "Shop search" : tab, list, 0);
    }

    private static void amounts(ServerPlayer p, Item item, long price) {
        List<Menu.Button> list = new ArrayList<>();
        int max = new ItemStack(item).getMaxStackSize();
        for (int n : new int[] {1, 16, 64}) {
            if (n > max) continue;
            list.add(Menu.button(new ItemStack(item, n), null, () -> {
                if (Store.eco.take(p.getUUID(), price * n)) Store.give(p, new ItemStack(item, n));
                else SprinkleSmp.tell(p, "Not enough money.");
                amounts(p, item, price);
            }, "Buy " + n + " for " + Economy.money(price * n)));
        }
        if (Enchants.canEnchant(new ItemStack(item)))
            list.add(Menu.button(new ItemStack(Items.ENCHANTED_BOOK), "Add enchants",
                () -> Enchants.shop(p, new ItemStack(item), price)));
        list.add(Menu.button(new ItemStack(Items.ARROW), "Back to shop", () -> shop(p)));
        Menu.open(p, "Buy", list, 0);
    }

    public static void shardShop(ServerPlayer p) {
        List<Menu.Button> list = new ArrayList<>();
        for (Spawners.Type t : Spawners.TYPES) {
            list.add(Menu.button(SpawnerBlocks.item(t, 1), null, () -> {
                var prof = Store.eco.profile(p.getUUID());
                if (prof.shards < t.shards()) SprinkleSmp.tell(p, "You need " + t.shards() + " shards.");
                else {
                    prof.shards -= t.shards();
                    Store.give(p, SpawnerBlocks.item(t, 1));
                }
                shardShop(p);
            }, t.shards() + " shards", "Makes " + Economy.money(t.perMinute()) + " per minute", "Stacks up to 64"));
        }
        Menu.open(p, "Spawner Shop", list, 0);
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
