package dev.duzo.players.mixin;

import dev.duzo.players.entities.FakePlayerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BaseSpawner.class, remap = false)
public abstract class SpawnerFakePlayerMixin {
	@Shadow(remap = false) private int requiredPlayerRange;

	@Inject(method = "isNearPlayer", at = @At("RETURN"), cancellable = true, remap = false)
	private void players$activateWithFakePlayer(Level level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() || this.requiredPlayerRange <= 0) return;
		// BaseSpawner also backs spawner minecarts. Only modify the block's own spawner.
		if (!(level.getBlockEntity(pos) instanceof SpawnerBlockEntity block) || block.getSpawner() != (Object) this) return;

		Vec3 center = Vec3.atCenterOf(pos);
		double range = this.requiredPlayerRange;
		AABB bounds = AABB.ofSize(center, 2 * range, 2 * range, 2 * range);
		if (!level.getEntitiesOfClass(FakePlayerEntity.class, bounds,
				fake -> fake.isAlive() && fake.distanceToSqr(center.x, center.y, center.z) < range * range).isEmpty()) {
			cir.setReturnValue(true);
		}
	}
}
