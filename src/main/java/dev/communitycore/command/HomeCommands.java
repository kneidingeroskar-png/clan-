package dev.communitycore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.communitycore.CommunityCore;
import dev.communitycore.data.DataStore;
import dev.communitycore.data.Location;
import dev.communitycore.data.PlayerData;
import dev.communitycore.data.Rank;
import dev.communitycore.gui.HomeMenus;
import dev.communitycore.util.Msg;
import dev.communitycore.util.Teleports;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;
import java.util.Map;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class HomeCommands {
	private HomeCommands() {
	}

	private static final String DEFAULT = "home";
	private static final java.util.Set<String> RESERVED = java.util.Set.of("add", "delete", "menu");

	private static final SuggestionProvider<ServerCommandSource> HOMES = (ctx, b) -> {
		ServerPlayerEntity p = ctx.getSource().getPlayer();
		if (p == null) return b.buildFuture();
		return CommandSource.suggestMatching(CommunityCore.data().player(p.getUuid()).homes.keySet(), b);
	};

	public static void register(CommandDispatcher<ServerCommandSource> d) {
		d.register(literal("sethome").requires(src -> Msg.can(src, "sethome"))
				.executes(ctx -> set(ctx, DEFAULT))
				.then(argument("name", StringArgumentType.word())
						.executes(ctx -> set(ctx, StringArgumentType.getString(ctx, "name")))));
		d.register(literal("home").requires(src -> Msg.can(src, "home"))
				.executes(ctx -> {
					HomeMenus.openPersonal(ctx.getSource().getPlayerOrThrow());
					return 1;
				})
				.then(literal("add").requires(src -> Msg.can(src, "sethome"))
						.then(argument("name", StringArgumentType.word())
								.executes(ctx -> set(ctx, StringArgumentType.getString(ctx, "name")))))
				.then(literal("delete").requires(src -> Msg.can(src, "delhome"))
						.then(argument("name", StringArgumentType.word()).suggests(HOMES)
								.executes(ctx -> del(ctx, StringArgumentType.getString(ctx, "name")))))
				.then(literal("menu").executes(ctx -> {
					HomeMenus.openPersonal(ctx.getSource().getPlayerOrThrow());
					return 1;
				}))
				.then(argument("name", StringArgumentType.word()).suggests(HOMES)
						.executes(ctx -> home(ctx, StringArgumentType.getString(ctx, "name")))));
		d.register(literal("delhome").requires(src -> Msg.can(src, "delhome"))
				.then(argument("name", StringArgumentType.word()).suggests(HOMES)
						.executes(ctx -> del(ctx, StringArgumentType.getString(ctx, "name")))));
		d.register(literal("homes").requires(src -> Msg.can(src, "homes")).executes(HomeCommands::list));
	}

	private static int set(CommandContext<ServerCommandSource> ctx, String name) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		name = name.toLowerCase();
		if (!name.matches("[a-z0-9_\\-]{1,24}")) {
			p.sendMessage(Msg.err("Ungültiger Name. Erlaubt: a-z, 0-9, _ und - (max. 24 Zeichen)."));
			return 0;
		}
		if (RESERVED.contains(name)) {
			p.sendMessage(Msg.err("Der Name '" + name + "' ist reserviert, nimm einen anderen."));
			return 0;
		}
		DataStore data = CommunityCore.data();
		PlayerData pd = data.player(p.getUuid());
		Rank rank = data.rankOf(p.getUuid());
		int max = rank == null ? 1 : rank.maxHomes;
		if (!pd.homes.containsKey(name) && max >= 0 && pd.homes.size() >= max && !CommunityCore.data().isOp(p.getUuid())) {
			p.sendMessage(Msg.err("Du hast schon " + pd.homes.size() + "/" + max + " Homes. Lösche eins mit /delhome <name>."));
			return 0;
		}
		boolean overwrite = pd.homes.containsKey(name);
		Location loc = Location.of(p);
		pd.homes.put(name, loc);
		data.savePlayers();
		p.sendMessage(Msg.ok(overwrite ? "Home " : "Neues Home ").append(Msg.hl(name))
				.append(Msg.ok(overwrite ? " überschrieben: " : " gesetzt: ")).append(Text.literal(loc.pretty()).formatted(Formatting.GRAY)));
		return 1;
	}

	private static int home(CommandContext<ServerCommandSource> ctx, String name) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Map<String, Location> homes = CommunityCore.data().player(p.getUuid()).homes;
		if (homes.isEmpty()) {
			p.sendMessage(Msg.err("Du hast noch kein Home. Setze eins mit /sethome [name]."));
			return 0;
		}
		if (name == null) {
			// Ohne Namen: "home", oder das einzige vorhandene Home
			name = homes.containsKey(DEFAULT) ? DEFAULT : (homes.size() == 1 ? homes.keySet().iterator().next() : null);
			if (name == null) {
				return list(ctx);
			}
		}
		name = name.toLowerCase();
		Location loc = homes.get(name);
		if (loc == null) {
			p.sendMessage(Msg.err("Home '" + name + "' gibt es nicht."));
			return 0;
		}
		Teleports.start(p, () -> loc, "Home " + name);
		return 1;
	}

	private static int del(CommandContext<ServerCommandSource> ctx, String name) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		PlayerData pd = CommunityCore.data().player(p.getUuid());
		if (pd.homes.remove(name.toLowerCase()) == null) {
			p.sendMessage(Msg.err("Home '" + name + "' gibt es nicht."));
			return 0;
		}
		CommunityCore.data().savePlayers();
		p.sendMessage(Msg.ok("Home ").append(Msg.hl(name.toLowerCase())).append(Msg.ok(" gelöscht.")));
		return 1;
	}

	private static int list(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		DataStore data = CommunityCore.data();
		Map<String, Location> homes = data.player(p.getUuid()).homes;
		Rank rank = data.rankOf(p.getUuid());
		String max = rank == null || rank.maxHomes < 0 ? "∞" : String.valueOf(rank.maxHomes);
		if (homes.isEmpty()) {
			p.sendMessage(Msg.info("Du hast keine Homes (0/" + max + "). Setze eins mit /sethome [name]."));
			return 1;
		}
		MutableText line = Msg.hl("Deine Homes (" + homes.size() + "/" + max + "): ");
		List<String> names = List.copyOf(homes.keySet());
		for (int i = 0; i < names.size(); i++) {
			String n = names.get(i);
			if (i > 0) line.append(Text.literal(", ").formatted(Formatting.GRAY));
			line.append(Msg.button(n, Formatting.AQUA, "/home " + n, homes.get(n).pretty() + "\nKlicken zum Teleportieren"));
		}
		p.sendMessage(line);
		return 1;
	}
}
