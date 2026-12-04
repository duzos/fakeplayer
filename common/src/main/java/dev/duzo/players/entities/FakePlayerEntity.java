package dev.duzo.players.entities;

import com.mojang.serialization.Codec;
import dev.duzo.players.Constants;
import net.minecraft.core.BlockPos;
import dev.duzo.players.api.CustomBindTracker;
import dev.duzo.players.api.InteractionRegistry;
import dev.duzo.players.api.SkinGrabber;
import dev.duzo.players.config.PlayersConfig;
import dev.duzo.players.core.AIMarkerItem;
import dev.duzo.players.core.FPEntities;
import dev.duzo.players.core.FPItems;
import dev.duzo.players.core.FPJobs;
import dev.duzo.players.entities.ai.AIState;
import dev.duzo.players.entities.ai.JobExecutor;
import dev.duzo.players.entities.ai.JobRow;
import dev.duzo.players.entities.ai.JobType;
import dev.duzo.players.entities.ai.requests.SenderAlerts;
import dev.duzo.players.entities.speech.FakeSpeech;
import dev.duzo.players.entities.speech.Verbosity;
import dev.duzo.players.entities.ai.requests.StockKeeper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import dev.duzo.players.entities.ai.RangedWeapon;
import dev.duzo.players.entities.goal.FakeMeleeAttackGoal;
import dev.duzo.players.entities.goal.FakeRangedAttackGoal;
import dev.duzo.players.entities.goal.FollowOwnerGoal;
import dev.duzo.players.entities.goal.IdleLookAtPlayerGoal;
import dev.duzo.players.entities.goal.SleepInBedGoal;
import dev.duzo.players.entities.goal.WatchOwnerGoal;
import dev.duzo.players.entities.goal.JobAwareTemptGoal;
import dev.duzo.players.entities.goal.HumanoidWaterAvoidingRandomStrollGoal;
import dev.duzo.players.entities.goal.MoveTowardsItemsGoal;
import dev.duzo.players.entities.inventory.FakePlayerInventory;
import dev.duzo.players.menu.FakeCrafterMenu;
import dev.duzo.players.menu.FakePlayerMenu;
import dev.duzo.players.menu.FakePlayerMenuProvider;
import dev.duzo.players.platform.Services;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.UUIDUtil;
import dev.duzo.players.entities.possession.PossessionReconciler;
import dev.duzo.players.entities.possession.PossessionManager;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import dev.duzo.players.entities.ai.FakeHurtByTargetGoal;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

import net.minecraft.sounds.SoundEvents;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Predicate;

