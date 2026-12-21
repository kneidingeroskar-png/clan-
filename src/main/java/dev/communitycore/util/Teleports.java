package dev.communitycore.util;

import dev.communitycore.CommunityCore;
import dev.communitycore.data.Location;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Teleports mit Wartezeit, die bei Bewegung abgebrochen werden. */
public final class Teleports {
	private Teleports() {
	}

	private static final class Pending {
		final Supplier<Location> target;
		final String label;
		final double x, y, z;
		int ticksLeft;

		Pending(ServerPlayerEntity p, Supplier<Location> target, String label, int ticks) {
			this.target = target;
			this.label = label;
			this.x = p.getX();
			this.y = p.getY();
			this.z = p.getZ();
			this.ticksLeft = ticks;
		}
	}

	private static final Map<UUID, Pending> PENDING = new HashMap<>();

	/**
	 * Startet einen Teleport. Das Ziel wird erst am Ende der Wartezeit abgefragt
	 * (wichtig bei TPA, falls sich der Zielspieler bewegt). Liefert der Supplier null, wird abgebrochen.
	 */
	public static void start(ServerPlayerEntity player, Supplier<Location> target, String label) {
		int delay = Math.max(0, CommunityCore.data().config.teleportDelaySeconds);
		if (delay == 0) {
			Location loc = target.get();
			if (loc == null) {
				player.sendMessage(Msg.err("Teleport abgebrochen: Ziel nicht mehr verfügbar."));
			} else if (teleport(player, loc)) {
				player.sendMessage(Msg.ok("Teleportiert: ").append(Msg.hl(label)));
			}
			return;
		}
		PENDING.put(player.getUuid(), new Pending(player, target, label, delay * 20));
		player.sendMessage(Msg.info("Teleport zu ").append(Msg.hl(label)).append(Msg.info(" in " + delay + " Sekunden. Nicht bewegen!")));
	}

	public static void cancel(UUID uuid) {
		PENDING.remove(uuid);
	}

	public static void tick(MinecraftServer server) {
		if (PENDING.isEmpty()) return;
		Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Pending> e = it.next();
			ServerPlayerEntity p = server.getPlayerManager().getPlayer(e.getKey());
			Pending pending = e.getValue();
			if (p == null || !p.isAlive()) {
				it.remove();
				continue;
			}
			if (p.squaredDistanceTo(pending.x, pending.y, pending.z) > 0.5) {
				it.remove();
				p.sendMessage(Msg.err("Teleport abgebrochen, weil du dich bewegt hast."));
				continue;
			}
			if (--pending.ticksLeft > 0) continue;
			it.remove();
			Location loc = pending.target.get();
			if (loc == null) {
				p.sendMessage(Msg.err("Teleport abgebrochen: Ziel nicht mehr verfügbar."));
			} else if (teleport(p, loc)) {
				p.sendMessage(Msg.ok("Teleportiert: ").append(Msg.hl(pending.label)));
			}
		}
	}

	/** Sofortiger Teleport. */
	public static boolean teleport(ServerPlayerEntity player, Location loc) {
		Identifier id = Identifier.tryParse(loc.dimension);
		ServerWorld world = id == null ? null : CommunityCore.server().getWorld(RegistryKey.of(RegistryKeys.WORLD, id));
		if (world == null) {
			player.sendMessage(Msg.err("Die Dimension " + loc.dimension + " existiert nicht (mehr)."));
			return false;
		}
		return player.teleport(world, loc.x, loc.y, loc.z, Set.of(), loc.yaw, loc.pitch, true);
	}
}
