package dev.communitycore.mixin;

import dev.communitycore.CommunityCore;
import dev.communitycore.util.Names;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zeigt Clan-Tag und Rang-Prefix in der Tab-Liste. */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
	@Inject(method = "getPlayerListName", at = @At("HEAD"), cancellable = true)
	private void communitycore$tabName(CallbackInfoReturnable<Text> cir) {
		if (CommunityCore.server() == null || !CommunityCore.data().config.formatTabList) return;
		cir.setReturnValue(Names.decorated((ServerPlayerEntity) (Object) this));
	}
}
