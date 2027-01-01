package dev.sprinklesmp;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.sprinklesmp.core.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;
import java.util.function.Consumer;

final class ModCommands {
    private interface Action { void run(ServerPlayer p, CommandContext<CommandSourceStack> c) throws CommandSyntaxException; }

    private static com.mojang.brigadier.Command<CommandSourceStack> run(Action a) {
        return c -> { a.run(c.getSource().getPlayerOrException(), c); return 1; };
    }

    private static LiteralArgumentBuilder<CommandSourceStack> lit(String n) { return Commands.literal(n); }

    private static LiteralArgumentBuilder<CommandSourceStack> simple(String n, Consumer<ServerPlayer> a) {
        return lit(n).executes(run((p, c) -> a.accept(p)));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> word(String n) {
        return Commands.argument(n, StringArgumentType.word());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> player() {
        return word("player").suggests((c, b) -> SharedSuggestionProvider.suggest(
            c.getSource().getServer().getPlayerList().getPlayers().stream().map(x -> x.getName().getString()), b));
    }

    private static String str(CommandContext<CommandSourceStack> c, String n) { return StringArgumentType.getString(c, n); }

    private static void tell(ServerPlayer p, String s) { SprinkleSmp.tell(p, s); }

    /** Finds any player who has joined before, online or not. */
    private static UUID find(ServerPlayer asker, String name) {
        for (var e : Store.data.players.entrySet()) if (e.getValue().name.equalsIgnoreCase(name)) return e.getKey();
        tell(asker, "No player called " + name);
        return null;
    }

    private static void amount(ServerPlayer p, String text, java.util.function.LongConsumer a) {
        long v = Economy.parse(text);
        if (v < 0) tell(p, "Use an amount like 500, 2.5k or 1m.");
        else a.accept(v);
    }

    static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(simple("menu", ModCommands::menu));
        d.register(lit("bal").executes(run((p, c) -> balance(p, p.getUUID())))
            .then(player().executes(run((p, c) -> { UUID t = find(p, str(c, "player")); if (t != null) balance(p, t); }))));
        d.register(lit("pay").then(player().then(word("amount").executes(run((p, c) -> {
            UUID t = find(p, str(c, "player"));
            if (t != null) amount(p, str(c, "amount"), v ->
                tell(p, Store.eco.pay(p.getUUID(), t, v) ? "Paid " + Economy.money(v) : "Payment failed."));
        })))));
        d.register(simple("baltop", p -> top(p, "Richest", x -> x.money)));
        d.register(simple("killtop", p -> top(p, "Most kills", x -> x.kills)));
        d.register(simple("stats", p -> {
            var s = Store.eco.profile(p.getUUID());
            tell(p, "Kills " + s.kills + " | Deaths " + s.deaths + " | Streak " + s.streak + " | Playtime "
                + s.playSeconds / 3600 + "h " + s.playSeconds / 60 % 60 + "m | Bounty " + Economy.money(s.bounty));
        }));
        d.register(simple("daily", p -> tell(p, Store.eco.daily(p.getUUID(), System.currentTimeMillis()) > 0
            ? "Daily reward: $25,000 and 100 shards." : "Come back later (every 20 hours).")));

        d.register(lit("shop").executes(run((p, c) -> Market.shop(p)))
            .then(Commands.argument("text", StringArgumentType.greedyString())
                .executes(run((p, c) -> Market.browse(p, "", str(c, "text"))))));
        d.register(simple("enchants", Enchants::held));
        d.register(simple("shardshop", Market::shardShop));
        d.register(lit("sell").executes(run((p, c) -> Market.sell(p, false)))
            .then(lit("all").executes(run((p, c) -> Market.sell(p, true)))));
        d.register(simple("worth", p -> {
            ItemStack s = p.getMainHandItem();
            Long v = Prices.SELL.get(Store.id(s.getItem()));
            tell(p, v == null || !Store.plain(s) ? "The server won't buy that." : "Worth " + Economy.money(v * s.getCount()));
        }));
        d.register(lit("ah").executes(run((p, c) -> Market.auction(p, "")))
            .then(lit("sell").then(word("price").executes(run((p, c) ->
                amount(p, str(c, "price"), v -> Market.auctionSell(p, v))))))
            .then(lit("search").then(word("text").executes(run((p, c) -> Market.auction(p, str(c, "text")))))));
        d.register(lit("orders").executes(run((p, c) -> Market.orders(p)))
            .then(lit("create").then(Commands.argument("amount", IntegerArgumentType.integer(1, 100000))
                .then(word("priceEach").executes(run((p, c) -> amount(p, str(c, "priceEach"),
                    v -> Market.createOrder(p, IntegerArgumentType.getInteger(c, "amount"), v))))))));
        d.register(simple("claim", Market::claim));

        d.register(lit("bounty").executes(run((p, c) -> top(p, "Bounties", x -> x.bounty)))
            .then(player().then(word("amount").executes(run((p, c) -> {
                UUID t = find(p, str(c, "player"));
                if (t != null) amount(p, str(c, "amount"), v -> {
                    if (Store.eco.placeBounty(p.getUUID(), t, v))
                        SprinkleSmp.broadcast(p.getName().getString() + " put " + Economy.money(v) + " on " + Store.eco.profile(t).name);
                    else tell(p, "Need at least $100, and not on yourself.");
                });
            })))));

        homes(d);
        travel(d);
        teams(d);

        d.register(lit("setspawn").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .executes(run((p, c) -> { Store.data.spawn = Teleports.here(p); tell(p, "Spawn set."); })));
    }

    private static void balance(ServerPlayer p, UUID id) {
        var s = Store.eco.profile(id);
        tell(p, s.name + ": " + Economy.money(s.money) + " | " + s.shards + " shards");
    }

    private static void top(ServerPlayer p, String title, java.util.function.ToLongFunction<Data.Profile> f) {
        tell(p, "== " + title + " ==");
        Store.data.players.values().stream().filter(x -> f.applyAsLong(x) > 0)
            .sorted(Comparator.comparingLong(f).reversed()).limit(10)
            .forEach(x -> tell(p, x.name + ": " + String.format("%,d", f.applyAsLong(x))));
    }

    private static void menu(ServerPlayer p) {
        List<Menu.Button> b = new ArrayList<>();
        b.add(Menu.button(new ItemStack(Items.EMERALD), "Shop", () -> Market.shop(p)));
        b.add(Menu.button(new ItemStack(Items.AMETHYST_SHARD), "Spawner Shop", () -> Market.shardShop(p)));
        b.add(Menu.button(new ItemStack(Items.ENCHANTED_BOOK), "Enchant held item", () -> Enchants.held(p)));
        b.add(Menu.button(new ItemStack(Items.GOLD_INGOT), "Auction House", () -> Market.auction(p, "")));
        b.add(Menu.button(new ItemStack(Items.WRITABLE_BOOK), "Orders", () -> Market.orders(p)));
        b.add(Menu.button(new ItemStack(Items.CHEST), "Claims", () -> Market.claim(p)));
        b.add(Menu.button(new ItemStack(Items.OAK_DOOR), "Homes", () -> homeMenu(p)));
        b.add(Menu.button(new ItemStack(Items.ENDER_PEARL), "Random teleport", () -> Teleports.rtp(p)));
        Menu.open(p, "Sprinkle SMP", b, 0);
    }

    private static void homeMenu(ServerPlayer p) {
        var homes = Store.eco.profile(p.getUUID()).homes;
        List<Menu.Button> b = new ArrayList<>();
        homes.forEach((n, loc) -> b.add(Menu.button(new ItemStack(Items.OAK_DOOR), n,
            () -> Teleports.start(p, () -> homes.get(n)))));
        if (b.isEmpty()) tell(p, "No homes yet. Use /sethome <name>.");
        else Menu.open(p, "Homes", b, 0);
    }

    private static void setHome(ServerPlayer p, String n) {
        var homes = Store.eco.profile(p.getUUID()).homes;
        if (homes.size() >= 5 && !homes.containsKey(n)) { tell(p, "You have 5 homes already."); return; }
        homes.put(n, Teleports.here(p));
        tell(p, "Home '" + n + "' set.");
    }

    private static void homes(CommandDispatcher<CommandSourceStack> d) {
        d.register(lit("sethome").executes(run((p, c) -> setHome(p, "home")))
            .then(word("name").executes(run((p, c) -> setHome(p, str(c, "name"))))));
        d.register(lit("home").executes(run((p, c) -> homeMenu(p))).then(word("name").executes(run((p, c) -> {
            var homes = Store.eco.profile(p.getUUID()).homes;
            String n = str(c, "name");
            if (!homes.containsKey(n)) tell(p, "No home called " + n);
            else Teleports.start(p, () -> homes.get(n));
        }))));
        d.register(simple("homes", ModCommands::homeMenu));
        d.register(lit("delhome").then(word("name").executes(run((p, c) -> tell(p,
            Store.eco.profile(p.getUUID()).homes.remove(str(c, "name")) != null ? "Home deleted." : "No such home.")))));
    }

    private static void travel(CommandDispatcher<CommandSourceStack> d) {
        d.register(simple("rtp", Teleports::rtp));
        d.register(simple("spawn", p -> {
            if (Store.data.spawn == null) tell(p, "An admin needs to run /setspawn.");
            else Teleports.start(p, () -> Store.data.spawn);
        }));
        d.register(simple("back", p -> {
            var loc = Teleports.back.get(p.getUUID());
            if (loc == null) tell(p, "Nowhere to go back to.");
            else Teleports.start(p, () -> loc);
        }));
        for (boolean here : new boolean[] {false, true}) {
            d.register(lit(here ? "tpahere" : "tpa").then(player().executes(run((p, c) -> {
                ServerPlayer t = Store.server.getPlayerList().getPlayer(str(c, "player"));
                if (t == null || t == p) { tell(p, "That player isn't available."); return; }
                Teleports.requests.put(t.getUUID(), new Teleports.Request(p.getUUID(), here, System.currentTimeMillis() + 60_000));
                tell(t, p.getName().getString() + (here ? " wants you to come to them." : " wants to come to you.") + " /tpaccept or /tpdeny");
                tell(p, "Request sent.");
            }))));
        }
        d.register(simple("tpaccept", p -> {
            var r = Teleports.requests.remove(p.getUUID());
            ServerPlayer from = r == null ? null : Store.server.getPlayerList().getPlayer(r.from());
            if (from == null || r.expires() < System.currentTimeMillis()) { tell(p, "No active request."); return; }
            ServerPlayer mover = r.here() ? p : from;
            UUID target = r.here() ? from.getUUID() : p.getUUID();
            Teleports.start(mover, () -> {
                ServerPlayer t = Store.server.getPlayerList().getPlayer(target);
                return t == null ? null : Teleports.here(t);
            });
        }));
        d.register(simple("tpdeny", p -> { Teleports.requests.remove(p.getUUID()); tell(p, "Denied."); }));
    }

    private static final Map<UUID, String> invites = new HashMap<>();

    private static void teams(CommandDispatcher<CommandSourceStack> d) {
        d.register(lit("team")
            .then(lit("create").then(word("name").executes(run((p, c) -> {
                String n = str(c, "name");
                var me = Store.eco.profile(p.getUUID());
                if (me.team != null || Store.data.teams.containsKey(n) || n.length() > 16) { tell(p, "Can't create that team."); return; }
                var t = new Data.Team();
                t.owner = p.getUUID();
                t.members.add(p.getUUID());
                Store.data.teams.put(n, t);
                me.team = n;
                tell(p, "Team created.");
            }))))
            .then(lit("invite").then(player().executes(run((p, c) -> {
                var t = team(p);
                ServerPlayer other = Store.server.getPlayerList().getPlayer(str(c, "player"));
                if (t == null || !t.owner.equals(p.getUUID()) || other == null) { tell(p, "Only the owner can invite online players."); return; }
                invites.put(other.getUUID(), Store.eco.profile(p.getUUID()).team);
                tell(other, "You were invited to a team. /team join");
                tell(p, "Invite sent.");
            }))))
            .then(lit("join").executes(run((p, c) -> {
                String n = invites.remove(p.getUUID());
                var me = Store.eco.profile(p.getUUID());
                var t = n == null ? null : Store.data.teams.get(n);
                if (t == null || me.team != null) { tell(p, "No invite, or you're already in a team."); return; }
                t.members.add(p.getUUID());
                me.team = n;
                tell(p, "Joined " + n);
            })))
            .then(lit("leave").executes(run((p, c) -> {
                var t = team(p);
                if (t == null) { tell(p, "You're not in a team."); return; }
                var me = Store.eco.profile(p.getUUID());
                if (t.owner.equals(p.getUUID())) {
                    t.members.forEach(m -> Store.eco.profile(m).team = null);
                    Store.data.teams.values().remove(t);
                    tell(p, "Team disbanded.");
                } else {
                    t.members.remove(p.getUUID());
                    me.team = null;
                    tell(p, "You left.");
                }
            })))
            .then(lit("sethome").executes(run((p, c) -> {
                var t = team(p);
                if (t == null || !t.owner.equals(p.getUUID())) { tell(p, "Only the team owner can do that."); return; }
                t.home = Teleports.here(p);
                tell(p, "Team home set.");
            })))
            .then(lit("home").executes(run((p, c) -> {
                var t = team(p);
                if (t == null || t.home == null) tell(p, "No team home.");
                else Teleports.start(p, () -> t.home);
            })))
            .then(lit("pvp").executes(run((p, c) -> {
                var t = team(p);
                if (t == null || !t.owner.equals(p.getUUID())) { tell(p, "Only the team owner can do that."); return; }
                t.friendlyFire = !t.friendlyFire;
                tell(p, "Friendly fire " + (t.friendlyFire ? "on" : "off"));
            })))
            .then(lit("chat").then(Commands.argument("message", StringArgumentType.greedyString()).executes(run((p, c) -> {
                var t = team(p);
                if (t == null) { tell(p, "You're not in a team."); return; }
                for (UUID m : t.members) {
                    ServerPlayer o = Store.server.getPlayerList().getPlayer(m);
                    if (o != null) tell(o, "[Team] " + p.getName().getString() + ": " + str(c, "message"));
                }
            })))));
    }

    private static Data.Team team(ServerPlayer p) {
        String n = Store.eco.profile(p.getUUID()).team;
        return n == null ? null : Store.data.teams.get(n);
    }
}
