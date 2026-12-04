package dev.duzo.players.mixin;

import dev.duzo.players.client.PossessionDisguises;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbstractClientPlayer.class, priority = 2100)
public abstract class AbstractClientPlayerSkinMixin {
	@Inject(method = "getSkinTextureLocation", at = @At("HEAD"), cancellable = true)
	private void players$disguiseSkin(CallbackInfoReturnable<ResourceLocation> cir) {
		// Answer before skin mods replace the result with the controller's own skin.
		PossessionDisguises.Skin skin = PossessionDisguises.skinFor(((AbstractClientPlayer) (Object) this).getUUID());
		if (skin != null) cir.setReturnValue(skin.texture());
	}
}
