package dev.sprinklesmp;

import dev.sprinklesmp.core.Economy;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SprinkleSmp implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("sprinklesmp");
    private int ticks;

    public static void tell(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.AQUA));
    }

    public static void broadcast(String text) {
        Store.server.getPlayerList().getPlayers().forEach(p -> tell(p, text));
    }

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((d, access, env) -> ModCommands.register(d));
        SpawnerBlocks.register();
        ServerLifecycleEvents.SERVER_STARTED.register(Store::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> Store.save());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.player;
            Store.eco.profile(p.getUUID()).name = p.getName().getString();
            tell(p, "Welcome to Sprinkle SMP! Type /menu to start.");
            Sidebar.show(p);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            // Logging out mid-fight counts as dying.
            ServerPlayer p = handler.player;
            if (Teleports.tagged(p) && p.isAlive() && server.isRunning()) p.kill(p.level());
            Teleports.combat.remove(p.getUUID());
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer v && source.getEntity() instanceof ServerPlayer a && a != v) {
                String team = Store.eco.profile(v.getUUID()).team;
                if (team != null && team.equals(Store.eco.profile(a.getUUID()).team)) {
                    var t = Store.data.teams.get(team);
                    return t == null || t.friendlyFire;
                }
            }
            return true;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (entity instanceof ServerPlayer v && source.getEntity() instanceof ServerPlayer a && a != v) {
                long until = System.currentTimeMillis() + 15_000;
                Teleports.combat.put(v.getUUID(), until);
                Teleports.combat.put(a.getUUID(), until);
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof ServerPlayer v)) return;
            Teleports.back.put(v.getUUID(), Teleports.here(v));
            Teleports.combat.remove(v.getUUID());
            if (source.getEntity() instanceof ServerPlayer a && a != v) {
                long reward = Store.eco.kill(a.getUUID(), v.getUUID());
                if (reward > 0) broadcast(a.getName().getString() + " claimed a " + Economy.money(reward) + " bounty!");
            } else {
                var s = Store.eco.profile(v.getUUID());
                s.deaths++;
                s.streak = 0;
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Teleports.tick();
            if (++ticks % 20 != 0) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                var s = Store.eco.profile(p.getUUID());
                if (++s.playSeconds % 60 == 0) s.shards += 10;
                Sidebar.update(p);
            }
            if (ticks % 200 == 0) {
                SpawnerBlocks.cleanUp();
                Store.eco.expire(System.currentTimeMillis());
                Store.save();
            }
        });
    }
}
