package dev.communitycore.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.communitycore.CommunityCore;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
		if (r == null || r.isEmpty()) {
			r = defaultRanks();
		}
		ranks = r;
		// IDs immer konsistent halten
		ranks.forEach((id, rank) -> rank.id = id);
		if (!ranks.containsKey(config.defaultRank)) {
			ranks.put(config.defaultRank, new Rank(config.defaultRank, "&7", 0, 1, false));
		}
		saveRanks();
	}

	public void loadWorld(MinecraftServer server) {
		worldDir = server.getSavePath(WorldSavePath.ROOT).resolve("communitycore");
		Map<String, PlayerData> p = read(worldDir.resolve("players.json"), new TypeToken<LinkedHashMap<String, PlayerData>>() {}.getType());
		players = p != null ? p : new LinkedHashMap<>();
		Map<String, Clan> c = read(worldDir.resolve("clans.json"), new TypeToken<LinkedHashMap<String, Clan>>() {}.getType());
		clans = c != null ? c : new LinkedHashMap<>();
	}

	private static Map<String, Rank> defaultRanks() {
		Map<String, Rank> m = new LinkedHashMap<>();
		m.put("spieler", new Rank("spieler", "&7", 0, 1, false));
		m.put("vip", new Rank("vip", "&a[VIP] ", 10, 3, false));
		m.put("mvp", new Rank("mvp", "&b[MVP] ", 20, 5, true));
		m.put("mod", new Rank("mod", "&9[Mod] ", 80, 10, true));
		m.put("admin", new Rank("admin", "&c[Admin] ", 100, -1, true));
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

	public Rank rankOf(UUID uuid) {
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
