package dev.communitycore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.communitycore.CommunityCore;
import dev.communitycore.data.DataStore;
import dev.communitycore.data.PlayerData;
import dev.communitycore.data.Rank;
import dev.communitycore.util.Msg;
import dev.communitycore.util.Names;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Map;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class RankCommands {
	private RankCommands() {
	}

	private static final SuggestionProvider<ServerCommandSource> RANKS =
			(ctx, b) -> CommandSource.suggestMatching(CommunityCore.data().ranks.keySet(), b);

	private static final SuggestionProvider<ServerCommandSource> COMMANDS = (ctx, b) -> {
		java.util.List<String> all = new java.util.ArrayList<>(DataStore.ALL_COMMANDS);
		all.add("*");
		return CommandSource.suggestMatching(all, b);
	};

	private static int cmd(CommandContext<ServerCommandSource> ctx, boolean add) {
		Rank r = getRank(ctx);
		if (r == null) return 0;
		String c = StringArgumentType.getString(ctx, "command").toLowerCase();
		if (c.startsWith("/")) c = c.substring(1);
		if (!c.equals("*") && !DataStore.ALL_COMMANDS.contains(c)) {
			ctx.getSource().sendError(Msg.err("Unbekannter Befehl '" + c + "'. Möglich: " + String.join(", ", DataStore.ALL_COMMANDS) + ", *"));
			return 0;
		}
		String cc = c;
		if (add) {
			if (r.commands.contains(c)) {
				ctx.getSource().sendError(Msg.err("Rang " + r.id + " hat /" + c + " schon."));
				return 0;
			}
			r.commands.add(c);
		} else if (!r.commands.remove(c)) {
			ctx.getSource().sendError(Msg.err("Rang " + r.id + " hat /" + c + " gar nicht."));
			return 0;
		}
		CommunityCore.data().saveRanks();
		Msg.resendCommandsAll();
		ctx.getSource().sendFeedback(() -> Msg.ok((add ? "Rang " + r.id + " darf jetzt " : "Rang " + r.id + " darf nicht mehr ")
				+ (cc.equals("*") ? "alle Befehle" : "/" + cc) + " benutzen."), true);
		return 1;
	}

	private static int cmdList(CommandContext<ServerCommandSource> ctx) {
		Rank r = getRank(ctx);
		if (r == null) return 0;
		String list = r.commands.isEmpty() ? "(keine)" : r.allows("*") ? "alle (*)" : "/" + String.join(", /", r.commands);
		ctx.getSource().sendFeedback(() -> Msg.info("Befehle von " + r.id + ": ").append(Msg.hl(list)), false);
		return 1;
	}

	public static void register(CommandDispatcher<ServerCommandSource> d) {
		d.register(literal("rank")
				.then(literal("list").executes(RankCommands::list))
				.then(literal("info")
						.executes(ctx -> info(ctx, ctx.getSource().getPlayerOrThrow()))
						.then(argument("player", EntityArgumentType.player())
								.executes(ctx -> info(ctx, EntityArgumentType.getPlayer(ctx, "player")))))
				.then(literal("set").requires(Msg::isAdmin)
						.then(argument("player", EntityArgumentType.player())
								.then(argument("rank", StringArgumentType.word()).suggests(RANKS)
										.executes(RankCommands::set))))
				.then(literal("create").requires(Msg::isAdmin)
						.then(argument("id", StringArgumentType.word())
								.executes(ctx -> create(ctx, ""))
								.then(argument("prefix", StringArgumentType.greedyString())
										.executes(ctx -> create(ctx, StringArgumentType.getString(ctx, "prefix"))))))
				.then(literal("delete").requires(Msg::isAdmin)
						.then(argument("id", StringArgumentType.word()).suggests(RANKS)
								.executes(RankCommands::delete)))
				.then(literal("prefix").requires(Msg::isAdmin)
						.then(argument("id", StringArgumentType.word()).suggests(RANKS)
								.then(argument("prefix", StringArgumentType.greedyString())
										.executes(RankCommands::prefix))))
				.then(literal("homes").requires(Msg::isAdmin)
						.then(argument("id", StringArgumentType.word()).suggests(RANKS)
								.then(argument("amount", IntegerArgumentType.integer(-1, 1000))
										.executes(RankCommands::homes))))
				.then(literal("priority").requires(Msg::isAdmin)
						.then(argument("id", StringArgumentType.word()).suggests(RANKS)
								.then(argument("value", IntegerArgumentType.integer())
										.executes(RankCommands::priority))))
				.then(literal("chatcolors").requires(Msg::isAdmin)
						.then(argument("id", StringArgumentType.word()).suggests(RANKS)
								.then(argument("allowed", BoolArgumentType.bool())
										.executes(RankCommands::chatColors))))
				.then(literal("cmd").requires(Msg::isAdmin)
						.then(literal("add")
								.then(argument("id", StringArgumentType.word()).suggests(RANKS)
										.then(argument("command", StringArgumentType.word()).suggests(COMMANDS)
												.executes(ctx -> cmd(ctx, true)))))
						.then(literal("remove")
								.then(argument("id", StringArgumentType.word()).suggests(RANKS)
										.then(argument("command", StringArgumentType.word()).suggests(COMMANDS)
												.executes(ctx -> cmd(ctx, false)))))
						.then(literal("list")
								.then(argument("id", StringArgumentType.word()).suggests(RANKS)
										.executes(RankCommands::cmdList))))
				.then(literal("reload").requires(Msg::isAdmin).executes(RankCommands::reload))
		);
	}

	private static Rank getRank(CommandContext<ServerCommandSource> ctx) {
		String id = StringArgumentType.getString(ctx, "id").toLowerCase();
		Rank r = CommunityCore.data().ranks.get(id);
		if (r == null) ctx.getSource().sendError(Msg.err("Rang '" + id + "' gibt es nicht."));
		return r;
	}

	private static int list(CommandContext<ServerCommandSource> ctx) {
		ctx.getSource().sendFeedback(() -> Msg.hl("=== Ränge ==="), false);
		for (Rank r : CommunityCore.data().sortedRanks()) {
			MutableText line = Text.literal(" " + r.id + " ").formatted(Formatting.GRAY)
					.append(Msg.color(r.prefix.isEmpty() ? "&7(kein Prefix)" : r.prefix + "Name"))
					.append(Text.literal("  Homes: " + (r.maxHomes < 0 ? "∞" : r.maxHomes)
							+ "  Prio: " + r.priority + (r.chatColors ? "  Chatfarben" : "")).formatted(Formatting.DARK_GRAY));
			ctx.getSource().sendFeedback(() -> line, false);
		}
		return 1;
	}

	private static int info(CommandContext<ServerCommandSource> ctx, ServerPlayerEntity target) {
		Rank r = CommunityCore.data().rankOf(target.getUuid());
		ctx.getSource().sendFeedback(() -> Text.empty()
				.append(Names.decorated(target))
				.append(Msg.info(" hat den Rang "))
				.append(Msg.hl(r.id))
				.append(Msg.info(CommunityCore.data().isOp(target.getUuid()) ? " (OP)" : ""))
				.append(Msg.info(" (max. Homes: " + (r.maxHomes < 0 ? "unbegrenzt" : r.maxHomes) + ")")), false);
		return 1;
	}

	private static int set(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "player");
		String id = StringArgumentType.getString(ctx, "rank").toLowerCase();
		DataStore data = CommunityCore.data();
		if (!data.ranks.containsKey(id)) {
			ctx.getSource().sendError(Msg.err("Rang '" + id + "' gibt es nicht."));
			return 0;
		}
		PlayerData pd = data.player(target.getUuid());
		pd.rank = id;
		data.savePlayers();
		Names.refreshTab(target);
		Msg.resendCommands(target);
		String name = target.getName().getString();
		ctx.getSource().sendFeedback(() -> Msg.ok(name + " hat jetzt den Rang " + id + "."), true);
		target.sendMessage(Msg.ok("Dein Rang wurde auf ").append(Msg.hl(id)).append(Msg.ok(" gesetzt.")));
		return 1;
	}

	private static int create(CommandContext<ServerCommandSource> ctx, String prefix) {
		String id = StringArgumentType.getString(ctx, "id").toLowerCase();
		DataStore data = CommunityCore.data();
		if (!id.matches("[a-z0-9_]{1,24}")) {
			ctx.getSource().sendError(Msg.err("Rang-ID darf nur a-z, 0-9 und _ enthalten."));
			return 0;
		}
		if (data.ranks.containsKey(id)) {
			ctx.getSource().sendError(Msg.err("Rang '" + id + "' gibt es schon."));
			return 0;
		}
		data.ranks.put(id, new Rank(id, prefix, 1, 1, false, DataStore.PLAYER_COMMANDS));
		data.saveRanks();
		ctx.getSource().sendFeedback(() -> Msg.ok("Rang " + id + " erstellt. Vorschau: ").append(Msg.color(prefix + "Name")), true);
		return 1;
	}

	private static int delete(CommandContext<ServerCommandSource> ctx) {
		Rank r = getRank(ctx);
		if (r == null) return 0;
		DataStore data = CommunityCore.data();
		if (r.id.equals(data.config.defaultRank)) {
			ctx.getSource().sendError(Msg.err("Der Standard-Rang kann nicht gelöscht werden."));
			return 0;
		}
		data.ranks.remove(r.id);
		int moved = 0;
		for (Map.Entry<String, PlayerData> e : data.players.entrySet()) {
			if (r.id.equals(e.getValue().rank)) {
				e.getValue().rank = data.config.defaultRank;
				moved++;
			}
		}
		data.saveRanks();
		data.savePlayers();
		refreshAllTabs();
		Msg.resendCommandsAll();
		int m = moved;
		ctx.getSource().sendFeedback(() -> Msg.ok("Rang " + r.id + " gelöscht. " + m + " Spieler auf " + data.config.defaultRank + " gesetzt."), true);
		return 1;
	}

	private static int prefix(CommandContext<ServerCommandSource> ctx) {
		Rank r = getRank(ctx);
		if (r == null) return 0;
		r.prefix = StringArgumentType.getString(ctx, "prefix");
		if (r.prefix.equals("none") || r.prefix.equals("-")) r.prefix = "";
		CommunityCore.data().saveRanks();
		refreshAllTabs();
		ctx.getSource().sendFeedback(() -> Msg.ok("Prefix von " + r.id + " geändert. Vorschau: ").append(Msg.color(r.prefix + "Name")), true);
		return 1;
	}

	private static int homes(CommandContext<ServerCommandSource> ctx) {
		Rank r = getRank(ctx);
		if (r == null) return 0;
		r.maxHomes = IntegerArgumentType.getInteger(ctx, "amount");
		CommunityCore.data().saveRanks();
		ctx.getSource().sendFeedback(() -> Msg.ok("Rang " + r.id + " darf jetzt " + (r.maxHomes < 0 ? "unbegrenzt viele" : r.maxHomes) + " Homes haben."), true);
		return 1;
	}

	private static int priority(CommandContext<ServerCommandSource> ctx) {
		Rank r = getRank(ctx);
		if (r == null) return 0;
		r.priority = IntegerArgumentType.getInteger(ctx, "value");
		CommunityCore.data().saveRanks();
		ctx.getSource().sendFeedback(() -> Msg.ok("Priorität von " + r.id + " ist jetzt " + r.priority + "."), true);
		return 1;
	}

	private static int chatColors(CommandContext<ServerCommandSource> ctx) {
		Rank r = getRank(ctx);
		if (r == null) return 0;
		r.chatColors = BoolArgumentType.getBool(ctx, "allowed");
		CommunityCore.data().saveRanks();
		ctx.getSource().sendFeedback(() -> Msg.ok("Chatfarben für " + r.id + ": " + (r.chatColors ? "erlaubt" : "verboten")), true);
		return 1;
	}

	private static int reload(CommandContext<ServerCommandSource> ctx) {
		CommunityCore.data().loadConfig();
		refreshAllTabs();
		Msg.resendCommandsAll();
		ctx.getSource().sendFeedback(() -> Msg.ok("Config und Ränge neu geladen."), true);
		return 1;
	}

	static void refreshAllTabs() {
		if (CommunityCore.server() == null) return;
		for (ServerPlayerEntity p : CommunityCore.server().getPlayerManager().getPlayerList()) {
			Names.refreshTab(p);
		}
	}
}
