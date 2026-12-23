package dev.communitycore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.communitycore.CommunityCore;
import dev.communitycore.data.Clan;
import dev.communitycore.data.Clan.Role;
import dev.communitycore.data.Config;
import dev.communitycore.data.DataStore;
import dev.communitycore.data.Location;
import dev.communitycore.data.PlayerData;
import dev.communitycore.gui.HomeMenus;
import dev.communitycore.util.Msg;
import dev.communitycore.util.Names;
import dev.communitycore.util.Teleports;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class ClanCommands {
	private ClanCommands() {
	}

	private static final long INVITE_MS = 5 * 60 * 1000L;
	/** Eingeladener -> (Clan-Key -> Zeitpunkt) */
	private static final Map<UUID, Map<String, Long>> INVITES = new HashMap<>();
	private static final Set<UUID> CLAN_CHAT = new HashSet<>();

	private static final SuggestionProvider<ServerCommandSource> CLANS =
			(ctx, b) -> CommandSource.suggestMatching(CommunityCore.data().clans.values().stream().map(c -> c.name), b);

	private static final SuggestionProvider<ServerCommandSource> MY_MEMBERS = (ctx, b) -> {
		ServerPlayerEntity p = ctx.getSource().getPlayer();
		if (p == null) return b.buildFuture();
		Clan c = CommunityCore.data().clanOf(p.getUuid());
		if (c == null) return b.buildFuture();
		return CommandSource.suggestMatching(c.members.keySet().stream().map(CommunityCore.data()::nameOf), b);
	};

	private static final SuggestionProvider<ServerCommandSource> INVITED_CLANS = (ctx, b) -> {
		ServerPlayerEntity p = ctx.getSource().getPlayer();
		if (p == null) return b.buildFuture();
		Map<String, Long> inv = INVITES.getOrDefault(p.getUuid(), Map.of());
		List<String> names = new ArrayList<>();
		for (String key : inv.keySet()) {
			Clan c = CommunityCore.data().clans.get(key);
			if (c != null) names.add(c.name);
		}
		return CommandSource.suggestMatching(names, b);
	};

	private static final SuggestionProvider<ServerCommandSource> CLAN_HOMES = (ctx, b) -> {
		ServerPlayerEntity p = ctx.getSource().getPlayer();
		if (p == null) return b.buildFuture();
		Clan c = CommunityCore.data().clanOf(p.getUuid());
		if (c == null) return b.buildFuture();
		return CommandSource.suggestMatching(c.homes.keySet(), b);
	};

	private static final SuggestionProvider<ServerCommandSource> COLORS =
			(ctx, b) -> CommandSource.suggestMatching(Formatting.getNames(true, false), b);

	public static void register(CommandDispatcher<ServerCommandSource> d) {
		d.register(literal("clan").requires(src -> Msg.can(src, "clan"))
				.executes(ClanCommands::help)
				.then(literal("help").executes(ClanCommands::help))
				.then(literal("create")
						.then(argument("name", StringArgumentType.word())
								.then(argument("tag", StringArgumentType.word())
										.executes(ClanCommands::create))))
				.then(literal("disband")
						.executes(ctx -> disband(ctx, false))
						.then(literal("confirm").executes(ctx -> disband(ctx, true))))
				.then(literal("invite")
						.then(argument("player", EntityArgumentType.player())
								.executes(ClanCommands::invite)))
				.then(literal("join")
						.then(argument("name", StringArgumentType.word()).suggests(INVITED_CLANS)
								.executes(ClanCommands::join)))
				.then(literal("leave").executes(ClanCommands::leave))
				.then(literal("kick")
						.then(argument("member", StringArgumentType.word()).suggests(MY_MEMBERS)
								.executes(ClanCommands::kick)))
				.then(literal("promote")
						.then(argument("member", StringArgumentType.word()).suggests(MY_MEMBERS)
								.executes(ctx -> changeRole(ctx, true))))
				.then(literal("demote")
						.then(argument("member", StringArgumentType.word()).suggests(MY_MEMBERS)
								.executes(ctx -> changeRole(ctx, false))))
				.then(literal("transfer")
						.then(argument("member", StringArgumentType.word()).suggests(MY_MEMBERS)
								.executes(ClanCommands::transfer)))
				.then(literal("info")
						.executes(ctx -> info(ctx, null))
						.then(argument("name", StringArgumentType.word()).suggests(CLANS)
								.executes(ctx -> info(ctx, StringArgumentType.getString(ctx, "name")))))
				.then(literal("list").executes(ClanCommands::list))
				.then(literal("sethome")
						.executes(ctx -> setHome(ctx, "home"))
						.then(argument("name", StringArgumentType.word())
								.executes(ctx -> setHome(ctx, StringArgumentType.getString(ctx, "name")))))
				.then(literal("home")
						.executes(ctx -> {
							HomeMenus.openClan(ctx.getSource().getPlayerOrThrow());
							return 1;
						})
						.then(argument("name", StringArgumentType.word()).suggests(CLAN_HOMES)
								.executes(ctx -> home(ctx, StringArgumentType.getString(ctx, "name")))))
				.then(literal("homes").executes(ctx -> {
					HomeMenus.openClan(ctx.getSource().getPlayerOrThrow());
					return 1;
				}))
				.then(literal("delhome")
						.then(argument("name", StringArgumentType.word()).suggests(CLAN_HOMES)
								.executes(ClanCommands::delHome)))
				.then(literal("pvp").executes(ClanCommands::togglePvp))
				.then(literal("color")
						.then(argument("color", StringArgumentType.word()).suggests(COLORS)
								.executes(ClanCommands::color)))
				.then(literal("tag")
						.then(argument("tag", StringArgumentType.word())
								.executes(ClanCommands::setTag)))
				.then(literal("chat")
						.executes(ClanCommands::toggleChat)
						.then(argument("message", StringArgumentType.greedyString())
								.executes(ctx -> chat(ctx, StringArgumentType.getString(ctx, "message")))))
				.then(literal("admin").requires(Msg::isAdmin)
						.then(literal("disband")
								.then(argument("name", StringArgumentType.word()).suggests(CLANS)
										.executes(ClanCommands::adminDisband)))
						.then(literal("maxhomes")
								.executes(ctx -> {
									int m = data().config.clanMaxHomes;
									ctx.getSource().sendFeedback(() -> Msg.info("Jeder Clan darf " + (m < 0 ? "unbegrenzt viele" : m) + " Clan-Homes haben."), false);
									return 1;
								})
								.then(argument("amount", IntegerArgumentType.integer(-1, 100))
										.executes(ClanCommands::adminMaxHomes))))
		);
		d.register(literal("cc").requires(src -> Msg.can(src, "cc"))
				.executes(ClanCommands::toggleChat)
				.then(argument("message", StringArgumentType.greedyString())
						.executes(ctx -> chat(ctx, StringArgumentType.getString(ctx, "message")))));
	}

	// ------------------------------------------------------------------ Hilfen

	private static DataStore data() {
		return CommunityCore.data();
	}

	private static Clan requireClan(ServerPlayerEntity p) {
		Clan c = data().clanOf(p.getUuid());
		if (c == null) p.sendMessage(Msg.err("Du bist in keinem Clan. Erstelle einen mit /clan create <name> <tag>."));
		return c;
	}

	private static boolean requireRole(ServerPlayerEntity p, Clan c, Role role) {
		if (c.isAtLeast(p.getUuid(), role)) return true;
		p.sendMessage(Msg.err("Dafür musst du mindestens " + role.german() + " sein."));
		return false;
	}

	private static String findMember(Clan c, String name) {
		for (String uuid : c.members.keySet()) {
			if (data().nameOf(uuid).equalsIgnoreCase(name)) return uuid;
		}
		return null;
	}

	private static MutableText clanPrefix(Clan c) {
		return Names.clanTag(c).append(Text.literal(" "));
	}

	/** Nachricht an alle Online-Mitglieder des Clans. */
	public static void broadcast(Clan c, Text text) {
		MinecraftServer server = CommunityCore.server();
		if (server == null) return;
		for (String uuid : c.members.keySet()) {
			ServerPlayerEntity m = server.getPlayerManager().getPlayer(UUID.fromString(uuid));
			if (m != null) m.sendMessage(clanPrefix(c).append(text));
		}
	}

	private static void refreshMembers(Clan c) {
		for (String uuid : c.members.keySet()) Names.refreshTab(UUID.fromString(uuid));
	}

	private static boolean validName(ServerPlayerEntity p, String name) {
		Config cfg = data().config;
		if (!name.matches("[A-Za-z0-9_]{" + cfg.clanNameMinLength + "," + cfg.clanNameMaxLength + "}")) {
			p.sendMessage(Msg.err("Clan-Name: " + cfg.clanNameMinLength + "-" + cfg.clanNameMaxLength + " Zeichen, nur A-Z, 0-9 und _."));
			return false;
		}
		return true;
	}

	private static boolean validTag(ServerPlayerEntity p, String tag) {
		Config cfg = data().config;
		if (!tag.matches("[A-Za-z0-9]{" + cfg.clanTagMinLength + "," + cfg.clanTagMaxLength + "}")) {
			p.sendMessage(Msg.err("Clan-Tag: " + cfg.clanTagMinLength + "-" + cfg.clanTagMaxLength + " Zeichen, nur A-Z und 0-9."));
			return false;
		}
		for (Clan other : data().clans.values()) {
			if (other.tag.equalsIgnoreCase(tag)) {
				p.sendMessage(Msg.err("Der Tag [" + tag + "] wird schon von " + other.name + " benutzt."));
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ Befehle

	private static int help(CommandContext<ServerCommandSource> ctx) {
		String[][] cmds = {
				{"/clan create <name> <tag>", "Clan gründen"},
				{"/clan invite <spieler>", "Spieler einladen (Offizier+)"},
				{"/clan join <name>", "Einladung annehmen"},
				{"/clan leave", "Clan verlassen"},
				{"/clan info [name]", "Infos zu einem Clan"},
				{"/clan list", "Alle Clans"},
				{"/clan kick <mitglied>", "Mitglied rauswerfen (Offizier+)"},
				{"/clan promote|demote <mitglied>", "Rolle ändern (Anführer)"},
				{"/clan transfer <mitglied>", "Anführung übergeben"},
				{"/clan home [name]", "Clan-Home-Menü / direkt teleportieren"},
				{"/clan sethome [name]", "Clan-Home setzen (Offizier+)"},
				{"/clan delhome <name>", "Clan-Home löschen (Offizier+)"},
				{"/clan pvp", "Friendly Fire an/aus (Anführer)"},
				{"/clan color <farbe> | tag <tag>", "Aussehen ändern (Anführer)"},
				{"/cc [nachricht]", "Clan-Chat (ohne Text: Modus umschalten)"},
				{"/clan disband", "Clan auflösen (Anführer)"},
		};
		ctx.getSource().sendFeedback(() -> Msg.hl("=== Clan-Befehle ==="), false);
		for (String[] c : cmds) {
			ctx.getSource().sendFeedback(() -> Msg.suggest(c[0], Formatting.AQUA, c[0].split(" <| \\[|\\|")[0].trim() + " ")
					.append(Text.literal(" - " + c[1]).formatted(Formatting.GRAY)), false);
		}
		return 1;
	}

	private static int create(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		String name = StringArgumentType.getString(ctx, "name");
		String tag = StringArgumentType.getString(ctx, "tag").toUpperCase();
		if (data().clanOf(p.getUuid()) != null) {
			p.sendMessage(Msg.err("Du bist schon in einem Clan."));
			return 0;
		}
		if (!validName(p, name) || !validTag(p, tag)) return 0;
		if (data().clanByName(name) != null) {
			p.sendMessage(Msg.err("Einen Clan mit diesem Namen gibt es schon."));
			return 0;
		}
		Clan c = new Clan();
		c.name = name;
		c.tag = tag;
		c.owner = p.getUuidAsString();
		c.members.put(p.getUuidAsString(), Role.OWNER);
		data().clans.put(c.key(), c);
		data().player(p.getUuid()).clan = c.key();
		data().saveClans();
		data().savePlayers();
		Names.refreshTab(p);
		CommunityCore.server().getPlayerManager().broadcast(
				Msg.hl(p.getName().getString()).append(Msg.info(" hat den Clan ")).append(Names.clanTag(c))
						.append(Msg.hl(" " + c.name)).append(Msg.info(" gegründet!")), false);
		return 1;
	}

	private static void removeClan(Clan c) {
		for (String uuid : c.members.keySet()) {
			PlayerData pd = data().players.get(uuid);
			if (pd != null) pd.clan = null;
		}
		data().clans.remove(c.key());
		INVITES.values().forEach(m -> m.remove(c.key()));
		data().saveClans();
		data().savePlayers();
		refreshMembers(c);
	}

	private static int disband(CommandContext<ServerCommandSource> ctx, boolean confirmed) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OWNER)) return 0;
		if (!confirmed) {
			p.sendMessage(Msg.err("Willst du " + c.name + " wirklich auflösen? Das kann nicht rückgängig gemacht werden. ")
					.append(Msg.button("[Ja, auflösen]", Formatting.DARK_RED, "/clan disband confirm", "Clan endgültig auflösen")));
			return 1;
		}
		broadcast(c, Msg.err("Der Clan wurde vom Anführer aufgelöst."));
		removeClan(c);
		return 1;
	}

	private static int adminDisband(CommandContext<ServerCommandSource> ctx) {
		Clan c = data().clanByName(StringArgumentType.getString(ctx, "name"));
		if (c == null) {
			ctx.getSource().sendError(Msg.err("Diesen Clan gibt es nicht."));
			return 0;
		}
		broadcast(c, Msg.err("Der Clan wurde von einem Admin aufgelöst."));
		removeClan(c);
		ctx.getSource().sendFeedback(() -> Msg.ok("Clan " + c.name + " aufgelöst."), true);
		return 1;
	}

	private static int invite(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "player");
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OFFICER)) return 0;
		if (data().clanOf(target.getUuid()) != null) {
			p.sendMessage(Msg.err(target.getName().getString() + " ist schon in einem Clan."));
			return 0;
		}
		if (c.members.size() >= data().config.clanMaxMembers) {
			p.sendMessage(Msg.err("Dein Clan ist voll (" + data().config.clanMaxMembers + " Mitglieder)."));
			return 0;
		}
		INVITES.computeIfAbsent(target.getUuid(), k -> new HashMap<>()).put(c.key(), System.currentTimeMillis());
		broadcast(c, Msg.hl(p.getName().getString()).append(Msg.info(" hat ")).append(Msg.hl(target.getName().getString()))
				.append(Msg.info(" eingeladen.")));
		target.sendMessage(Msg.info("Du wurdest in den Clan ").append(Names.clanTag(c)).append(Msg.hl(" " + c.name))
				.append(Msg.info(" eingeladen. ")).append(Msg.button("[Beitreten]", Formatting.GREEN, "/clan join " + c.name, "Clan beitreten")));
		return 1;
	}

	private static int join(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		String name = StringArgumentType.getString(ctx, "name");
		if (data().clanOf(p.getUuid()) != null) {
			p.sendMessage(Msg.err("Du bist schon in einem Clan. Verlasse ihn zuerst mit /clan leave."));
			return 0;
		}
		Clan c = data().clanByName(name);
		Map<String, Long> inv = INVITES.get(p.getUuid());
		Long when = (c == null || inv == null) ? null : inv.get(c.key());
		if (c == null || when == null || System.currentTimeMillis() - when > INVITE_MS) {
			p.sendMessage(Msg.err("Du hast keine (gültige) Einladung von diesem Clan."));
			return 0;
		}
		if (c.members.size() >= data().config.clanMaxMembers) {
			p.sendMessage(Msg.err("Der Clan ist voll."));
			return 0;
		}
		INVITES.remove(p.getUuid());
		c.members.put(p.getUuidAsString(), Role.MEMBER);
		data().player(p.getUuid()).clan = c.key();
		data().saveClans();
		data().savePlayers();
		Names.refreshTab(p);
		broadcast(c, Msg.hl(p.getName().getString()).append(Msg.ok(" ist dem Clan beigetreten!")));
		return 1;
	}

	private static int leave(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null) return 0;
		if (c.roleOf(p.getUuid()) == Role.OWNER) {
			if (c.members.size() > 1) {
				p.sendMessage(Msg.err("Als Anführer musst du erst mit /clan transfer <mitglied> übergeben oder mit /clan disband auflösen."));
				return 0;
			}
			removeClan(c);
			p.sendMessage(Msg.info("Du warst das letzte Mitglied, der Clan wurde aufgelöst."));
			return 1;
		}
		c.members.remove(p.getUuidAsString());
		data().player(p.getUuid()).clan = null;
		CLAN_CHAT.remove(p.getUuid());
		data().saveClans();
		data().savePlayers();
		Names.refreshTab(p);
		p.sendMessage(Msg.info("Du hast den Clan verlassen."));
		broadcast(c, Msg.hl(p.getName().getString()).append(Msg.info(" hat den Clan verlassen.")));
		return 1;
	}

	private static int kick(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OFFICER)) return 0;
		String name = StringArgumentType.getString(ctx, "member");
		String uuid = findMember(c, name);
		if (uuid == null) {
			p.sendMessage(Msg.err(name + " ist nicht in deinem Clan."));
			return 0;
		}
		if (c.members.get(uuid).ordinal() >= c.roleOf(p.getUuid()).ordinal()) {
			p.sendMessage(Msg.err("Du kannst nur Mitglieder mit niedrigerer Rolle rauswerfen."));
			return 0;
		}
		c.members.remove(uuid);
		PlayerData pd = data().players.get(uuid);
		if (pd != null) pd.clan = null;
		UUID id = UUID.fromString(uuid);
		CLAN_CHAT.remove(id);
		data().saveClans();
		data().savePlayers();
		Names.refreshTab(id);
		ServerPlayerEntity kicked = CommunityCore.server().getPlayerManager().getPlayer(id);
		if (kicked != null) kicked.sendMessage(Msg.err("Du wurdest aus dem Clan " + c.name + " geworfen."));
		broadcast(c, Msg.hl(data().nameOf(uuid)).append(Msg.info(" wurde von ")).append(Msg.hl(p.getName().getString()))
				.append(Msg.info(" rausgeworfen.")));
		return 1;
	}

	private static int changeRole(CommandContext<ServerCommandSource> ctx, boolean promote) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OWNER)) return 0;
		String name = StringArgumentType.getString(ctx, "member");
		String uuid = findMember(c, name);
		if (uuid == null) {
			p.sendMessage(Msg.err(name + " ist nicht in deinem Clan."));
			return 0;
		}
		Role current = c.members.get(uuid);
		Role next;
		if (promote && current == Role.MEMBER) next = Role.OFFICER;
		else if (!promote && current == Role.OFFICER) next = Role.MEMBER;
		else {
			p.sendMessage(Msg.err(promote
					? "Nur Mitglieder können zum Offizier befördert werden. Für die Anführung: /clan transfer"
					: "Nur Offiziere können degradiert werden."));
			return 0;
		}
		c.members.put(uuid, next);
		data().saveClans();
		broadcast(c, Msg.hl(data().nameOf(uuid)).append(Msg.info(" ist jetzt " + next.german() + ".")));
		return 1;
	}

	private static int transfer(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OWNER)) return 0;
		String name = StringArgumentType.getString(ctx, "member");
		String uuid = findMember(c, name);
		if (uuid == null || uuid.equals(p.getUuidAsString())) {
			p.sendMessage(Msg.err(name + " ist kein anderes Mitglied deines Clans."));
			return 0;
		}
		c.members.put(p.getUuidAsString(), Role.OFFICER);
		c.members.put(uuid, Role.OWNER);
		c.owner = uuid;
		data().saveClans();
		broadcast(c, Msg.hl(data().nameOf(uuid)).append(Msg.info(" ist jetzt Anführer des Clans!")));
		return 1;
	}

	private static int info(CommandContext<ServerCommandSource> ctx, String name) throws CommandSyntaxException {
		final Clan c = name == null ? requireClan(ctx.getSource().getPlayerOrThrow()) : data().clanByName(name);
		if (c == null) {
			if (name != null) ctx.getSource().sendError(Msg.err("Den Clan '" + name + "' gibt es nicht."));
			return 0;
		}
		MinecraftServer server = CommunityCore.server();
		ServerCommandSource src = ctx.getSource();
		src.sendFeedback(() -> Msg.hl("=== ").append(Names.clanTag(c)).append(Msg.hl(" " + c.name + " ===")), false);
		src.sendFeedback(() -> Msg.info("Anführer: ").append(Msg.hl(data().nameOf(c.owner))), false);
		src.sendFeedback(() -> Msg.info("Gegründet: ").append(Text.literal(new SimpleDateFormat("dd.MM.yyyy").format(new Date(c.created))).formatted(Formatting.WHITE)), false);
		src.sendFeedback(() -> Msg.info("Friendly Fire: ").append(c.friendlyFire ? Msg.err("an") : Msg.ok("aus"))
				.append(Msg.info("   Clan-Homes: ")).append(Text.literal(c.homes.size() + "/" + (data().config.clanMaxHomes < 0 ? "∞" : data().config.clanMaxHomes)).formatted(Formatting.WHITE)), false);

		List<Map.Entry<String, Role>> members = new ArrayList<>(c.members.entrySet());
		members.sort(Comparator.comparing((Map.Entry<String, Role> e) -> e.getValue()).reversed()
				.thenComparing(e -> data().nameOf(e.getKey()).toLowerCase()));
		MutableText line = Msg.info("Mitglieder (" + members.size() + "/" + data().config.clanMaxMembers + "): ");
		for (int i = 0; i < members.size(); i++) {
			Map.Entry<String, Role> e = members.get(i);
			boolean online = server.getPlayerManager().getPlayer(UUID.fromString(e.getKey())) != null;
			if (i > 0) line.append(Text.literal(", ").formatted(Formatting.DARK_GRAY));
			String marker = switch (e.getValue()) {
				case OWNER -> "**";
				case OFFICER -> "*";
				case MEMBER -> "";
			};
			line.append(Text.literal(marker + data().nameOf(e.getKey())).formatted(online ? Formatting.GREEN : Formatting.GRAY));
		}
		src.sendFeedback(() -> line, false);
		src.sendFeedback(() -> Text.literal("** Anführer, * Offizier, grün = online").formatted(Formatting.DARK_GRAY), false);
		return 1;
	}

	private static int list(CommandContext<ServerCommandSource> ctx) {
		if (data().clans.isEmpty()) {
			ctx.getSource().sendFeedback(() -> Msg.info("Es gibt noch keine Clans. Gründe einen mit /clan create <name> <tag>."), false);
			return 1;
		}
		ctx.getSource().sendFeedback(() -> Msg.hl("=== Clans (" + data().clans.size() + ") ==="), false);
		data().clans.values().stream()
				.sorted(Comparator.comparingInt((Clan c) -> c.members.size()).reversed())
				.forEach(c -> ctx.getSource().sendFeedback(() -> Text.literal(" ").append(Names.clanTag(c))
						.append(Msg.button(" " + c.name, Formatting.WHITE, "/clan info " + c.name, "Infos anzeigen"))
						.append(Text.literal("  " + c.members.size() + " Mitglieder").formatted(Formatting.GRAY)), false));
		return 1;
	}

	private static int setHome(CommandContext<ServerCommandSource> ctx, String name) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OFFICER)) return 0;
		name = name.toLowerCase();
		if (!name.matches("[a-z0-9_\\-]{1,24}")) {
			p.sendMessage(Msg.err("Ungültiger Name. Erlaubt: a-z, 0-9, _ und - (max. 24 Zeichen)."));
			return 0;
		}
		int max = data().config.clanMaxHomes;
		if (!c.homes.containsKey(name) && max >= 0 && c.homes.size() >= max) {
			p.sendMessage(Msg.err("Dein Clan hat schon " + c.homes.size() + "/" + max + " Clan-Homes. Lösche eins mit /clan delhome <name>."));
			return 0;
		}
		boolean overwrite = c.homes.containsKey(name);
		Location loc = Location.of(p);
		c.homes.put(name, loc);
		data().saveClans();
		broadcast(c, Msg.ok((overwrite ? "Clan-Home " : "Neues Clan-Home ") + name + (overwrite ? " verschoben: " : " gesetzt: ") + loc.pretty()));
		return 1;
	}

	private static int home(CommandContext<ServerCommandSource> ctx, String name) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null) return 0;
		String n = name.toLowerCase();
		if (!c.homes.containsKey(n)) {
			p.sendMessage(Msg.err("Clan-Home '" + n + "' gibt es nicht. /clan home zeigt alle."));
			return 0;
		}
		String key = c.key();
		Teleports.start(p, () -> {
			Clan now = data().clans.get(key);
			return now == null ? null : now.homes.get(n);
		}, "Clan-Home " + n);
		return 1;
	}

	private static int delHome(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OFFICER)) return 0;
		String n = StringArgumentType.getString(ctx, "name").toLowerCase();
		if (c.homes.remove(n) == null) {
			p.sendMessage(Msg.err("Clan-Home '" + n + "' gibt es nicht."));
			return 0;
		}
		data().saveClans();
		broadcast(c, Msg.info("Clan-Home " + n + " wurde gelöscht."));
		return 1;
	}

	private static int adminMaxHomes(CommandContext<ServerCommandSource> ctx) {
		int m = IntegerArgumentType.getInteger(ctx, "amount");
		data().config.clanMaxHomes = m;
		data().saveConfig();
		ctx.getSource().sendFeedback(() -> Msg.ok("Jeder Clan darf jetzt " + (m < 0 ? "unbegrenzt viele" : m) + " Clan-Homes haben."), true);
		return 1;
	}

	private static int togglePvp(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OWNER)) return 0;
		c.friendlyFire = !c.friendlyFire;
		data().saveClans();
		broadcast(c, Msg.info("Friendly Fire ist jetzt ").append(c.friendlyFire ? Msg.err("AN") : Msg.ok("AUS")));
		return 1;
	}

	private static int color(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OWNER)) return 0;
		String col = StringArgumentType.getString(ctx, "color").toLowerCase();
		Formatting f = Formatting.byName(col);
		if (f == null || !f.isColor()) {
			p.sendMessage(Msg.err("Unbekannte Farbe. Beispiele: gold, red, aqua, green, light_purple"));
			return 0;
		}
		c.color = f.getName();
		data().saveClans();
		refreshMembers(c);
		broadcast(c, Msg.info("Neue Clan-Farbe: ").append(Names.clanTag(c)));
		return 1;
	}

	private static int setTag(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		Clan c = requireClan(p);
		if (c == null || !requireRole(p, c, Role.OWNER)) return 0;
		String tag = StringArgumentType.getString(ctx, "tag").toUpperCase();
		if (tag.equalsIgnoreCase(c.tag)) return 1;
		if (!validTag(p, tag)) return 0;
		c.tag = tag;
		data().saveClans();
		refreshMembers(c);
		broadcast(c, Msg.info("Neuer Clan-Tag: ").append(Names.clanTag(c)));
		return 1;
	}

	// ------------------------------------------------------------------ Clan-Chat

	private static int toggleChat(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		if (requireClan(p) == null) return 0;
		if (CLAN_CHAT.remove(p.getUuid())) {
			p.sendMessage(Msg.info("Clan-Chat-Modus ").append(Msg.err("aus")).append(Msg.info(". Du schreibst wieder im normalen Chat.")));
		} else {
			CLAN_CHAT.add(p.getUuid());
			p.sendMessage(Msg.info("Clan-Chat-Modus ").append(Msg.ok("an")).append(Msg.info(". Alles, was du schreibst, sehen nur Clan-Mitglieder. /cc zum Ausschalten.")));
		}
		return 1;
	}

	private static int chat(CommandContext<ServerCommandSource> ctx, String message) throws CommandSyntaxException {
		ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
		if (requireClan(p) == null) return 0;
		sendClanChat(p, message);
		return 1;
	}

	public static void sendClanChat(ServerPlayerEntity p, String message) {
		Clan c = data().clanOf(p.getUuid());
		if (c == null) {
			CLAN_CHAT.remove(p.getUuid());
			p.sendMessage(Msg.err("Du bist in keinem Clan."));
			return;
		}
		Role r = c.roleOf(p.getUuid());
		String marker = r == Role.OWNER ? "**" : r == Role.OFFICER ? "*" : "";
		broadcast(c, Text.literal(marker + p.getName().getString()).formatted(Formatting.AQUA)
				.append(Text.literal(": ").formatted(Formatting.DARK_GRAY))
				.append(Text.literal(message).formatted(Formatting.WHITE)));
		CommunityCore.LOGGER.info("[Clan {}] {}: {}", c.name, p.getName().getString(), message);
	}

	public static boolean isInClanChat(UUID uuid) {
		return CLAN_CHAT.contains(uuid);
	}

	public static void clearChatMode(UUID uuid) {
		CLAN_CHAT.remove(uuid);
	}
}
