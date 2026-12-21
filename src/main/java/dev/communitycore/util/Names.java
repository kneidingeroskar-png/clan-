package dev.communitycore.util;

import dev.communitycore.CommunityCore;
import dev.communitycore.data.Clan;
import dev.communitycore.data.DataStore;
import dev.communitycore.data.Rank;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.UUID;

/** Baut Namen mit Clan-Tag und Rang-Prefix. */
public final class Names {
	private Names() {
	}

	public static Formatting clanColor(Clan clan) {
		Formatting f = Formatting.byName(clan.color);
		return f != null && f.isColor() ? f : Formatting.GOLD;
	}

	public static MutableText clanTag(Clan clan) {
		return Text.literal("[" + clan.tag + "]").formatted(clanColor(clan));
	}

	/** z. B. "[TAG] [Admin] Steve" */
	public static MutableText decorated(UUID uuid, String name) {
		DataStore d = CommunityCore.data();
		MutableText out = Text.empty();
		Clan clan = d.clanOf(uuid);
		if (clan != null) {
			out.append(clanTag(clan)).append(Text.literal(" "));
		}
		Rank rank = d.rankOf(uuid);
		if (rank != null && !rank.prefix.isEmpty()) {
			// Prefix färbt auch den Namen, wenn er mit einer Farbe endet (z. B. "&7")
			out.append(Msg.color(rank.prefix + name));
		} else {
			out.append(Text.literal(name).formatted(Formatting.WHITE));
		}
		return out;
	}

	public static MutableText decorated(ServerPlayerEntity player) {
		return decorated(player.getUuid(), player.getName().getString());
	}

	/** Schickt allen Spielern den neuen Tab-Listen-Namen dieses Spielers. */
	public static void refreshTab(ServerPlayerEntity player) {
		MinecraftServer server = CommunityCore.server();
		if (server == null || !CommunityCore.data().config.formatTabList) return;
		server.getPlayerManager().sendToAll(new PlayerListS2CPacket(PlayerListS2CPacket.Action.UPDATE_DISPLAY_NAME, player));
	}

	public static void refreshTab(UUID uuid) {
		MinecraftServer server = CommunityCore.server();
		if (server == null) return;
		ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);
		if (p != null) refreshTab(p);
	}
}