public class FakePlayerEntity extends PathfinderMob implements CrossbowAttackMob {
	private static final EntityDataAccessor<Integer> PHYSICAL_STATE = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<String> SKIN_NAME = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> SKIN_KEY = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> SKIN_URL = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Boolean> SLIM = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<String> AI_STATE = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.STRING);
	// client-visual-only "what the job is placing" item, drawn in the main hand by the renderer;
	// never affects the real MAINHAND equipment slot and does not need to survive a reload
	private static final EntityDataAccessor<ItemStack> DISPLAY_ITEM = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.ITEM_STACK);
	private static final EntityDataAccessor<Byte> STATUS = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.BYTE);
	/** {@code "<gameTime>|<text>"} of the last public line. Not persisted: a bubble is for the moment it was said. */
	private static final EntityDataAccessor<String> SPEECH = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.STRING);
	// drives the client-side crossbow charging pose; combat state only, never persisted
	private static final EntityDataAccessor<Boolean> CHARGING_CROSSBOW = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> VACANT = SynchedEntityData.defineId(FakePlayerEntity.class, EntityDataSerializers.BOOLEAN);
	private SkinData dataCache;
	private AIState aiCache;
	private Component nameCache;
	private final FakePlayerInventory inventory = new FakePlayerInventory(this);
	private JobExecutor jobExecutor;
	private Identifier jobExecutorJob = FPJobs.NONE_ID;
	private boolean jobExecutorBound;
	// cached with the executor, so the stock check is not a registry lookup per fake per tick
	private boolean jobKeepsStock;
	// counts down rather than matching a tick phase, so a fake that stops ticking for a while
	// resumes its checks instead of skipping every period whose tick it happened to miss
	private int stockCountdown;
	private boolean jobPaused;
	private boolean jobActivePrev;

	public FakePlayerEntity(EntityType<? extends FakePlayerEntity> type, Level level) {
		super(type, level);
		// vanilla's DropChances.DEFAULT only drops equipment ~8.5% of the time; the fake's gear should
		// never be destroyed by death or lava just because it wasn't recently hit by a player.
		for (EquipmentSlot slot : EquipmentSlot.values()) this.setGuaranteedDrop(slot);
	}

	public FakePlayerEntity(Level level) {
		this(FPEntities.FAKE_PLAYER.get(), level);
	}

	private boolean chunkAnchored;
	private final LongSet forcedChunks = new LongOpenHashSet();

	public boolean isChunkAnchored() {
		return chunkAnchored;
	}

	public void setChunkAnchored(boolean anchored) {
		this.chunkAnchored = anchored;
	}

	private static final int REGEN_COMBAT_DELAY = 20 * 10;
	private static final int REGEN_INTERVAL = 20 * 4;
	private int healDelay;

	private void tickNaturalHealing() {
		if (this.isVacant() || this.isUnreconciled() || !this.isAlive()) return;
		var target = this.getTarget();
		if (target != null && target.isAlive()) {
			this.healDelay = REGEN_COMBAT_DELAY;
			return;
		}
		if (this.healDelay > 0 && --this.healDelay > 0) return;
		if (this.getHealth() >= this.getMaxHealth()) return;
		this.heal(1.0F);
		this.healDelay = REGEN_INTERVAL;
	}

	/** Chunks this fake force-loaded and so is responsible for releasing. Mutated by {@link ChunkAnchors}. */
	public LongSet forcedChunks() {
		return forcedChunks;
	}

	@Override
	public void tick() {
		if (!this.reconciled && this.level() instanceof ServerLevel server) {
			PossessionReconciler.reconcile(this, server);
			if (!this.reconciled || this.isRemoved()) return;
		}
		if (this.level() instanceof ServerLevel server) {
			if (PossessionManager.outputPending(server.getServer(), this.getUUID())) return;
			if (this.possessionDeathPending) PossessionManager.completeDeath(this, server);
		}
		super.tick();
		this.updateSwingTime();
		if (this.level() instanceof ServerLevel server) {
			if (chunkAnchored && this.isAlive()) ChunkAnchors.update(server, this);
			this.updateFollowOverridePause();
			this.reconcileBed(server);
			this.tickRiding();
			this.tickJobExecutor(server);
			this.tickNaturalHealing();
		}
	}

	// ---- riding ----

	private static final int ACCIDENTAL_SEAT_GRACE = 20;
	private static final int UNSEATED_GRACE = 20;
	/** Seated on purpose (marker or Create seat): the job waits for it instead of the fake getting off. Saved. */
	private boolean orderedSeat;
	private int accidentalSeatTicks;
	private int unseatedTicks;
	// only a moving contraption (a train carriage) takes its passengers out of loaded chunks and
	// discards them; a fake on a plain create:seat that gets discarded is really gone
	private static boolean isCreateContraption(Entity vehicle) {
		var id = BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType());
		return "create".equals(id.getNamespace()) && id.getPath().contains("contraption");
	}

	private boolean carriedOffByCreate;

	/** Seated in a boat, minecart, seat or anything else that carries passengers. */
	public boolean isRiding() {
		return this.isPassenger();
	}

	public boolean isOrderedSeat() {
		return this.orderedSeat;
	}

	public void setOrderedSeat(boolean ordered) {
		this.orderedSeat = ordered;
		this.unseatedTicks = 0;
	}

	private void tickRiding() {
		carriedOffByCreate = false;
		if (!this.isPassenger()) {
			accidentalSeatTicks = 0;
			// a seat that re-seats its riders (assembling a train) leaves a gap, so the order is only forgotten after a while
			if (orderedSeat && ++unseatedTicks > UNSEATED_GRACE) {
				orderedSeat = false;
				unseatedTicks = 0;
				Constants.traceEvent("seat order lapsed {}", this.getUUID());
			}
			return;
		}
		unseatedTicks = 0;
		if (this.getPhysicalState() == PhysicalState.LAYING) this.setPhysicalState(PhysicalState.STANDING);
		if (orderedSeat || !this.isMovementManagedByJob()) {
			accidentalSeatTicks = 0;
			return;
		}
		if (++accidentalSeatTicks > ACCIDENTAL_SEAT_GRACE) {
			Constants.traceEvent("seat accidental dismount {} from {}", this.getUUID(), this.getVehicle());
			accidentalSeatTicks = 0;
			this.stopRiding();
		}
	}

	@Override
	public void removeVehicle() {
		Entity vehicle = this.getVehicle();
		if (vehicle != null && (this.getRemovalReason() == RemovalReason.DISCARDED || vehicle.getRemovalReason() == RemovalReason.DISCARDED)
				&& isCreateContraption(vehicle)) {
			this.carriedOffByCreate = true;
		}
		super.removeVehicle();
	}

	// setRemoved lets go of the vehicle before onRemoval runs, so "was riding" has to be remembered from removeVehicle
	private boolean discardedAsPassenger(RemovalReason reason) {
		return reason == RemovalReason.DISCARDED && this.carriedOffByCreate;
	}

	// ---- possession ----

	/** Bumped on every possession transition. A copy older than the ledger's is a stale one and is discarded. */
	private long possessionEpoch;
	/** The player whose body this fake's items and health are in, or null. Non-null is what makes this a vacant shell. */
	@Nullable
	private UUID possessedBy;
	/** False until the first server tick has compared this copy with the ledger; nothing may touch the fake before that. */
	private boolean reconciled;
	private boolean possessionDeathPending;

	public void setPossessionDeathPending(boolean pending) { this.possessionDeathPending = pending; }
	/** Set on a copy being thrown away as stale, so its removal does not release things the live fake still owns. */
	private boolean stale;
	private int reconcileCooldown;

	/** The shell of a fake whose items and body are with a possessing player. Synced so renderers can hide it. */
	public boolean isVacant() {
		return this.entityData.get(VACANT);
	}

	public long possessionEpoch() {
		return this.possessionEpoch;
	}

	@Nullable
	public UUID possessedBy() {
		return this.possessedBy;
	}

	public boolean isReconciled() {
		return this.reconciled;
	}

	/** A server-side copy that has not been checked against the ledger yet. Clients never reconcile, so never count as unchecked. */
	public boolean isUnreconciled() {
		return !this.level().isClientSide() && (!this.reconciled || this.possessionDeathPending || (this.level() instanceof ServerLevel server
				&& PossessionManager.outputPending(server.getServer(), this.getUUID())));
	}

	public void markReconciled() {
		this.reconciled = true;
	}

	/** True while a failed ledger write should not be retried yet, so the retry does not log every tick. */
	public boolean reconcileOnCooldown() {
		if (this.reconcileCooldown > 0) {
			this.reconcileCooldown--;
			return true;
		}
		return false;
	}

	public void delayReconcile() {
		this.reconcileCooldown = 100;
	}

	/** Server side. Turns this into the empty shell of a possession. Items must already have been taken out. */
	public void setVacant(UUID possessor, long epoch) {
		this.possessedBy = possessor;
		this.possessionEpoch = epoch;
		this.entityData.set(VACANT, true);
		this.setJobPaused(true);
		this.stopRiding();
		this.getNavigation().stop();
		this.setTarget(null);
		this.setJumping(false);
		this.setZza(0.0F);
		this.setXxa(0.0F);
		this.setDeltaMovement(Vec3.ZERO);
		this.wakeForPossession();
	}

	/** Server side. Gives the fake back to itself; the state is applied after this, since a vacant inventory refuses items. */
	public void clearVacant(long epoch) {
		this.possessedBy = null;
		this.possessionEpoch = epoch;
		this.entityData.set(VACANT, false);
		this.setJobPaused(false);
	}

	/** Server side. Sets the epoch of a fake that is not vacant. */
	public void setPossessionEpoch(long epoch) {
		this.possessionEpoch = epoch;
	}

	/** Throws this copy away without touching what the live fake of the same UUID owns. */
	public void discardStale() {
		this.stale = true;
		this.discard();
	}

	/** A vacant shell cannot be asleep or lying down, as the body that comes back to it has to be able to stand. */
	private void wakeForPossession() {
		this.wakeFromBed();
		if (this.getPhysicalState() != PhysicalState.STANDING) this.setPhysicalState(PhysicalState.STANDING);
	}

	@Override
	public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
		return this.isVacant() || this.isUnreconciled() || super.isInvulnerableTo(level, source);
	}

	@Override
	public boolean isAttackable() {
		return !this.isVacant() && !this.isUnreconciled() && super.isAttackable();
	}

	@Override
	public boolean isPickable() {
		return !this.isVacant() && !this.isUnreconciled() && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return !this.isVacant() && !this.isUnreconciled() && super.isPushable();
	}

	@Override
	public boolean canBeCollidedWith(@Nullable Entity entity) {
		return !this.isVacant() && !this.isUnreconciled() && super.canBeCollidedWith(entity);
	}

	@Override
	public boolean canBeSeenAsEnemy() {
		return !this.isVacant() && !this.isUnreconciled() && super.canBeSeenAsEnemy();
	}

	@Override
	public boolean isNoGravity() {
		return this.isVacant() || super.isNoGravity();
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (this.isVacant() || this.isUnreconciled()) return InteractionResult.PASS;
		return super.interact(player, hand, location);
	}

	@Override
	public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
		if (this.isVacant() && !stack.isEmpty()) return;
		super.setItemSlot(slot, stack);
	}

	// ---- bed ----

	@Nullable
	private BlockPos bedClaim;
	private String bedClaimDim = "";
	private boolean bedReconciled;
	private boolean wokenByDamage;

	@Nullable
	public BlockPos bedClaim() {
		return this.bedClaim;
	}

	public void setBedClaim(BlockPos pos) {
		this.bedClaim = pos.immutable();
		this.bedClaimDim = this.level().dimension().identifier().toString();
	}

	/** True once, if the last bed sleep ended because the fake took damage. Reading it clears it. */
	public boolean consumeWokenByDamage() {
		boolean was = this.wokenByDamage;
		this.wokenByDamage = false;
		return was;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (this.isVacant() || this.isUnreconciled()) return false;
		boolean asleep = this.isBedSleeping();
		if (asleep) this.wokenByDamage = true;
		boolean hurt = super.hurtServer(level, source, amount);
		if (asleep && !hurt) this.wokenByDamage = false;
		if (hurt) this.healDelay = REGEN_COMBAT_DELAY;
		return hurt;
	}

	/** Asleep in a real bed, as opposed to the LAYING pose, which {@link #isSleeping()} also reports. */
	public boolean isBedSleeping() {
		return this.getSleepingPos().isPresent();
	}

	/** Gives the bed's POI ticket back. Safe to call with no claim, twice, or after the bed has gone. */
	public void releaseBedClaim() {
		BlockPos pos = this.bedClaim;
		if (pos == null) return;
		this.bedClaim = null;
		if (this.level() instanceof ServerLevel server) {
			try {
				server.getPoiManager().release(pos);
			} catch (IllegalStateException e) {
				Constants.traceEvent("bed release failed {} at {}: {}", this.getUUID(), pos, e.getMessage());
			}
			Constants.traceEvent("bed release {} at {}", this.getUUID(), pos);
		}
	}

	private void wakeFromBed() {
		if (this.isBedSleeping()) this.stopSleeping();
		this.releaseBedClaim();
	}

	/**
	 * After a reload the claim and sleeping position are both persisted. Keep them only as a matched pair (the goal then
	 * resumes), and drop whichever is left over so neither a ticket nor a bed-bound fake leaks. Also wakes a sleeper
	 * that has been given something to do even if the goal is not running.
	 */
	private void reconcileBed(ServerLevel server) {
		if (!this.bedReconciled) {
			this.bedReconciled = true;
			BlockPos claim = this.bedClaim;
			boolean paired = claim != null && this.getSleepingPos().filter(claim::equals).isPresent();
			if (!paired) {
				if (this.isBedSleeping()) this.stopSleeping();
				this.releaseBedClaim();
			}
		}
		if (this.bedClaim != null && this.isBedSleeping() && (!this.isIdleNow() || !SleepInBedGoal.dark(server, this))) {
			this.wakeFromBed();
		}
	}

	// Pause the running job while the owner is holding a bound marker or has this fake's menu open,
	// so the follow-override goal can take over movement without losing the job.
	private void updateFollowOverridePause() {
		setJobPaused(getFollowOverrideOwner() != null);
	}

	private void tickJobExecutor(ServerLevel level) {
		AIState state = this.getAIState();
		Identifier job = state.jobId();
		if (!jobExecutorBound || !job.equals(jobExecutorJob)) {
			JobType type = FPJobs.get(job);
			// an unresolved job leaves the executor null rather than installing a noop, because a
			// noop serializes an empty tag and flushJobState would overwrite the real JobState on
			// the next save. flushJobState returns early on null, so an absent mod's job survives.
			jobExecutor = type == null ? null : type.createExecutor();
			if (jobExecutor != null) jobExecutor.deserialize(state.jobState());
			jobKeepsStock = type != null && type.rows().contains(JobRow.STOCK);
			jobGraceTicks = type == null ? 0 : type.progressGraceSeconds() * 20;
			// staggered by entity, so a base of fakes bound on the same tick does not run every
			// quartermaster scan on the same tick for ever after
			stockCountdown = 1 + Math.floorMod(this.getUUID().hashCode(), StockKeeper.checkTicks());
			jobExecutorJob = job;
			jobExecutorBound = true;
			jobActivePrev = false;
			resetProblem();
		}
		if (jobExecutor == null) return;
		// onResume/onPause fire on the active edge (start/stop as well as the follow-override pause),
		// so starting a job re-runs the executor from its initial phase.
		boolean active = state.running() && !jobPaused && !(orderedSeat && this.isPassenger());
		if (active != jobActivePrev) {
			if (active) jobExecutor.onResume(this);
			else jobExecutor.onPause(this);
			jobActivePrev = active;
			resetProblem();
		}
		if (active && !this.isRiding()) {
			// before the job runs, and outside the executor, so a job keeps stock by declaring the
			// row rather than by calling this itself. It never blocks: it raises and returns.
			if (jobKeepsStock && --stockCountdown <= 0) {
				stockCountdown = StockKeeper.checkTicks();
				StockKeeper.tick(level, this);
			}
			jobExecutor.tick(level, this);
			this.checkStuck(level);
		}
	}

	/**
	 * Nothing to do and nothing wrong: no job (or the idle job, or a job that is not running), not paused for the
	 * owner, no problem mark, not fighting, not lying down. Reactions are gated on this so a working fake is never
	 * turned away from what it is doing.
	 */
	public boolean isIdleNow() {
		if (this.isVacant() || this.jobPaused || this.getProblem() != FakeProblem.NONE || this.getTarget() != null) return false;
		if (this.getPhysicalState() == PhysicalState.LAYING) return false;
		AIState state = this.getAIState();
		return !state.running() || FPJobs.NONE_ID.equals(state.jobId()) || FPJobs.is(state.jobId(), FPJobs.IDLE);
	}

	public void setJobPaused(boolean paused) {
		this.jobPaused = paused || this.isVacant();
	}

	public boolean isJobPaused() {
		return this.jobPaused;
	}

	/** The item a job wants drawn in the main hand right now, or empty to show the real held item. */
	public ItemStack getDisplayItem() {
		return this.entityData.get(DISPLAY_ITEM);
	}

	public void setDisplayItem(ItemStack stack) {
		this.entityData.set(DISPLAY_ITEM, stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
	}

	private static final double FOLLOW_OWNER_RANGE_SQ = 32.0D * 32.0D;

	@Nullable
	private Player resolveOwnerInRange() {
		AIState state = this.getAIState();
		if (state.ownerUUID() == null) return null;
		Player owner = this.level().getPlayerByUUID(state.ownerUUID());
		if (owner == null || !owner.isAlive() || owner.level() != this.level()) return null;
		return this.distanceToSqr(owner) <= FOLLOW_OWNER_RANGE_SQ ? owner : null;
	}

	// Owner the fake should walk to right now: either the Follow job, or a follow-override
	// (owner holding a marker bound to this fake, or viewing this fake's menu).
	@Nullable
	public Player getFollowTarget() {
		Player owner = resolveOwnerInRange();
		if (owner == null) return null;
		AIState state = this.getAIState();
		boolean jobFollow = state.running() && FPJobs.is(state.jobId(), FPJobs.FOLLOW);
		return (jobFollow || isFollowOverride(owner)) ? owner : null;
	}

	@Nullable
	private Player getFollowOverrideOwner() {
		Player owner = resolveOwnerInRange();
		return (owner != null && isFollowOverride(owner)) ? owner : null;
	}

	// Follow-override: while the owner holds a marker bound to this fake or has its menu open,
	// the fake follows them without changing its job.
	private boolean isFollowOverride(Player owner) {
		return holdsBoundMarker(owner) || hasMenuOpen(owner);
	}

	private boolean holdsBoundMarker(Player owner) {
		return isBoundMarker(owner.getMainHandItem()) || isBoundMarker(owner.getOffhandItem());
	}

	private boolean isBoundMarker(ItemStack stack) {
		return stack.getItem() instanceof AIMarkerItem && this.getUUID().equals(AIMarkerItem.fakeUUID(stack));
	}

	private boolean hasMenuOpen(Player owner) {
		return (owner.containerMenu instanceof FakePlayerMenu menu && menu.getEntity() == this)
				|| (owner.containerMenu instanceof FakeCrafterMenu craft && craft.fake() == this);
	}

	public boolean isMovementManagedByJob() {
		AIState state = this.getAIState();
		if (!state.running() || jobPaused) return false;
		return !FPJobs.NONE_ID.equals(state.jobId());
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (this.isVacant() || this.isUnreconciled()) return InteractionResult.PASS;
		if (hand != InteractionHand.MAIN_HAND) {
			return super.mobInteract(player, hand);
		}

		if (!player.level().isClientSide() && this.bedClaim != null) this.wakeFromBed();

		// a client that has bound the open-menu key opens the menu with that instead, leaving right-click
		// free for other mods that claim it
		if (player.isShiftKeyDown() && !CustomBindTracker.hasCustomBind(player)) {
			if (!player.level().isClientSide()) {
				Services.COMMON_REGISTRY.openMenu(
						(ServerPlayer) player,
						new FakePlayerMenuProvider(this),
						buf -> buf.writeInt(this.getId())
				);
			}
			return InteractionResult.SUCCESS;
		}

		if (!player.level().isClientSide()) {
			return InteractionRegistry.INSTANCE.get(player.getItemInHand(hand).getItem()).run((ServerPlayer) player, this);
		}

		if (player.getItemInHand(hand).getItem() instanceof dev.duzo.players.core.PossessionLinkItem) return InteractionResult.SUCCESS;
		return super.mobInteract(player, hand);
	}

	// ---- ranged combat ----

	/** The hand holding a ranged weapon this fake can actually fight with right now, or null. */
	@Nullable
	public InteractionHand getUsableRangedHand() {
		// both hands, so an empty bow in the main hand does not hide a usable trident in the offhand
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack weapon = this.getItemInHand(hand);
			RangedWeapon kind = RangedWeapon.of(weapon);
			if (kind != null && this.hasAmmoFor(kind, weapon)) return hand;
		}
		return null;
	}

	@Nullable
	public RangedWeapon getUsableRangedWeapon() {
		InteractionHand hand = this.getUsableRangedHand();
		return hand == null ? null : RangedWeapon.of(this.getItemInHand(hand));
	}

	private boolean hasAmmoFor(RangedWeapon kind, ItemStack weapon) {
		if (kind == RangedWeapon.TRIDENT) return true;
		// a loaded crossbow already holds its bolt: vanilla moves the arrow out of the inventory when charging
		// completes, tens of ticks before the shot, so requiring inventory ammo here stranded the last arrow
		if (kind == RangedWeapon.CROSSBOW && CrossbowItem.isCharged(weapon)) return true;
		return !this.getProjectile(weapon).isEmpty();
	}

	/** Whether a combat goal may drive movement, or a working job is actively pathing and must not be fought. */
	public boolean allowsCombatMovement() {
		// the Guard job yields navigation to its target, so combat is free to take over there
		return !this.isMovementManagedByJob() || FPJobs.is(this.getAIState().jobId(), FPJobs.GUARD);
	}

	// Ammunition comes out of the fake's own inventory, so it runs dry like a player rather than
	// shooting for free like a skeleton. Hands are checked first so an offhand quiver still works.
	@Override
	public ItemStack getProjectile(ItemStack weapon) {
		Predicate<ItemStack> accepts = RangedWeapon.ammo(weapon);

		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack held = this.getItemInHand(hand);
			if (!held.isEmpty() && accepts.test(held)) return held;
		}

		for (int slot = 0; slot < this.inventory.getContainerSize(); slot++) {
			ItemStack stack = this.inventory.getItem(slot);
			if (!stack.isEmpty() && accepts.test(stack)) return stack;
		}

		return ItemStack.EMPTY;
	}

	@Override
	public void performRangedAttack(LivingEntity target, float velocity) {
		if (!(this.level() instanceof ServerLevel server)) return;

		InteractionHand hand = this.getUsableRangedHand();
		if (hand == null) return;

		ItemStack weapon = this.getItemInHand(hand);
		RangedWeapon kind = RangedWeapon.of(weapon);
		if (kind == null) return;

		if (kind == RangedWeapon.TRIDENT) {
			this.throwTrident(server, target, weapon, hand);
			return;
		}

		// the goal fires crossbows through performCrossbowAttack; only reachable if something else asks
		if (kind == RangedWeapon.CROSSBOW) {
			this.performCrossbowAttack(this, velocity);
			return;
		}

		ItemStack ammo = this.getProjectile(weapon);
		if (ammo.isEmpty()) return;

		AbstractArrow arrow = ProjectileUtil.getMobArrow(this, ammo.copyWithCount(1), velocity, weapon);
		// the fake paid for this arrow out of its inventory, so let it be picked back up
		arrow.pickup = AbstractArrow.Pickup.ALLOWED;
		this.shootAt(server, target, arrow, ammo);
		ammo.shrink(1);
		this.inventory.setChanged();
		weapon.hurtAndBreak(1, this, hand);
		this.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
	}

	// A thrown trident is not recoverable, so the held one is only damaged rather than consumed. Making the
	// copy pickup-able instead would hand the thrower a second trident every throw.
	private void throwTrident(ServerLevel server, LivingEntity target, ItemStack weapon, InteractionHand hand) {
		ThrownTrident trident = new ThrownTrident(server, this, weapon.copyWithCount(1));
		trident.pickup = AbstractArrow.Pickup.DISALLOWED;
		this.shootAt(server, target, trident, weapon);
		weapon.hurtAndBreak(1, this, hand);
		this.playSound(SoundEvents.DROWNED_SHOOT, 1.0F, 1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
	}

	// Same lob and same difficulty-scaled inaccuracy vanilla's skeleton uses.
	private void shootAt(ServerLevel server, LivingEntity target, AbstractArrow projectile, ItemStack from) {
		double dx = target.getX() - this.getX();
		double dy = target.getY(0.3333333333333333D) - projectile.getY();
		double dz = target.getZ() - this.getZ();
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		Projectile.spawnProjectileUsingShoot(projectile, server, from, dx, dy + horizontal * 0.20000000298023224D, dz,
				1.6F, 14 - server.getDifficulty().getId() * 4);
	}

	@Override
	public void setChargingCrossbow(boolean charging) {
		this.entityData.set(CHARGING_CROSSBOW, charging);
	}

	public boolean isChargingCrossbow() {
		return this.entityData.get(CHARGING_CROSSBOW);
	}

	@Override
	public void onCrossbowAttackPerformed() {
		this.noActionTime = 0;
	}

	public static AttributeSupplier.Builder getHumanoidAttributes() {
		PlayersConfig config = PlayersConfig.get();
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, config.maxHealth)
				.add(Attributes.MOVEMENT_SPEED, config.movementSpeed)
				.add(Attributes.ATTACK_DAMAGE, config.attackDamage)
				.add(Attributes.TEMPT_RANGE)
				.add(Attributes.FOLLOW_RANGE, Math.max(16.0, Math.min(2048.0, config.pathRange)));
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(7, new HumanoidWaterAvoidingRandomStrollGoal(this, 1.0D));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		// both only run while idle, see isIdleNow; the owner is watched before a stranger, and both before random glances
		this.goalSelector.addGoal(5, new WatchOwnerGoal(this));
		this.goalSelector.addGoal(2, new SleepInBedGoal(this));
		this.goalSelector.addGoal(6, new IdleLookAtPlayerGoal(this, 6.0F));
		this.goalSelector.addGoal(5, new OpenDoorGoal(this, true));
		this.targetSelector.addGoal(1, new FakeHurtByTargetGoal(this));
		this.goalSelector.addGoal(3, new FakeMeleeAttackGoal(this, 1.5D, true));
		this.goalSelector.addGoal(4, new MoveTowardsItemsGoal(this, 1.0D));
		this.goalSelector.addGoal(1, new FakeRangedAttackGoal(this, 1.0D, 15.0F));
		this.goalSelector.addGoal(1, new JobAwareTemptGoal(this, 1.0D, Ingredient.of(Items.REDSTONE_BLOCK, Items.REDSTONE_TORCH), false));
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(0, new FollowOwnerGoal(this));
	}

	@Override
	protected PathNavigation createNavigation(Level level) {
		GroundPathNavigation navigator = new GroundPathNavigation(this, level);
		navigator.setCanFloat(true);
		navigator.setCanOpenDoors(true);
		return navigator;
	}

	@Override
	public void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);

		output.putInt("State", this.getPhysicalState().ordinal());
		if (this.healDelay > 0) output.putInt("HealDelay", this.healDelay);
		SkinData skin = this.getSkinData();
		ValueOutput skinOut = output.child("SkinData");
		skinOut.putString("Name", skin.name());
		skinOut.putString("Key", skin.key());
		skinOut.putString("Url", skin.url());
		output.putBoolean("Slim", this.isSlim());
		this.flushJobState();
		output.putString("AIState", this.entityData.get(AI_STATE));
		if (chunkAnchored) output.putBoolean("ChunkAnchor", true);
		if (orderedSeat) output.putBoolean("OrderedSeat", true);
		if (bedClaim != null) {
			output.store("BedClaim", BlockPos.CODEC, bedClaim);
			output.putString("BedClaimDim", bedClaimDim);
		}
		if (!forcedChunks.isEmpty()) {
			output.store("ForcedChunks", Codec.LONG.listOf(), new ArrayList<>(forcedChunks));
			output.putString("ForcedDim", this.level().dimension().identifier().toString());
		}
		this.inventory.storeAsItemList(output.list("Inventory", net.minecraft.world.item.ItemStack.OPTIONAL_CODEC));
		if (this.possessionEpoch != 0L) output.putLong("PossessionEpoch", this.possessionEpoch);
		if (this.possessionDeathPending) output.putBoolean("PossessionDeathPending", true);
		if (this.possessedBy != null) output.store("PossessedBy", UUIDUtil.CODEC, this.possessedBy);
		// Persist configured flags, not the temporary vacancy/pose overrides seen by vanilla.
		output.putBoolean("NoAI", super.isNoAi());
		output.putBoolean("NoGravity", super.isNoGravity());
	}

	/**
	 * The live executor, or null if this fake has not ticked its job yet. Never use this to decide
	 * whether another fake is alive or assigned: it is null for a whole tick after a reload and
	 * entity tick order is arbitrary. Read AIState for that.
	 */
	@Nullable
	public JobExecutor activeJobExecutor() {
		return this.jobExecutor;
	}

	/**
	 * Runs from setRemoved, so it covers every removal path including teleportCrossDimension, which
	 * bypasses remove(). On CHANGED_DIMENSION level() is still the old level, so anything keyed on it
	 * is released in the right place.
	 */
	@Override
	public void onRemoval(RemovalReason reason) {
		if (this.stale) {
			super.onRemoval(reason);
			return;
		}
		if (this.level() instanceof ServerLevel server) {
			// a seat leaving loaded chunks (a Create train) discards its riders, but they are only away, not gone
			boolean unload = reason == RemovalReason.UNLOADED_TO_CHUNK || this.discardedAsPassenger(reason);
			// an unload keeps the claim, which is saved and reconciled on the next load; anything else frees the bed
			if (!unload) this.releaseBedClaim();
			if (unload) {
				// chunks stay forced so the fake loads again after a restart
				ChunkAnchors.unloaded(this);
			} else {
				ChunkAnchors.release(server, this);
			}
			// bounded cache: a rebuilt index costs one rescan, so only drop it when the fake is gone or left the level
			if (!unload && (reason.shouldDestroy() || reason == RemovalReason.CHANGED_DIMENSION)) {
				dev.duzo.players.entities.ai.requests.PoolIndex.forget(server, this.getUUID());
			}
			// server thread only, and only when the fake is really gone
			if (!unload && reason.shouldDestroy()) {
				dev.duzo.players.entities.ai.requests.SenderAlerts.forget(this.getUUID());
				dev.duzo.players.entities.ai.claims.WorkClaims.releaseAll(this.getUUID());
			}
		}
		super.onRemoval(reason);
	}

	public void flushJobState() {
		if (jobExecutor == null) return;
		CompoundTag tag = jobExecutor.serialize();
		final CompoundTag finalTag = tag == null ? new CompoundTag() : tag;
		this.mutateAIState(s -> s.setJobState(finalTag));
	}

	public void resetJobExecutor() {
		// run the pause path before discarding the executor - otherwise stopping the job never fires
		// onPause and any cleanup it does never happens. Flush after onPause runs so the persisted
		// state reflects what onPause just did, not the stale mid-job state.
		if (this.jobExecutor != null) {
			this.jobExecutor.onPause(this);
			this.flushJobState();
		}
		this.jobExecutor = null;
		this.jobExecutorBound = false;
		this.jobExecutorJob = FPJobs.NONE_ID;
		this.jobKeepsStock = false;
		this.jobActivePrev = false;
	}

	@Override
	public void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.healDelay = Math.clamp(input.getIntOr("HealDelay", REGEN_INTERVAL), 0, REGEN_COMBAT_DELAY);

		// super's read unconditionally replaces dropChances with the default (~8.5%) when the save
		// predates guaranteed drops, and addAdditionalSaveData only writes the key when non-default,
		// so it never self-heals; re-apply the guarantee every load instead.
		for (EquipmentSlot slot : EquipmentSlot.values()) this.setGuaranteedDrop(slot);

		this.bedClaim = input.read("BedClaim", BlockPos.CODEC).orElse(null);
		this.bedClaimDim = input.getStringOr("BedClaimDim", "");
		// a claim copied across by a dimension change names a bed in the other dimension; the original releases it
		if (this.bedClaim != null && !this.bedClaimDim.equals(this.level().dimension().identifier().toString())) {
			this.bedClaim = null;
		}
		this.bedReconciled = false;
		this.chunkAnchored = input.getBooleanOr("ChunkAnchor", false);
		this.orderedSeat = input.getBooleanOr("OrderedSeat", false);
		this.forcedChunks.clear();
		// a list recorded in another dimension (copied across by a dimension change) is not ours to unforce here
		if (input.getStringOr("ForcedDim", "").equals(this.level().dimension().identifier().toString())) {
			input.read("ForcedChunks", Codec.LONG.listOf()).ifPresent(this.forcedChunks::addAll);
		}
		this.dataCache = null;
		this.aiCache = null;
		this.nameCache = null;
		this.entityData.set(PHYSICAL_STATE, input.getIntOr("State", 0));
		ValueInput skinIn = input.childOrEmpty("SkinData");
		String name = skinIn.getStringOr("Name", "");
		SkinData skin;
		if (name.isEmpty()) {
			skin = new SkinData(PlayersConfig.get().defaultSkin);
		} else {
			String key = skinIn.getStringOr("Key", "");
			String url = skinIn.getStringOr("Url", "");
			skin = (key.isEmpty() || url.isEmpty()) ? new SkinData(name) : new SkinData(name, key, url);
		}
		this.applySkin(skin);
		this.entityData.set(SLIM, input.getBooleanOr("Slim", false));
		String aiSnbt = input.getStringOr("AIState", "");
		if (!aiSnbt.isEmpty()) this.entityData.set(AI_STATE, aiSnbt);
		input.list("Inventory", net.minecraft.world.item.ItemStack.OPTIONAL_CODEC).ifPresent(this.inventory::fromItemList);
		this.possessionEpoch = input.getLongOr("PossessionEpoch", 0L);
		this.possessionDeathPending = input.getBooleanOr("PossessionDeathPending", false);
		this.possessedBy = input.read("PossessedBy", UUIDUtil.CODEC).orElse(null);
		this.entityData.set(VACANT, this.possessedBy != null);
		this.reconciled = false;
	}

	public FakePlayerInventory getInventory() {
		return inventory;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
		super.onSyncedDataUpdated(data);

		if (SKIN_NAME.equals(data) || SKIN_KEY.equals(data) || SKIN_URL.equals(data)) {
			this.dataCache = null;
			this.nameCache = null;
		} else if (AI_STATE.equals(data)) {
			this.aiCache = null;
		} else if (SPEECH.equals(data) && this.level().isClientSide()) {
			this.bufferSpeech(this.entityData.get(SPEECH));
		}
	}

	private static final int SPEECH_BUFFER = 8;
	/** Synced to every tracker, so a long line is cut rather than sent whole. */
	private static final int SPEECH_MAX_CHARS = 256;
	// a line this old when it arrives is the initial sync of a fake that spoke long ago, not news
	private static final long SPEECH_STALE_TICKS = 100L;

	private final java.util.ArrayDeque<SpeechLine> speechLines = new java.util.ArrayDeque<>();

	/** A line as the client saw it arrive, for the bubble renderer. Plain data: no client classes here. */
	public record SpeechLine(long tick, String text) {}

	/** Client side only. Oldest first. The renderer owns expiry. */
	public java.util.Deque<SpeechLine> speechLines() {
		return this.speechLines;
	}

	private void bufferSpeech(String raw) {
		int bar = raw.indexOf('|');
		if (bar < 0) return;
		long now = this.level().getGameTime();
		try {
			if (now - Long.parseLong(raw.substring(0, bar)) > SPEECH_STALE_TICKS) return;
		} catch (NumberFormatException e) {
			return;
		}
		String text = raw.substring(bar + 1);
		if (text.isEmpty()) return;
		this.speechLines.addLast(new SpeechLine(now, text));
		while (this.speechLines.size() > SPEECH_BUFFER) this.speechLines.removeFirst();
	}

	/** The problem mark to draw, synced. Never persisted: a job that is still blocked after a reload reports it again. */
	public FakeProblem getProblem() {
		return FakeProblem.byId(this.entityData.get(STATUS));
	}

	/** Server side: something is wrong with the running job. Replaces any earlier problem. */
	public void reportProblem(FakeProblem problem) {
		if (this.level().isClientSide()) return;
		FakeProblem old = this.getProblem();
		if (old == problem) return;
		this.entityData.set(STATUS, (byte) problem.ordinal());
		if (problem == FakeProblem.NONE) this.lastProgressTick = this.level().getGameTime();
		Constants.traceEvent("status {} {} -> {}", this.getUUID(), old, problem);
	}

	/** Server side: the job it was blocked on is moving again. Leaves a stuck mark alone, which only progress clears. */
	public void clearProblem() {
		FakeProblem old = this.getProblem();
		if (old != FakeProblem.NONE && old != FakeProblem.STUCK) this.reportProblem(FakeProblem.NONE);
	}

	/** Server side: the job was stopped, paused or replaced, so no problem carries over and the stuck timer restarts. */
	private void resetProblem() {
		this.reportProblem(FakeProblem.NONE);
		this.restartProgressTimer();
	}

	private long lastProgressTick;
	private long lastCheckTick;
	private Vec3 lastProgressPos = Vec3.ZERO;
	private int jobGraceTicks;

	private void restartProgressTimer() {
		this.lastProgressTick = this.level().getGameTime();
		this.lastProgressPos = this.position();
	}

	/**
	 * Server side: the running job just did something real (mined, placed, moved items, crafted, caught, delivered).
	 * Restarts the stuck timer and clears any problem mark, which that progress proves is over.
	 */
	public void markProgress() {
		if (this.level().isClientSide()) return;
		this.restartProgressTimer();
		if (this.getProblem() == FakeProblem.STUCK) {
			FakeSpeech.clear(this, "stuck");
			SenderAlerts.clear(this, "stuck");
		}
		this.reportProblem(FakeProblem.NONE);
	}

	/** Server side: the job is legitimately waiting for work (empty source, crops growing), so that is not being stuck. */
	public void markIdle() {
		if (this.level().isClientSide()) return;
		this.restartProgressTimer();
		if (this.getProblem() == FakeProblem.STUCK) {
			FakeSpeech.clear(this, "stuck");
			SenderAlerts.clear(this, "stuck");
			this.reportProblem(FakeProblem.NONE);
		}
	}

	/**
	 * Flags a job that is meant to be working but has not progressed for its grace period. A fake that is
	 * travelling is not counted as stuck, since a long walk back to a chest is work no job reports as progress.
	 */
	private void checkStuck(ServerLevel level) {
		if (this.jobGraceTicks <= 0 || this.getProblem() != FakeProblem.NONE) return;
		long now = level.getGameTime();
		long sinceCheck = now - this.lastCheckTick;
		this.lastCheckTick = now;
		if (sinceCheck > 1L) this.lastProgressTick = now; // not ticked for a while: that time was not spent stuck
		if (this.position().distanceToSqr(this.lastProgressPos) >= TRAVEL_COUNTS_SQ) {
			this.lastProgressPos = this.position();
			this.lastProgressTick = now;
			return;
		}
		if (now < this.lastProgressTick) { // a clock that moved backwards must not read as stuck
			this.lastProgressTick = now;
			return;
		}
		long idle = now - this.lastProgressTick;
		if (idle <= this.jobGraceTicks) return;
		Constants.traceEvent("stuck {} job={} noProgressFor={}s", this.getUUID(), this.getAIState().jobId(), idle / 20L);
		this.reportProblem(FakeProblem.STUCK);
		FakeSpeech.say(this, Verbosity.NORMAL, "stuck", "I'm stuck");
		SenderAlerts.alert(level, this, "stuck", "has made no progress for " + (idle / 20L) + " seconds");
	}

	private static final double TRAVEL_COUNTS_SQ = 4.0D * 4.0D;

	/** Server side: show a line above this fake. Callers go through FakeSpeech, which gates and rate limits. */
	public void speak(String text) {
		if (this.level().isClientSide()) return;
		if (text.length() > SPEECH_MAX_CHARS) text = text.substring(0, SPEECH_MAX_CHARS);
		this.entityData.set(SPEECH, this.level().getGameTime() + "|" + text);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);

		SkinData defaultSkin = new SkinData(PlayersConfig.get().defaultSkin);
		builder.define(PHYSICAL_STATE, 0);
		builder.define(SKIN_NAME, defaultSkin.name());
		builder.define(SKIN_KEY, defaultSkin.key());
		builder.define(SKIN_URL, defaultSkin.url());
		builder.define(SLIM, false);
		builder.define(AI_STATE, new AIState().toNbt().toString());
		builder.define(DISPLAY_ITEM, ItemStack.EMPTY);
		builder.define(SPEECH, "");
		builder.define(STATUS, (byte) 0);
		builder.define(CHARGING_CROSSBOW, false);
		builder.define(VACANT, false);
	}

	private void applySkin(SkinData skin) {
		this.entityData.set(SKIN_NAME, skin.name());
		this.entityData.set(SKIN_KEY, skin.key());
		this.entityData.set(SKIN_URL, skin.url());
		this.dataCache = skin;
	}

	@Override
	public boolean canPickUpLoot() {
		return !this.isVacant();
	}

	// Let the fake pick up loot into empty slots (armor it lacks, an empty hand) but never swap out gear
	// it's already holding/wearing for whatever it walks over - MoveTowardsItemsGoal/JobHelpers.vacuum
	// handle deliberate collection into the inventory separately and don't go through this hook.
	@Override
	protected boolean canReplaceCurrentItem(ItemStack candidate, ItemStack existing, EquipmentSlot slot) {
		return existing.isEmpty();
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return !this.isVacant() && !PlayersConfig.get().persistFakePlayers;
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean dropExperience) {
		super.dropCustomDeathLoot(level, source, dropExperience);

		Containers.dropContents(this.level(), this, this.inventory);
		if (chunkAnchored) {
			chunkAnchored = false;
			this.spawnAtLocation(level, FPItems.CHUNK_ANCHOR.get().getDefaultInstance());
		}

		ItemStack egg = FPItems.PLAYER_EGG.get().getDefaultInstance();
		egg.set(DataComponents.CUSTOM_NAME, this.getCustomName());
		this.spawnAtLocation(level, egg);
	}

	public PhysicalState getPhysicalState() {
		return PhysicalState.values()[this.entityData.get(PHYSICAL_STATE)];
	}

	public void setPhysicalState(PhysicalState state) {
		this.entityData.set(PHYSICAL_STATE, state.ordinal());
	}

	public boolean isSitting() {
		return this.getPhysicalState() == PhysicalState.SITTING;
	}

	public boolean isStanding() {
		return this.getPhysicalState() == PhysicalState.STANDING;
	}

	@Override
	public boolean hasPose(Pose pose) {
		if (pose == Pose.SLEEPING) {
			return this.getPhysicalState() == PhysicalState.LAYING;
		}

		return super.hasPose(pose);
	}

	@Override
	public boolean isNoAi() {
		if (this.isVacant()) return true;
		return super.isNoAi() || this.getPhysicalState() == PhysicalState.LAYING;
	}

	@Override
	protected boolean isImmobile() {
		// as for a player: asleep in a bed the move control must not walk on, or the fake slides off the bed
		return super.isImmobile() || this.isBedSleeping();
	}

	@Override
	public boolean isSleeping() {
		return super.isSleeping() || this.getPhysicalState() == PhysicalState.LAYING;
	}

	@Override
	public @Nullable Component getCustomName() {
		if (nameCache == null) {
			nameCache = Component.literal(this.getSkinData().name());
		}
		return nameCache;
	}

	@Override
	public void setCustomName(@Nullable Component component) {
		super.setCustomName(component);

		if (component == null) {
			this.setSkin(PlayersConfig.get().defaultSkin);
			return;
		}
		this.setSkin(component.getString());
	}

	public void setNameWithoutSkin(@Nullable Component component) {
		super.setCustomName(component);
		String name = component == null ? PlayersConfig.get().defaultSkin : component.getString();
		this.setSkin(this.getSkinData().withName(name));
		this.nameCache = null;
	}

	public Identifier getSkin() {
		return this.getSkinData().getSkin();
	}

	public void setSkin(SkinData skin) {
		this.applySkin(skin);
	}

	public void setSkin(String username) {
		this.setSkin(new SkinData(username));
	}

	public SkinData getSkinData() {
		if (dataCache == null) {
			dataCache = new SkinData(
				this.entityData.get(SKIN_NAME),
				this.entityData.get(SKIN_KEY),
				this.entityData.get(SKIN_URL)
			);
		}

		return dataCache;
	}

	public boolean isSlim() {
		return this.entityData.get(SLIM);
	}

	public void setSlim(boolean val) {
		this.entityData.set(SLIM, val);
	}

	public AIState getAIState() {
		if (aiCache == null) {
			aiCache = AIState.fromNbt(parseAiSnbt(this.entityData.get(AI_STATE)));
		}
		return aiCache;
	}

	// AI_STATE is a synced string, and EntityDataSerializers.STRING is capped at 32767 chars.
	// Overflowing it throws while encoding the entity-data packet, after the value is already
	// stored, which disconnects every tracking client with no way back. Refuse the write instead.
	private static final int AI_STATE_MAX_CHARS = 30000;

	/** @return false when the state was too large to sync and was therefore not stored. */
	public boolean setAIState(AIState state) {
		String snbt = state.toNbt().toString();
		if (snbt.length() > AI_STATE_MAX_CHARS) {
			Constants.LOG.error("Refusing to store a {}-char AIState for {}: over the {} sync limit",
					snbt.length(), this.getUUID(), AI_STATE_MAX_CHARS);
			// callers that mutated the cached object in place must not keep reading it back
			this.aiCache = null;
			return false;
		}
		this.entityData.set(AI_STATE, snbt);
		this.aiCache = state;
		return true;
	}

	/** @return false when the mutated state was too large to sync and was therefore discarded. */
	public boolean mutateAIState(java.util.function.Consumer<AIState> mutator) {
		AIState state = AIState.fromNbt(parseAiSnbt(this.entityData.get(AI_STATE)));
		mutator.accept(state);
		return setAIState(state);
	}

	private static CompoundTag parseAiSnbt(String snbt) {
		if (snbt == null || snbt.isEmpty()) return new CompoundTag();
		try {
			return net.minecraft.nbt.TagParser.parseCompoundFully(snbt);
		} catch (Exception e) {
			return new CompoundTag();
		}
	}

	public void sendChat(String message) {
		if (this.level().isClientSide()) return;

		this.level().getServer().getPlayerList().broadcastChatMessage(PlayerChatMessage.system(message), this.createCommandSourceStackForNameResolution((net.minecraft.server.level.ServerLevel) this.level()), ChatType.bind(ChatType.CHAT, this));
	}

	/** Same {@code <name> message} line as {@link #sendChat}, but only {@code to} sees it. */
	public void sendChatTo(ServerPlayer to, String message) {
		if (this.level().isClientSide()) return;

		to.sendChatMessage(OutgoingChatMessage.create(PlayerChatMessage.system(message)), false, ChatType.bind(ChatType.CHAT, this));
	}


	public enum PhysicalState {
		STANDING,
		SITTING,
		LAYING
	}

	public record SkinData(String name, String key, String url) {
		public SkinData(String username) {
			this(username, username, SkinGrabber.SKIN_URL + username);
		}

		public Identifier getSkin() {
			return SkinGrabber.INSTANCE.getSkinOrDownload(this.key, this.url);
		}

		public SkinData withName(String name) {
			return new SkinData(name, this.key, this.url);
		}

		public SkinData withKey(String key) {
			return new SkinData(this.name, key, this.url);
		}

		public SkinData withUrl(String url) {
			return new SkinData(this.name, this.key, url);
		}
	}
}
