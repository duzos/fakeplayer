package dev.duzo.players.mixin;

import dev.duzo.players.config.PlayersConfig;
import dev.duzo.players.entities.FakePlayerEntity;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MonsterFakeTargetMixin {
	@Shadow @Final protected GoalSelector targetSelector;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void players$addFakeTarget(EntityType<? extends Mob> type, Level level, CallbackInfo ci) {
		Mob mob = (Mob) (Object) this;
		if (level.isClientSide() || !(mob instanceof Enemy) || mob instanceof NeutralMob) return;
		// Lower priority than normal player targeting; this never replaces target/retaliation goals.
		this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(mob, FakePlayerEntity.class, 10, true, false,
				(candidate, server) -> PlayersConfig.get().hostileMobsTargetFakes
						&& server.getDifficulty() != Difficulty.PEACEFUL
						&& (!(mob instanceof Spider) || mob.getLightLevelDependentMagicValue() < 0.5F)
						&& candidate.canBeSeenAsEnemy() && !mob.isAlliedTo(candidate)));
	}
}
