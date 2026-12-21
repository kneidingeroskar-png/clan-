package dev.communitycore.data;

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

	public Rank() {
	}

	public Rank(String id, String prefix, int priority, int maxHomes, boolean chatColors) {
		this.id = id;
		this.prefix = prefix;
		this.priority = priority;
		this.maxHomes = maxHomes;
		this.chatColors = chatColors;
	}
}
