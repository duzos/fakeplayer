package dev.duzo.players.mixin;

import dev.duzo.players.client.PossessionDisguises;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Quick Skin on NeoForge can cancel getSkin at HEAD with priority 100.
@Mixin(value = AbstractClientPlayer.class, priority = 90)
public abstract class NeoForgePossessionSkinMixin {
	@Inject(method = "getSkin()Lnet/minecraft/world/entity/player/PlayerSkin;", at = @At("HEAD"), cancellable = true, remap = false)
	private void players$neoDisguiseSkin(CallbackInfoReturnable<PlayerSkin> cir) {
		// Answer before skin mods replace the result with the controller's own skin.
		PlayerSkin skin = PossessionDisguises.skinFor(((AbstractClientPlayer) (Object) this).getUUID());
		if (skin != null) cir.setReturnValue(skin);
	}
}
