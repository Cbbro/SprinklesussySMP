package dev.sprinklesmp;

import dev.sprinklesmp.core.*;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Placing, stacking, opening and breaking money spawners. */
public final class SpawnerBlocks {
    private static final String TAG = "sprinklesmp_spawner";

    public static ItemStack item(Spawners.Type t, int count) {
        ItemStack s = new ItemStack(Items.SPAWNER, count);
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG, t.key());
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        s.set(DataComponents.CUSTOM_NAME, Component.literal(t.name()));
        return s;
    }

    private static Spawners.Type typeOf(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d == null ? null : Spawners.type(d.copyTag().getStringOr(TAG, ""));
    }

    private static String key(ServerLevel level, BlockPos p) {
        return level.dimension().identifier() + " " + p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static boolean allowed(ServerPlayer p, Data.Spawner s) {
        if (s.owner.equals(p.getUUID())) return true;
        String team = Store.eco.profile(p.getUUID()).team;
        return team != null && team.equals(Store.eco.profile(s.owner).team);
    }

    static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayer p) || !(world instanceof ServerLevel level) || p.isSpectator())
                return InteractionResult.PASS;
            ItemStack held = p.getItemInHand(hand);
            BlockPos clicked = hit.getBlockPos();
            Data.Spawner existing = Store.data.spawners.get(key(level, clicked));
            if (existing != null && level.getBlockState(clicked).is(Blocks.SPAWNER)) {
                if (hand != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
                if (!allowed(p, existing)) SprinkleSmp.tell(p, "That isn't your spawner.");
                else if (typeOf(held) != null && typeOf(held).key().equals(existing.type)) add(p, existing, held);
                else menu(p, level, clicked);
                p.containerMenu.sendAllDataToRemote();
                return InteractionResult.SUCCESS;
            }
            Spawners.Type type = typeOf(held);
            if (type == null) return InteractionResult.PASS;
            BlockPos pos = level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(hit.getDirection());
            if (!p.mayBuild() || !level.mayInteract(p, pos) || !level.getBlockState(pos).canBeReplaced()
                    || new AABB(pos).intersects(p.getBoundingBox())) {
                p.containerMenu.sendAllDataToRemote();
                return InteractionResult.FAIL;
            }
            level.setBlockAndUpdate(pos, Blocks.SPAWNER.defaultBlockState());
            Data.Spawner s = new Data.Spawner();
            s.owner = p.getUUID();
            s.type = type.key();
            s.since = System.currentTimeMillis();
            Store.data.spawners.put(key(level, pos), s);
            held.shrink(1);
            p.containerMenu.sendAllDataToRemote();
            SprinkleSmp.tell(p, type.name() + " placed. Right click it to collect.");
            return InteractionResult.SUCCESS;
        });

        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> {
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer p)) return true;
            String key = key(level, pos);
            Data.Spawner s = Store.data.spawners.get(key);
            if (s == null || !state.is(Blocks.SPAWNER)) return true;
            if (!allowed(p, s)) { SprinkleSmp.tell(p, "That isn't your spawner."); return false; }
            Store.eco.add(s.owner, Spawners.collect(s, System.currentTimeMillis()));
            Store.data.spawners.remove(key);
            level.removeBlock(pos, false);
            Store.give(p, item(Spawners.type(s.type), s.count));
            return false;
        });
    }

    private static void add(ServerPlayer p, Data.Spawner s, ItemStack held) {
        int n = Math.min(p.isShiftKeyDown() ? held.getCount() : 1, Spawners.MAX_STACK - s.count);
        if (n <= 0) { SprinkleSmp.tell(p, "This stack is full (64)."); return; }
        Spawners.settle(s, System.currentTimeMillis());
        s.count += n;
        held.shrink(n);
        SprinkleSmp.tell(p, "Stack is now " + s.count + ".");
    }

    private static void menu(ServerPlayer p, ServerLevel level, BlockPos pos) {
        String key = key(level, pos);
        Data.Spawner s = Store.data.spawners.get(key);
        Spawners.Type t = Spawners.type(s.type);
        Spawners.settle(s, System.currentTimeMillis());
        List<Menu.Button> b = new ArrayList<>();
        b.add(Menu.button(new ItemStack(Store.item(t.icon())), "Collect " + Economy.money(s.banked), () -> {
            if (Store.data.spawners.get(key) != s) return;
            long money = Spawners.collect(s, System.currentTimeMillis());
            Store.eco.add(p.getUUID(), money);
            SprinkleSmp.tell(p, "Collected " + Economy.money(money));
        }, s.count + "x " + t.name(), Economy.money(t.perMinute() * s.count) + " per minute", "Holds up to 12 hours"));
        Menu.open(p, t.name(), b, 0);
    }

    /** If a spawner was blown up, drop it as an item so it isn't lost. */
    static void cleanUp() {
        for (Iterator<Map.Entry<String, Data.Spawner>> it = Store.data.spawners.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            String[] k = e.getKey().split(" ");
            BlockPos pos = new BlockPos(Integer.parseInt(k[1]), Integer.parseInt(k[2]), Integer.parseInt(k[3]));
            for (ServerLevel level : Store.server.getAllLevels()) {
                if (!level.dimension().identifier().toString().equals(k[0]) || !level.isLoaded(pos)
                        || level.getBlockState(pos).is(Blocks.SPAWNER)) continue;
                Data.Spawner s = e.getValue();
                Store.eco.add(s.owner, Spawners.collect(s, System.currentTimeMillis()));
                level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    item(Spawners.type(s.type), s.count)));
                it.remove();
            }
        }
    }
}
