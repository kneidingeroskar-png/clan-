package dev.communitycore.data;

import java.util.LinkedHashMap;
import java.util.Map;

public class PlayerData {
	/** Zuletzt bekannter Spielername (für Anzeigen, wenn offline). */
	public String name = "";
	public String rank = null;
	/** Key des Clans (Name in Kleinbuchstaben) oder null. */
	public String clan = null;
	public Map<String, Location> homes = new LinkedHashMap<>();
}
