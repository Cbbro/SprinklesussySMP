package dev.sprinklesmp;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.*;

/** A read-only chest menu with clickable buttons and pages. Works with vanilla clients. */
public final class Menu {
    public record Button(ItemStack icon, Runnable action) {}

    public static Button button(ItemStack icon, String name, Runnable action, String... lore) {
        ItemStack s = icon.copy();
        if (name != null) s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(ChatFormatting.GOLD));
        List<Component> lines = new ArrayList<>();
        for (String l : lore) lines.add(Component.literal(l).withStyle(ChatFormatting.GRAY));
        if (!lines.isEmpty()) s.set(DataComponents.LORE, new ItemLore(lines));
        return new Button(s, action);
    }

    public static void open(ServerPlayer player, String title, List<Button> buttons, int page) {
        int pages = Math.max(1, (buttons.size() + 44) / 45);
        int current = Math.max(0, Math.min(page, pages - 1));
        Map<Integer, Button> slots = new HashMap<>();
        for (int i = 0; i < 45 && current * 45 + i < buttons.size(); i++) slots.put(i, buttons.get(current * 45 + i));
        if (current > 0) slots.put(45, button(new ItemStack(Items.ARROW), "Previous page", () -> open(player, title, buttons, current - 1)));
        if (current < pages - 1) slots.put(53, button(new ItemStack(Items.ARROW), "Next page", () -> open(player, title, buttons, current + 1)));
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new Gui(id, inv, slots),
            Component.literal(title + " (" + (current + 1) + "/" + pages + ")")));
    }

    private static final class Gui extends ChestMenu {
        private final Map<Integer, Button> slots;

        Gui(int id, Inventory inv, Map<Integer, Button> slots) {
            super(MenuType.GENERIC_9x6, id, inv, new SimpleContainer(54), 6);
            this.slots = slots;
            slots.forEach((i, b) -> getContainer().setItem(i, b.icon().copy()));
        }

        // Never call super here: that is what stops players taking the icons.
        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            Button b = slots.get(slot);
            sendAllDataToRemote();
            if (b != null && input == ContainerInput.PICKUP && player instanceof ServerPlayer sp) {
                // Run after this click is finished, and only once per opened menu.
                slots.clear();
                Store.server.execute(() -> { sp.closeContainer(); b.action().run(); });
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    }
}
