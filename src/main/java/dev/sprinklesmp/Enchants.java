package dev.sprinklesmp;

import dev.sprinklesmp.core.Economy;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.*;

/** The enchant picker, used by the shop and by /enchants. */
public final class Enchants {
    private static final long PER_LEVEL = 5_000, MENDING = 50_000;

    private static List<Holder.Reference<Enchantment>> options(ItemStack stack) {
        return Store.server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
            .filter(e -> e.value().canEnchant(stack) && !e.key().identifier().getPath().contains("curse"))
            .toList();
    }

    public static boolean canEnchant(ItemStack stack) { return !options(stack).isEmpty(); }

    private static int level(ItemStack stack, Holder<Enchantment> e) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(e);
    }

    private static long cost(ItemStack stack, Holder.Reference<Enchantment> e) {
        int missing = e.value().getMaxLevel() - level(stack, e);
        long each = e.key().identifier().getPath().equals("mending") ? MENDING : PER_LEVEL;
        return Math.max(0, missing) * each;
    }

    private static boolean fits(ItemStack stack, Holder<Enchantment> e) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet().stream()
            .allMatch(other -> other.equals(e) || Enchantment.areCompatible(other, e));
    }

    /** Buying new gear: choose enchants first, then pay for everything at once. */
    public static void shop(ServerPlayer p, ItemStack preview, long price) {
        List<Menu.Button> list = new ArrayList<>();
        list.add(Menu.button(preview, null, () -> {
            if (!Store.eco.take(p.getUUID(), price)) { SprinkleSmp.tell(p, "You need " + Economy.money(price)); return; }
            Store.give(p, preview.copy());
            SprinkleSmp.tell(p, "Bought for " + Economy.money(price));
        }, "Click to BUY for " + Economy.money(price)));
        for (var e : options(preview)) {
            long cost = cost(preview, e);
            if (cost == 0 || !fits(preview, e)) continue;
            int max = e.value().getMaxLevel();
            list.add(Menu.button(new ItemStack(Items.ENCHANTED_BOOK), e.value().description().getString() + " " + max, () -> {
                ItemStack next = preview.copy();
                next.enchant(e, max);
                shop(p, next, price + cost);
            }, "Add for " + Economy.money(cost)));
        }
        Menu.open(p, "Enchant and buy", list, 0);
    }

    /** Upgrading the item you're holding. */
    public static void held(ServerPlayer p) {
        ItemStack held = p.getMainHandItem();
        if (held.getCount() != 1 || !canEnchant(held)) { SprinkleSmp.tell(p, "Hold one piece of gear first."); return; }
        List<Menu.Button> list = new ArrayList<>();
        for (var e : options(held)) {
            long cost = cost(held, e);
            if (cost == 0 || !fits(held, e)) continue;
            int max = e.value().getMaxLevel();
            list.add(Menu.button(new ItemStack(Items.ENCHANTED_BOOK), e.value().description().getString() + " " + max, () -> {
                // The held item may have changed while the menu was open.
                if (p.getMainHandItem() != held || held.isEmpty()) return;
                if (!Store.eco.take(p.getUUID(), cost)) { SprinkleSmp.tell(p, "You need " + Economy.money(cost)); return; }
                held.enchant(e, max);
                held(p);
            }, "Add for " + Economy.money(cost)));
        }
        if (list.isEmpty()) { SprinkleSmp.tell(p, "Nothing left to add to that item."); return; }
        Menu.open(p, "Enchant held item", list, 0);
    }
}
