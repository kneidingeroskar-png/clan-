package dev.communitycore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.communitycore.CommunityCore;
import dev.communitycore.data.Location;
import dev.communitycore.util.Msg;
import dev.communitycore.util.Teleports;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class TpaCommands {
	private TpaCommands() {
	}

	/** here = false: Absender kommt zum Empfänger. here = true: Empfänger kommt zum Absender. */
	private record Request(UUID from, boolean here, long created) {
	}

	/** Empfänger -> (Absender -> Anfrage), in Reihenfolge des Eingangs */
	private static final Map<UUID, LinkedHashMap<UUID, Request>> REQUESTS = new HashMap<>();
	private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
	private static int tickCounter = 0;

	public static void register(CommandDispatcher<ServerCommandSource> d) {
		d.register(literal("tpa").requires(src -> Msg.can(src, "tpa"))
				.then(argument("player", EntityArgumentType.player())
						.executes(ctx -> request(ctx, false))));
		d.register(literal("tpahere").requires(src -> Msg.can(src, "tpahere"))
				.then(argument("player", EntityArgumentType.player())
						.executes(ctx -> request(ctx, true))));
		d.register(literal("tpaccept").requires(src -> Msg.can(src, "tpaccept"))
				.executes(ctx -> accept(ctx, null))
				.then(argument("player", EntityArgumentType.player())
						.executes(ctx -> accept(ctx, EntityArgumentType.getPlayer(ctx, "player")))));
		d.register(literal("tpdeny").requires(src -> Msg.can(src, "tpdeny"))
				.executes(ctx -> deny(ctx, null))
				.then(argument("player", EntityArgumentType.player())
						.executes(ctx -> deny(ctx, EntityArgumentType.getPlayer(ctx, "player")))));
		d.register(literal("tpacancel").requires(src -> Msg.can(src, "tpacancel"))
				.executes(TpaCommands::cancel));
	}

	private static long timeoutMs() {
		return CommunityCore.data().config.tpaTimeoutSeconds * 1000L;
	}

	private static int request(CommandContext<ServerCommandSource> ctx, boolean here) throws CommandSyntaxException {
		ServerPlayerEntity sender = ctx.getSource().getPlayerOrThrow();
		ServerPlayerEntity target = EntityArgumentType.getPlayer(ctx, "player");
		if (sender == target) {
			sender.sendMessage(Msg.err("Du kannst dir nicht selbst eine Anfrage schicken."));
			return 0;
		}
		long now = System.currentTimeMillis();
		long cd = CommunityCore.data().config.tpaCooldownSeconds * 1000L;
		Long last = COOLDOWN.get(sender.getUuid());
		if (last != null && now - last < cd && !Msg.isAdmin(ctx.getSource())) {
			long rest = (cd - (now - last) + 999) / 1000;
			sender.sendMessage(Msg.err("Bitte warte noch " + rest + " Sekunden."));
			return 0;
		}
		COOLDOWN.put(sender.getUuid(), now);
		REQUESTS.computeIfAbsent(target.getUuid(), k -> new LinkedHashMap<>())
				.put(sender.getUuid(), new Request(sender.getUuid(), here, now));

		String sName = sender.getName().getString();
		String tName = target.getName().getString();
		sender.sendMessage(Msg.ok("Anfrage an ").append(Msg.hl(tName)).append(Msg.ok(" gesendet. "))
				.append(Msg.button("[Abbrechen]", Formatting.GRAY, "/tpacancel", "Anfrage zurückziehen")));
		target.sendMessage(Msg.hl(sName).append(here
				? Msg.info(" möchte, dass du dich zu ihm/ihr teleportierst.")
				: Msg.info(" möchte sich zu dir teleportieren.")));
		target.sendMessage(Text.literal("  ")
				.append(Msg.button("[Annehmen]", Formatting.GREEN, "/tpaccept " + sName, "Anfrage annehmen"))
				.append(Text.literal("  "))
				.append(Msg.button("[Ablehnen]", Formatting.RED, "/tpdeny " + sName, "Anfrage ablehnen"))
				.append(Text.literal("  (" + CommunityCore.data().config.tpaTimeoutSeconds + "s)").formatted(Formatting.DARK_GRAY)));
		return 1;
	}

	/** Holt die Anfrage von 'from' (oder die neueste, wenn from == null) und entfernt sie. */
	private static Request take(ServerPlayerEntity target, ServerPlayerEntity from) {
		LinkedHashMap<UUID, Request> map = REQUESTS.get(target.getUuid());
		if (map == null || map.isEmpty()) return null;
		long now = System.currentTimeMillis();
		map.values().removeIf(r -> now - r.created() > timeoutMs());
		Request req = null;
		if (from != null) {
			req = map.remove(from.getUuid());
		} else if (!map.isEmpty()) {
			UUID newest = null;
			for (UUID u : map.keySet()) newest = u;
			req = map.remove(newest);
		}
		if (map.isEmpty()) REQUESTS.remove(target.getUuid());
		return req;
	}

	private static int accept(CommandContext<ServerCommandSource> ctx, ServerPlayerEntity from) throws CommandSyntaxException {
		ServerPlayerEntity me = ctx.getSource().getPlayerOrThrow();
		Request req = take(me, from);
		if (req == null) {
			me.sendMessage(Msg.err("Du hast keine offene TPA-Anfrage" + (from != null ? " von " + from.getName().getString() : "") + "."));
			return 0;
		}
		MinecraftServer server = CommunityCore.server();
		ServerPlayerEntity other = server.getPlayerManager().getPlayer(req.from());
		if (other == null) {
			me.sendMessage(Msg.err("Der Spieler ist nicht mehr online."));
			return 0;
		}
		// Wer bewegt sich, wohin?
		ServerPlayerEntity mover = req.here() ? me : other;
		UUID destId = req.here() ? other.getUuid() : me.getUuid();
		String destName = (req.here() ? other : me).getName().getString();

		me.sendMessage(Msg.ok("Anfrage angenommen."));
		other.sendMessage(Msg.hl(me.getName().getString()).append(Msg.ok(" hat deine Anfrage angenommen.")));
		Teleports.start(mover, () -> {
			ServerPlayerEntity dest = server.getPlayerManager().getPlayer(destId);
			return dest == null ? null : Location.of(dest);
		}, destName);
		return 1;
	}

	private static int deny(CommandContext<ServerCommandSource> ctx, ServerPlayerEntity from) throws CommandSyntaxException {
		ServerPlayerEntity me = ctx.getSource().getPlayerOrThrow();
		Request req = take(me, from);
		if (req == null) {
			me.sendMessage(Msg.err("Du hast keine offene TPA-Anfrage."));
			return 0;
		}
		me.sendMessage(Msg.info("Anfrage abgelehnt."));
		ServerPlayerEntity other = CommunityCore.server().getPlayerManager().getPlayer(req.from());
		if (other != null) {
			other.sendMessage(Msg.hl(me.getName().getString()).append(Msg.err(" hat deine TPA-Anfrage abgelehnt.")));
		}
		return 1;
	}

	private static int cancel(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		ServerPlayerEntity me = ctx.getSource().getPlayerOrThrow();
		int removed = 0;
		Iterator<Map.Entry<UUID, LinkedHashMap<UUID, Request>>> it = REQUESTS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, LinkedHashMap<UUID, Request>> e = it.next();
			if (e.getValue().remove(me.getUuid()) != null) removed++;
			if (e.getValue().isEmpty()) it.remove();
		}
		Teleports.cancel(me.getUuid());
		me.sendMessage(removed > 0 ? Msg.info("Deine Anfrage(n) wurden zurückgezogen.") : Msg.err("Du hast keine offenen Anfragen."));
		return removed > 0 ? 1 : 0;
	}

	/** Abgelaufene Anfragen einmal pro Sekunde entfernen und Bescheid geben. */
	public static void tick(MinecraftServer server) {
		if (++tickCounter < 20) return;
		tickCounter = 0;
		if (REQUESTS.isEmpty()) return;
		long now = System.currentTimeMillis();
		Iterator<Map.Entry<UUID, LinkedHashMap<UUID, Request>>> it = REQUESTS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, LinkedHashMap<UUID, Request>> e = it.next();
			Iterator<Request> rit = e.getValue().values().iterator();
			while (rit.hasNext()) {
				Request r = rit.next();
				if (now - r.created() > timeoutMs()) {
					rit.remove();
					ServerPlayerEntity from = server.getPlayerManager().getPlayer(r.from());
					if (from != null) from.sendMessage(Msg.err("Deine TPA-Anfrage ist abgelaufen."));
				}
			}
			if (e.getValue().isEmpty()) it.remove();
		}
	}

	public static void clear(UUID uuid) {
		REQUESTS.remove(uuid);
		REQUESTS.values().forEach(m -> m.remove(uuid));
		REQUESTS.values().removeIf(Map::isEmpty);
	}
}
