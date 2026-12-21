package dev.communitycore.data;

public class Config {
	/** Sekunden, bis eine TPA-Anfrage verfällt. */
	public int tpaTimeoutSeconds = 60;
	/** Sekunden zwischen zwei TPA-Anfragen desselben Spielers. */
	public int tpaCooldownSeconds = 10;
	/** Wartezeit vor jedem Teleport (TPA, Home, Clan-Home). 0 = sofort. Bewegung bricht ab. */
	public int teleportDelaySeconds = 3;
	/** Rang, den neue Spieler bekommen. */
	public String defaultRank = "spieler";
	/** Chat-Format mit Rang-Prefix und Clan-Tag aktivieren. */
	public boolean formatChat = true;
	/** Rang-Prefix und Clan-Tag in der Tab-Liste anzeigen. */
	public boolean formatTabList = true;
	public int clanMaxMembers = 20;
	public int clanNameMinLength = 3;
	public int clanNameMaxLength = 16;
	public int clanTagMinLength = 2;
	public int clanTagMaxLength = 5;
}
