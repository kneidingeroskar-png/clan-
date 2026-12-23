package dev.communitycore.gui;

import dev.communitycore.CommunityCore;
import dev.communitycore.data.Clan;
import dev.communitycore.data.DataStore;
import dev.communitycore.data.Location;
import dev.communitycore.data.PlayerData;
import dev.communitycore.data.Rank;
import dev.communitycore.util.Msg;
import dev.communitycore.util.Names;
import dev.communitycore.util.Teleports;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Das Home-Menü (/home) und das Clan-Home-Menü (/clan home). */
public final class HomeMenus {
	private HomeMenus() {
	}

	private static final int MAX_SHOWN = 45; // obere 5 Reihen

	private static Item iconFor(Location loc) {
		return switch (loc.dimension) {
			case "minecraft:overworld" -> Items.RED_BED;
			case "minecraft:the_nether" -> Items.NETHERRACK;
			case "minecraft:the_end" -> Items.END_STONE;
			default -> Items.GRASS_BLOCK;
		};
	}

	private static String limit(int max) {
		return max < 0 ? "∞" : String.valueOf(max);
	}

	// ------------------------------------------------------------ Eigene Homes

	public static void openPersonal(ServerPlayerEntity player) {
		DataStore data = CommunityCore.data();
		PlayerData pd = data.player(player.getUuid());
		Rank rank = data.rankOf(player.getUuid());
		int max = rank == null ? 1 : rank.maxHomes;
		if (data.isOp(player.getUuid())) max = -1;

		Menu menu = new Menu(Text.literal("Deine Homes (" + pd.homes.size() + "/" + limit(max) + ")"));
		List<String> names = new ArrayList<>(pd.homes.keySet());
		for (int i = 0; i < names.size() && i < MAX_SHOWN; i++) {
			String name = names.get(i);
			Location loc = pd.homes.get(name);
			menu.set(i, Menu.icon(iconFor(loc), Text.literal(name).formatted(Formatting.GOLD, Formatting.BOLD),
					Text.literal(loc.pretty()).formatted(Formatting.GRAY),
					Text.empty(),
					Text.literal("Linksklick: Teleportieren").formatted(Formatting.GREEN),
					Text.literal("Shift + Rechtsklick: Löschen").formatted(Formatting.RED)),
					click -> {
						if (click.shift() && click.right()) {
							if (pd.homes.remove(name) != null) {
								data.savePlayers();
								click.player().sendMessage(Msg.ok("Home ").append(Msg.hl(name)).append(Msg.ok(" gelöscht.")));
							}
							openPersonal(click.player());
						} else if (!click.right() && !click.shift()) {
							click.player().closeHandledScreen();
							Teleports.start(click.player(), () -> loc, "Home " + name);
						}
					});
		}
		if (names.isEmpty()) {
			menu.set(22, Menu.icon(Items.PAPER, Text.literal("Noch keine Homes").formatted(Formatting.YELLOW),
					Text.literal("Unten auf den grünen Knopf klicken").formatted(Formatting.GRAY),
					Text.literal("oder /home add <name> eingeben.").formatted(Formatting.GRAY)), null);
		}

		int maxFinal = max;
		menu.set(48, Menu.icon(Items.LIME_DYE, Text.literal("Neues Home hier setzen").formatted(Formatting.GREEN),
				Text.literal("Setzt ein Home an deiner Position.").formatted(Formatting.GRAY),
				Text.literal("Den Namen gibst du im Chat ein.").formatted(Formatting.GRAY)),
				click -> {
					click.player().closeHandledScreen();
					if (maxFinal >= 0 && pd.homes.size() >= maxFinal) {
						click.player().sendMessage(Msg.err("Du hast schon " + pd.homes.size() + "/" + maxFinal + " Homes."));
						return;
					}
					click.player().sendMessage(Msg.info("Klick hier und gib einen Namen ein: ")
							.append(Msg.suggest("[/home add <name>]", Formatting.AQUA, "/home add ")));
				});
		menu.set(49, Menu.icon(Items.PAPER, Text.literal("Homes: " + pd.homes.size() + "/" + limit(max)).formatted(Formatting.YELLOW),
				Text.literal("Rang: " + (rank == null ? "-" : rank.id)).formatted(Formatting.GRAY),
				Text.literal("/home <name> teleportiert direkt").formatted(Formatting.GRAY)), null);
		Clan clan = data.clanOf(player.getUuid());
		if (clan != null && Msg.can(player.getCommandSource(), "clan")) {
			menu.set(50, Menu.icon(Items.WHITE_BANNER, Text.literal("Clan-Homes").formatted(Names.clanColor(clan)),
					Text.literal("Homes von " + clan.name).formatted(Formatting.GRAY)),
					click -> openClan(click.player()));
		}
		menu.set(53, Menu.icon(Items.BARRIER, Text.literal("Schließen").formatted(Formatting.RED)),
				click -> click.player().closeHandledScreen());
		menu.fillRow(5);
		menu.open(player);
	}

