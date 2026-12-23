package dev.communitycore.data;

public class Config {
	/** Sekunden, bis eine TPA-Anfrage verfällt. */
	public int tpaTimeoutSeconds = 60;
	/** Sekunden zwischen zwei TPA-Anfragen desselben Spielers. */
	public int tpaCooldownSeconds = 10;
	/** Wartezeit vor jedem Teleport (TPA, Home, Clan-Home). 0 = sofort. Bewegung bricht ab. */
	public int teleportDelaySeconds = 3;
	/** Rang, den neue Spieler bekommen. */
	public String defaultRank = "player";
	/** Rang, den OPs automatisch bekommen (solange sie OP sind). */
	public String adminRank = "admin";
	/** OPs bekommen automatisch den Admin-Rang und dürfen alle Befehle benutzen. */
	public boolean opsAreAdmins = true;
	/** Chat-Format mit Rang-Prefix und Clan-Tag aktivieren. */
	public boolean formatChat = true;
	/** Rang-Prefix und Clan-Tag in der Tab-Liste anzeigen. */
	public boolean formatTabList = true;
	public int clanMaxMembers = 20;
	/** Wie viele Clan-Homes jeder Clan haben darf (gilt für alle Clans gleich). -1 = unbegrenzt. */
	public int clanMaxHomes = 3;
	public int clanNameMinLength = 3;
	public int clanNameMaxLength = 16;
	public int clanTagMinLength = 2;
	public int clanTagMaxLength = 5;
}
