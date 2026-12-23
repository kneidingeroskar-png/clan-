package dev.communitycore.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.communitycore.util.Msg;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** /ec öffnet die eigene Enderkiste. /ec <spieler> (nur Admins) öffnet die eines anderen. */
public final class EcCommand {
	private EcCommand() {
	}

	public static void register(CommandDispatcher<ServerCommandSource> d) {
		d.register(literal("ec").requires(src -> Msg.can(src, "ec"))
				.executes(ctx -> {
					ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
					open(p, p);
					return 1;
				})
				.then(argument("player", EntityArgumentType.player()).requires(Msg::isAdmin)
						.executes(ctx -> {
							ServerPlayerEntity viewer = ctx.getSource().getPlayerOrThrow();
							ServerPlayerEntity owner = EntityArgumentType.getPlayer(ctx, "player");
							open(viewer, owner);
							return 1;
						})));
	}

	private static void open(ServerPlayerEntity viewer, ServerPlayerEntity owner) throws CommandSyntaxException {
		Text title = viewer == owner
				? Text.translatable("container.enderchest")
				: Text.literal("Enderkiste von " + owner.getName().getString());
		viewer.openHandledScreen(new SimpleNamedScreenHandlerFactory(
				(syncId, inventory, player) -> GenericContainerScreenHandler.createGeneric9x3(syncId, inventory, owner.getEnderChestInventory()),
				title));
	}
}
