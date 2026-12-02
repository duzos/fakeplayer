package dev.duzo.players.entities.goal;

import dev.duzo.players.entities.FakePlayerEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;

import java.util.Comparator;
import java.util.EnumSet;

public class MoveTowardsItemsGoal extends Goal {
	private static final double RANGE = 4.0;
	private final FakePlayerEntity fake;
	private final double speedModifier;
	private ItemEntity item;

	public MoveTowardsItemsGoal(FakePlayerEntity fake, double speedModifier) {
		this.fake = fake;
		this.speedModifier = speedModifier;
		this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	private boolean mayCollect() {
		var target = this.fake.getTarget();
		return (target == null || !target.isAlive())
				&& !this.fake.isMovementManagedByJob() && !this.fake.isRiding() && this.fake.canPickUpLoot();
	}

	private boolean canCollect(ItemEntity candidate) {
		var stack = candidate.getItem();
		return candidate.isAlive() && candidate.onGround() && !candidate.hasPickUpDelay() && !stack.isEmpty()
				&& this.fake.isWithinRestriction(candidate.blockPosition())
				&& this.fake.getItemBySlot(this.fake.getEquipmentSlotForItem(stack)).isEmpty();
	}

	@Override
	public boolean canUse() {
		this.item = null;
		if (!mayCollect()) return false;
		var items = this.fake.level().getEntitiesOfClass(ItemEntity.class,
				this.fake.getBoundingBox().inflate(RANGE), this::canCollect);
		items.sort(Comparator.comparingDouble(this.fake::distanceToSqr));
		for (ItemEntity candidate : items) {
			var path = this.fake.getNavigation().createPath(candidate, 0);
			if (path != null && path.canReach()) {
				this.item = candidate;
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean canContinueToUse() {
		return mayCollect() && this.item != null && canCollect(this.item) && !this.fake.getNavigation().isDone();
	}

	@Override
	public void start() {
		if (this.item != null) this.fake.getNavigation().moveTo(this.item, this.speedModifier);
	}

	@Override
	public void stop() {
		this.item = null;
		this.fake.getNavigation().stop();
	}
}
