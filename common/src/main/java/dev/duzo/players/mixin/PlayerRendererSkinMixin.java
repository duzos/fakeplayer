package dev.duzo.players.mixin;

import dev.duzo.players.client.PossessionDisguises;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// HEAD callbacks apply in ascending mixin priority; answer before Quick Skin checks the controller UUID.
@Mixin(value = PlayerRenderer.class, priority = 900)
public abstract class PlayerRendererSkinMixin {
	@Inject(method = "getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;",
			at = @At("HEAD"), cancellable = true)
	private void players$disguiseTexture(AbstractClientPlayer player, CallbackInfoReturnable<ResourceLocation> cir) {
		// Quick Skin can also replace the texture here, after the render state has its skin.
		PlayerSkin skin = PossessionDisguises.skinFor(player.getUUID());
		if (skin != null) cir.setReturnValue(skin.texture());
	}
}
