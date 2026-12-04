package dev.duzo.players.mixin;

import dev.duzo.players.client.PossessionDisguises;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// HEAD callbacks apply in ascending mixin priority; answer before Quick Skin checks the controller UUID.
@Mixin(value = AvatarRenderer.class, priority = 900)
public abstract class AvatarRendererSkinMixin {
	@Inject(method = "getTextureLocation(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)Lnet/minecraft/resources/Identifier;",
			at = @At("HEAD"), cancellable = true, remap = false)
	private void players$disguiseTexture(AvatarRenderState state, CallbackInfoReturnable<Identifier> cir) {
		// Quick Skin can also replace the texture here, after the render state has its skin.
		var level = Minecraft.getInstance().level;
		if (level == null || !(level.getEntity(state.id) instanceof AbstractClientPlayer player)) return;
		PlayerSkin skin = PossessionDisguises.skinFor(player.getUUID());
		if (skin != null) cir.setReturnValue(skin.body().texturePath());
	}
}
