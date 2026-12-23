package dev.communitycore;

import dev.communitycore.command.ClanCommands;
import dev.communitycore.command.EcCommand;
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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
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

	/** Merkt sich, wer OP ist, damit Prefix und Befehle bei /op bzw. /deop sofort umschalten. */
	private static final Map<UUID, Boolean> LAST_OP = new HashMap<>();
	private static int opCheckTimer = 0;

	private static void checkOpChanges(MinecraftServer s) {
		if (++opCheckTimer < 20) return;
		opCheckTimer = 0;
		for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
			boolean op = DATA.isOp(p.getUuid());
			Boolean before = LAST_OP.put(p.getUuid(), op);
			if (before != null && before != op) {
				Names.refreshTab(p);
				Msg.resendCommands(p);
				Rank r = DATA.rankOf(p.getUuid());
				p.sendMessage(Msg.info("Dein Rang ist jetzt ").append(Msg.hl(r.id)).append(Msg.info(op ? " (weil du OP bist)." : ".")));
			}
		}
	}

	@Override
	public void onInitialize() {
		DATA.loadConfig();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			RankCommands.register(dispatcher);
			TpaCommands.register(dispatcher);
			HomeCommands.register(dispatcher);
			ClanCommands.register(dispatcher);
			EcCommand.register(dispatcher);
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
			checkOpChanges(s);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> {
			ServerPlayerEntity p = handler.player;
			PlayerData d = DATA.player(p.getUuid());
			d.name = p.getName().getString();
			if (d.rank == null || !DATA.ranks.containsKey(d.rank)) {
				d.rank = DATA.config.defaultRank;
			}
			DATA.savePlayers();
			LAST_OP.put(p.getUuid(), DATA.isOp(p.getUuid()));
			Names.refreshTab(p);
			Msg.resendCommands(p);
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> {
			Teleports.cancel(handler.player.getUuid());
			TpaCommands.clear(handler.player.getUuid());
			ClanCommands.clearChatMode(handler.player.getUuid());
			LAST_OP.remove(handler.player.getUuid());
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
