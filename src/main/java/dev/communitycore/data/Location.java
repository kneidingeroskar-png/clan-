package dev.communitycore.data;

import net.minecraft.server.network.ServerPlayerEntity;

/** Eine gespeicherte Position (Dimension + Koordinaten + Blickrichtung). */
public class Location {
	public String dimension;
	public double x, y, z;
	public float yaw, pitch;

	public Location() {
	}

	public Location(String dimension, double x, double y, double z, float yaw, float pitch) {
		this.dimension = dimension;
		this.x = x;
		this.y = y;
		this.z = z;
		this.yaw = yaw;
		this.pitch = pitch;
	}

	public static Location of(ServerPlayerEntity player) {
		return new Location(
				player.getEntityWorld().getRegistryKey().getValue().toString(),
				player.getX(), player.getY(), player.getZ(),
				player.getYaw(), player.getPitch());
	}

	public String pretty() {
		String dim = dimension.startsWith("minecraft:") ? dimension.substring(10) : dimension;
		return String.format("%s (%d, %d, %d)", dim, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
	}
}
