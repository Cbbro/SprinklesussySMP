package dev.sprinklesmp;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.Optional;

/** A personal sidebar for each player, sent as packets so nothing is saved to the world. */
public final class Sidebar {
    private static final String NAME = "sprinklesmp";

    static void show(ServerPlayer p) {
        Objective o = new Objective(new Scoreboard(), NAME, ObjectiveCriteria.DUMMY,
            Component.literal("Sprinkle SMP").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
            ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
        p.connection.send(new ClientboundSetObjectivePacket(o, 0));
        p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, o));
        update(p);
    }

    static void update(ServerPlayer p) {
        var s = Store.eco.profile(p.getUUID());
        line(p, 4, "$ Money ", compact(s.money), ChatFormatting.GREEN);
        line(p, 3, "\u2605 Shards ", compact(s.shards), ChatFormatting.LIGHT_PURPLE);
        line(p, 2, "\u2694 Kills ", compact(s.kills), ChatFormatting.RED);
        line(p, 1, "\u2620 Deaths ", compact(s.deaths), ChatFormatting.GOLD);
    }

    private static void line(ServerPlayer p, int order, String label, String value, ChatFormatting color) {
        Component text = Component.literal(label).withStyle(color)
            .append(Component.literal(value).withStyle(ChatFormatting.WHITE));
        p.connection.send(new ClientboundSetScorePacket("line" + order, NAME, order, Optional.of(text), Optional.empty()));
    }

    static String compact(long v) {
        if (v >= 1_000_000_000L) return trim(v / 1e9) + "B";
        if (v >= 1_000_000L) return trim(v / 1e6) + "M";
        if (v >= 1_000L) return trim(v / 1e3) + "K";
        return Long.toString(v);
    }

    private static String trim(double d) {
        // Round down so the sidebar never shows more than you have.
        String s = String.format(java.util.Locale.US, "%.1f", Math.floor(d * 10) / 10);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }
}
