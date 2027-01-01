package dev.sprinklesmp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.sprinklesmp.core.Data;
import dev.sprinklesmp.core.Economy;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.*;

/** Loading, saving and item helpers. */
public final class Store {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static MinecraftServer server;
    public static Data data;
    public static Economy eco;

    private static Path file() { return server.getWorldPath(LevelResource.ROOT).resolve("sprinklesmp.json"); }

    static void load(MinecraftServer s) {
        server = s;
        try {
            data = Files.exists(file()) ? GSON.fromJson(Files.readString(file()), Data.class) : new Data();
        } catch (IOException | RuntimeException e) {
            // Never start with empty data over a damaged file: that would wipe everyone.
            throw new IllegalStateException("Could not read " + file(), e);
        }
        eco = new Economy(data);
    }

    static void save() {
        try {
            Path tmp = file().resolveSibling("sprinklesmp.json.tmp");
            Files.writeString(tmp, GSON.toJson(data));
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            SprinkleSmp.LOG.error("Save failed", e);
        }
    }

    public static String encode(ItemStack stack) {
        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        return ItemStack.CODEC.encodeStart(ops, stack).getOrThrow().toString();
    }

    public static ItemStack decode(String json) {
        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        return ItemStack.CODEC.parse(ops, JsonParser.parseString(json)).result().orElse(ItemStack.EMPTY);
    }

    public static String id(Item item) { return BuiltInRegistries.ITEM.getKey(item).toString(); }

    public static Item item(String id) { return BuiltInRegistries.ITEM.getValue(Identifier.parse(id)); }

    /** Unmodified items only, so enchanted or renamed gear is never sold by accident. */
    public static boolean plain(ItemStack s) { return !s.isEmpty() && s.getComponentsPatch().isEmpty(); }

    public static void give(ServerPlayer p, ItemStack stack) {
        p.getInventory().add(stack);
        // Inventory full: leave the rest at their feet.
        if (!stack.isEmpty()) p.level().addFreshEntity(new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), stack.copy()));
    }
}
