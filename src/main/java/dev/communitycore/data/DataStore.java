package dev.communitycore.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.communitycore.CommunityCore;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.command.DefaultPermissions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Speichert alles als JSON:
 *  - config/communitycore/config.json  (Einstellungen)
 *  - config/communitycore/ranks.json   (Ränge, gelten für alle Welten)
 *  - <welt>/communitycore/players.json (Ränge der Spieler, Homes, Clan-Zugehörigkeit)
 *  - <welt>/communitycore/clans.json   (Clans)
 */
public class DataStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	public Config config = new Config();
	public Map<String, Rank> ranks = new LinkedHashMap<>();
	public Map<String, PlayerData> players = new LinkedHashMap<>();
	public Map<String, Clan> clans = new LinkedHashMap<>();

	private Path configDir;
	private Path worldDir;

	public void loadConfig() {
		configDir = FabricLoader.getInstance().getConfigDir().resolve("communitycore");
		Config c = read(configDir.resolve("config.json"), Config.class);
		config = c != null ? c : new Config();
		write(configDir.resolve("config.json"), config);

		Map<String, Rank> r = read(configDir.resolve("ranks.json"), new TypeToken<LinkedHashMap<String, Rank>>() {}.getType());
		if (r == null || r.isEmpty() || isOldDefaultSet(r)) {
			// Neue Standard-Ränge (ersetzt auch die alten Standard-Ränge der ersten Version)
			r = defaultRanks();
			if ("spieler".equals(config.defaultRank)) config.defaultRank = "player";
			write(configDir.resolve("config.json"), config);
		}
		ranks = r;
		// IDs immer konsistent halten
		ranks.forEach((id, rank) -> {
			rank.id = id;
			if (rank.commands == null) rank.commands = new ArrayList<>();
		});
		if (!ranks.containsKey(config.defaultRank)) {
			ranks.put(config.defaultRank, new Rank(config.defaultRank, "&f", 0, 3, false, PLAYER_COMMANDS));
		}
		if (!ranks.containsKey(config.adminRank)) {
			ranks.put(config.adminRank, new Rank(config.adminRank, "&c[Admin] ", 100, -1, true, List.of("*")));
		}
		saveRanks();
	}

	/** Alle Befehle dieses Mods, die man pro Rang freischalten kann. */
	public static final List<String> ALL_COMMANDS = List.of(
			"ec", "tpa", "tpahere", "tpaccept", "tpdeny", "tpacancel",
			"home", "sethome", "delhome", "homes", "clan", "cc");

	/** Standard-Befehle für normale Spieler (ohne /ec, das muss man freischalten). */
	public static final List<String> PLAYER_COMMANDS = List.of(
			"tpa", "tpahere", "tpaccept", "tpdeny", "tpacancel",
			"home", "sethome", "delhome", "homes", "clan", "cc");

	private static boolean isOldDefaultSet(Map<String, Rank> r) {
		return r.keySet().equals(java.util.Set.of("spieler", "vip", "mvp", "mod", "admin"))
				&& r.values().stream().allMatch(x -> x.commands == null || x.commands.isEmpty());
	}

	public void loadWorld(MinecraftServer server) {
		worldDir = server.getSavePath(WorldSavePath.ROOT).resolve("communitycore");
		Map<String, PlayerData> p = read(worldDir.resolve("players.json"), new TypeToken<LinkedHashMap<String, PlayerData>>() {}.getType());
		players = p != null ? p : new LinkedHashMap<>();
		for (PlayerData d : players.values()) {
			if (d.rank == null || !ranks.containsKey(d.rank)) d.rank = config.defaultRank;
		}
		Map<String, Clan> c = read(worldDir.resolve("clans.json"), new TypeToken<LinkedHashMap<String, Clan>>() {}.getType());
		clans = c != null ? c : new LinkedHashMap<>();
		for (Clan clan : clans.values()) {
			if (clan.homes == null) clan.homes = new LinkedHashMap<>();
			if (clan.home != null) { // altes einzelnes Clan-Home übernehmen
				clan.homes.putIfAbsent("home", clan.home);
				clan.home = null;
			}
		}
	}

	private static Map<String, Rank> defaultRanks() {
		Map<String, Rank> m = new LinkedHashMap<>();
		m.put("player", new Rank("player", "&f", 0, 3, false, PLAYER_COMMANDS));
		m.put("admin", new Rank("admin", "&c[Admin] ", 100, -1, true, List.of("*")));
		return m;
	}

	// ---------------------------------------------------------------- Spieler

	public PlayerData player(UUID uuid) {
		return players.computeIfAbsent(uuid.toString(), k -> {
			PlayerData d = new PlayerData();
			d.rank = config.defaultRank;
			return d;
		});
	}

	/** Ist der Spieler gerade online und OP (Level 2+)? */
	public boolean isOp(UUID uuid) {
		MinecraftServer server = CommunityCore.server();
		if (server == null) return false;
		ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);
		return p != null && p.getPermissions().hasPermission(DefaultPermissions.GAMEMASTERS);
	}

	/** Der Rang, der gerade gilt: OPs haben automatisch den Admin-Rang. */
	public Rank rankOf(UUID uuid) {
		if (config.opsAreAdmins && isOp(uuid)) {
			Rank admin = ranks.get(config.adminRank);
			if (admin != null) return admin;
		}
		PlayerData d = player(uuid);
		Rank r = d.rank == null ? null : ranks.get(d.rank);
		if (r == null) {
			r = ranks.get(config.defaultRank);
		}
		return r;
	}

	public List<Rank> sortedRanks() {
		return ranks.values().stream().sorted(Comparator.comparingInt((Rank r) -> r.priority).reversed()).toList();
	}

	// ---------------------------------------------------------------- Clans

	public Clan clanOf(UUID uuid) {
		PlayerData d = players.get(uuid.toString());
		if (d == null || d.clan == null) return null;
		Clan c = clans.get(d.clan);
		if (c == null || !c.members.containsKey(uuid.toString())) {
			d.clan = null; // aufräumen, falls inkonsistent
			return null;
		}
		return c;
	}

	public Clan clanByName(String name) {
		return clans.get(name.toLowerCase());
	}

	public String nameOf(String uuid) {
		PlayerData d = players.get(uuid);
		return d != null && !d.name.isEmpty() ? d.name : uuid.substring(0, 8);
	}

	// ---------------------------------------------------------------- Speichern

	public void saveConfig() {
		if (configDir != null) write(configDir.resolve("config.json"), config);
	}

	public void saveRanks() {
		if (configDir != null) write(configDir.resolve("ranks.json"), ranks);
	}

	public void savePlayers() {
		if (worldDir != null) write(worldDir.resolve("players.json"), players);
	}

	public void saveClans() {
		if (worldDir != null) write(worldDir.resolve("clans.json"), clans);
	}

	public void saveAll() {
		saveRanks();
		savePlayers();
		saveClans();
	}

	private static <T> T read(Path file, Type type) {
		if (!Files.exists(file)) return null;
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return GSON.fromJson(r, type);
		} catch (Exception e) {
			CommunityCore.LOGGER.error("Konnte {} nicht lesen", file, e);
			return null;
		}
	}

	private static void write(Path file, Object data) {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(data, w);
			}
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (java.nio.file.AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			CommunityCore.LOGGER.error("Konnte {} nicht speichern", file, e);
		}
	}
}
