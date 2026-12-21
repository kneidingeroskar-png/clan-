package dev.communitycore;

import dev.communitycore.command.ClanCommands;
import dev.communitycore.command.HomeCommands;
import dev.communitycore.command.RankCommands;
import dev.communitycore.command.TpaCommands;
import dev.communitycore.data.Clan;
import dev.communitycore.data.DataStore;
import dev.communitycore.data.PlayerData;
import dev.communitycore.data.Rank;
import dev.communitycore.util.Msg;
import dev.communitycore.util.Names;
import dev.communitycore.util.Teleports;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CommunityCore implements ModInitializer {
	public static final String MOD_ID = "communitycore";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final DataStore DATA = new DataStore();
	private static MinecraftServer server;

	public static DataStore data() {
		return DATA;
	}

	public static MinecraftServer server() {
		return server;
	}

	@Override
	public void onInitialize() {
		DATA.loadConfig();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			RankCommands.register(dispatcher);
			TpaCommands.register(dispatcher);
			HomeCommands.register(dispatcher);
			ClanCommands.register(dispatcher);
		});

		ServerLifecycleEvents.SERVER_STARTING.register(s -> {
			server = s;
			DATA.loadWorld(s);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> DATA.saveAll());
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> server = null);

		ServerTickEvents.END_SERVER_TICK.register(s -> {
			Teleports.tick(s);
			TpaCommands.tick(s);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> {
			ServerPlayerEntity p = handler.player;
			PlayerData d = DATA.player(p.getUuid());
			d.name = p.getName().getString();
			if (d.rank == null || !DATA.ranks.containsKey(d.rank)) {
				d.rank = DATA.config.defaultRank;
			}
			DATA.savePlayers();
			Names.refreshTab(p);
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> {
			Teleports.cancel(handler.player.getUuid());
			TpaCommands.clear(handler.player.getUuid());
			ClanCommands.clearChatMode(handler.player.getUuid());
		});

		// Chat mit Clan-Tag + Rang-Prefix; Clan-Chat-Modus
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
			String raw = message.getSignedContent();
			if (ClanCommands.isInClanChat(sender.getUuid())) {
				ClanCommands.sendClanChat(sender, raw);
				return false;
			}
			if (!DATA.config.formatChat) return true;

			Rank rank = DATA.rankOf(sender.getUuid());
			Text content = rank != null && rank.chatColors ? Msg.color(raw) : Text.literal(raw);
			MutableText line = Text.empty()
					.append(Names.decorated(sender))
					.append(Text.literal(": ").formatted(Formatting.DARK_GRAY))
					.append(Text.empty().formatted(Formatting.WHITE).append(content));
			server.getPlayerManager().broadcast(line, false);
			return false;
		});

		// Kein Friendly Fire im Clan (außer der Clan erlaubt es)
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayerEntity victim)) return true;
			Entity attacker = source.getAttacker();
			if (!(attacker instanceof ServerPlayerEntity atk) || atk == victim) return true;
			Clan a = DATA.clanOf(atk.getUuid());
			if (a == null || a.friendlyFire) return true;
			Clan b = DATA.clanOf(victim.getUuid());
			if (a == b) {
				atk.sendMessageToClient(Msg.err("Du kannst deine Clan-Mitglieder nicht angreifen."), true);
				return false;
			}
			return true;
		});

		LOGGER.info("CommunityCore geladen: Ranks, TPA, Homes, Clans");
	}
}
