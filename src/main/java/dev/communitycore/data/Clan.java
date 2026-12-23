package dev.communitycore.data;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Clan {
	public enum Role {
		MEMBER, OFFICER, OWNER;

		public String german() {
			return switch (this) {
				case OWNER -> "Anführer";
				case OFFICER -> "Offizier";
				case MEMBER -> "Mitglied";
			};
		}
	}

	public String name;
	public String tag;
	/** Name einer Minecraft-Farbe, z. B. "gold", "aqua". */
	public String color = "gold";
	public String owner;
	/** UUID (als String) -> Rolle */
	public Map<String, Role> members = new LinkedHashMap<>();
	/** Clan-Homes: Name -> Position */
	public Map<String, Location> homes = new LinkedHashMap<>();
	/** Nur noch zum Übernehmen alter Daten (früher gab es nur ein Clan-Home). */
	public Location home = null;
	public boolean friendlyFire = false;
	public long created = System.currentTimeMillis();

	public String key() {
		return name.toLowerCase();
	}

	public Role roleOf(UUID uuid) {
		return members.get(uuid.toString());
	}

	public boolean isAtLeast(UUID uuid, Role role) {
		Role r = roleOf(uuid);
		return r != null && r.ordinal() >= role.ordinal();
	}
}