	// ------------------------------------------------------------ Clan-Homes

	public static void openClan(ServerPlayerEntity player) {
		DataStore data = CommunityCore.data();
		Clan clan = data.clanOf(player.getUuid());
		if (clan == null) {
			player.closeHandledScreen();
			player.sendMessage(Msg.err("Du bist in keinem Clan."));
			return;
		}
		boolean officer = clan.isAtLeast(player.getUuid(), Clan.Role.OFFICER);
		int max = data.config.clanMaxHomes;
		Map<String, Location> homes = clan.homes;

		Menu menu = new Menu(Text.literal("Clan-Homes [" + clan.tag + "] (" + homes.size() + "/" + limit(max) + ")"));
		List<String> names = new ArrayList<>(homes.keySet());
		for (int i = 0; i < names.size() && i < MAX_SHOWN; i++) {
			String name = names.get(i);
			Location loc = homes.get(name);
			List<Text> lore = new ArrayList<>();
			lore.add(Text.literal(loc.pretty()).formatted(Formatting.GRAY));
			lore.add(Text.empty());
			lore.add(Text.literal("Linksklick: Teleportieren").formatted(Formatting.GREEN));
			if (officer) lore.add(Text.literal("Shift + Rechtsklick: Löschen").formatted(Formatting.RED));
			String key = clan.key();
			menu.set(i, Menu.icon(iconFor(loc), Text.literal(name).formatted(Names.clanColor(clan), Formatting.BOLD), lore.toArray(new Text[0])),
					click -> {
						if (click.shift() && click.right()) {
							if (!officer) return;
							if (homes.remove(name) != null) {
								data.saveClans();
								click.player().sendMessage(Msg.ok("Clan-Home ").append(Msg.hl(name)).append(Msg.ok(" gelöscht.")));
							}
							openClan(click.player());
						} else if (!click.right() && !click.shift()) {
							click.player().closeHandledScreen();
							Teleports.start(click.player(), () -> {
								Clan now = data.clans.get(key);
								return now == null ? null : now.homes.get(name);
							}, "Clan-Home " + name);
						}
					});
		}
		if (names.isEmpty()) {
			menu.set(22, Menu.icon(Items.PAPER, Text.literal("Noch keine Clan-Homes").formatted(Formatting.YELLOW),
					Text.literal("Offiziere und der Anführer können").formatted(Formatting.GRAY),
					Text.literal("mit /clan sethome <name> eins setzen.").formatted(Formatting.GRAY)), null);
		}

		menu.set(45, Menu.icon(Items.RED_BED, Text.literal("Zurück zu deinen Homes").formatted(Formatting.YELLOW)),
				click -> openPersonal(click.player()));
		if (officer) {
			menu.set(48, Menu.icon(Items.LIME_DYE, Text.literal("Neues Clan-Home hier setzen").formatted(Formatting.GREEN),
					Text.literal("Den Namen gibst du im Chat ein.").formatted(Formatting.GRAY)),
					click -> {
						click.player().closeHandledScreen();
						if (max >= 0 && homes.size() >= max) {
							click.player().sendMessage(Msg.err("Dein Clan hat schon " + homes.size() + "/" + max + " Clan-Homes."));
							return;
						}
						click.player().sendMessage(Msg.info("Klick hier und gib einen Namen ein: ")
								.append(Msg.suggest("[/clan sethome <name>]", Formatting.AQUA, "/clan sethome ")));
					});
		}
		menu.set(49, Menu.icon(Items.PAPER, Text.literal("Clan-Homes: " + homes.size() + "/" + limit(max)).formatted(Formatting.YELLOW),
				Text.literal("Gilt für jeden Clan gleich.").formatted(Formatting.GRAY)), null);
		menu.set(53, Menu.icon(Items.BARRIER, Text.literal("Schließen").formatted(Formatting.RED)),
				click -> click.player().closeHandledScreen());
		menu.fillRow(5);
		menu.open(player);
	}
}
