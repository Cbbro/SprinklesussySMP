package dev.sprinklesmp;

import dev.sprinklesmp.core.Data;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;
import java.util.function.Supplier;

/** Warmups, combat tag, TPA requests, /back and random teleport. */
public final class Teleports {
    private record Pending(Supplier<Data.Loc> to, Data.Loc start, long at, float health) {}
    public record Request(UUID from, boolean here, long expires) {}

    private static final Map<UUID, Pending> pending = new HashMap<>();
    public static final Map<UUID, Request> requests = new HashMap<>();
    public static final Map<UUID, Long> combat = new HashMap<>();
    public static final Map<UUID, Data.Loc> back = new HashMap<>();
    private static final Map<UUID, Long> rtpCooldown = new HashMap<>();

    public static Data.Loc here(ServerPlayer p) {
        return new Data.Loc(p.level().dimension().identifier().toString(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
    }

    public static boolean tagged(ServerPlayer p) {
        return combat.getOrDefault(p.getUUID(), 0L) > System.currentTimeMillis();
    }

    public static void start(ServerPlayer p, Supplier<Data.Loc> to) {
        if (tagged(p)) { SprinkleSmp.tell(p, "You are in combat."); return; }
        pending.put(p.getUUID(), new Pending(to, here(p), System.currentTimeMillis() + 3000, p.getHealth()));
        SprinkleSmp.tell(p, "Teleporting in 3 seconds. Don't move.");
    }

    static void tick() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Pending>> it = pending.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            ServerPlayer p = Store.server.getPlayerList().getPlayer(e.getKey());
            Pending t = e.getValue();
            if (p == null || !p.isAlive()) { it.remove(); continue; }
            Data.Loc s = t.start();
            if (tagged(p) || p.getHealth() < t.health() || p.distanceToSqr(s.x(), s.y(), s.z()) > 0.5) {
                it.remove();
                SprinkleSmp.tell(p, "Teleport cancelled.");
            } else if (now >= t.at()) {
                it.remove();
                Data.Loc target = t.to().get();
                if (target == null) SprinkleSmp.tell(p, "That destination is gone.");
                else move(p, target);
            }
        }
    }

    private static void move(ServerPlayer p, Data.Loc to) {
        for (ServerLevel level : Store.server.getAllLevels()) {
            if (!level.dimension().identifier().toString().equals(to.dim())) continue;
            back.put(p.getUUID(), here(p));
            p.teleportTo(level, to.x(), to.y(), to.z(), Set.of(), to.yaw(), to.pitch(), true);
            return;
        }
        SprinkleSmp.tell(p, "That world doesn't exist.");
    }

    public static void rtp(ServerPlayer p) {
        long now = System.currentTimeMillis();
        if (rtpCooldown.getOrDefault(p.getUUID(), 0L) > now) { SprinkleSmp.tell(p, "RTP is cooling down (30s)."); return; }
        ServerLevel level = Store.server.overworld();
        var random = level.getRandom();
        for (int tries = 0; tries < 8; tries++) {
            int x = random.nextInt(10001) - 5000, z = random.nextInt(10001) - 5000;
            level.getChunk(x >> 4, z >> 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos ground = new BlockPos(x, y - 1, z);
            if (!level.getWorldBorder().isWithinBounds(ground) || !level.getBlockState(ground).getFluidState().isEmpty()) continue;
            rtpCooldown.put(p.getUUID(), now + 30_000);
            Data.Loc loc = new Data.Loc(level.dimension().identifier().toString(), x + 0.5, y, z + 0.5, p.getYRot(), 0);
            start(p, () -> loc);
            return;
        }
        SprinkleSmp.tell(p, "No safe spot found, try again.");
    }
}
