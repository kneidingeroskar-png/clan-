package dev.communitycore.data;

import java.util.ArrayList;
import java.util.List;

/** Ein Rang. Prefix unterstützt &-Farbcodes (z. B. "&c[Admin]"). */
public class Rank {
	public String id;
	public String prefix = "";
	/** Höher = wichtiger. Bestimmt die Sortierung in /rank list. */
	public int priority = 0;
	/** Maximale Anzahl Homes, -1 = unbegrenzt. */
	public int maxHomes = 1;
	/** Darf &-Farbcodes im Chat benutzen. */
	public boolean chatColors = false;
	/** Befehle, die dieser Rang benutzen darf (z. B. "ec", "tpa", "home"). "*" = alle. */
	public List<String> commands = new ArrayList<>();

	public Rank() {
	}

	public Rank(String id, String prefix, int priority, int maxHomes, boolean chatColors, List<String> commands) {
		this.id = id;
		this.prefix = prefix;
		this.priority = priority;
		this.maxHomes = maxHomes;
		this.chatColors = chatColors;
		this.commands = new ArrayList<>(commands);
	}

	public boolean allows(String command) {
		return commands != null && (commands.contains("*") || commands.contains(command));
	}
}
