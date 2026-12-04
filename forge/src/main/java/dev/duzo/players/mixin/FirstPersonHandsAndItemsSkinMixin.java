package dev.duzo.players.mixin;

import dev.duzo.players.client.PossessionDisguises;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.PlayerSkin;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandsAndItemsSkinMixin {
	// NeoForge's hand renderer takes the skin directly from the avatar state, not the texture getter.
	@Redirect(method = "renderPlayerHand", at = @At(value = "FIELD",
			target = "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;skin:Lnet/minecraft/world/entity/player/PlayerSkin;",
			opcode = Opcodes.GETFIELD), remap = false)
	private PlayerSkin players$possessedHandSkin(AvatarRenderState state) {
		var player = Minecraft.getInstance().player;
		var disguise = player == null ? null : PossessionDisguises.skinFor(player.getUUID());
		return disguise == null ? state.skin : disguise;
	}
}
