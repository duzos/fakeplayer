package dev.duzo.players.core;

import dev.duzo.players.config.PlayersConfig;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.entities.ai.GuardJobExecutor;
import dev.duzo.players.entities.ai.JobHelpers;
import dev.duzo.players.entities.ai.builder.BuildPlan;
import dev.duzo.players.entities.ai.builder.BuildReport;
import dev.duzo.players.entities.ai.builder.BuilderParams;
import dev.duzo.players.entities.ai.builder.SchematicStore;
import dev.duzo.players.entities.ai.requests.PoolIndex;
import dev.duzo.players.entities.ai.requests.StoragePool;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.commands.Commands;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class AIMarkerItem extends Item {
	public static final byte PURPOSE_WAYPOINT = 0;
	public static final byte PURPOSE_REGION = 1;
	public static final byte PURPOSE_CHEST_PICKER = 2;
	public static final byte PURPOSE_POOL = 3;
	public static final byte PURPOSE_ANCHOR = 4;

	public static final byte CHEST_SLOT_DEPOSIT = 0;
	public static final byte CHEST_SLOT_SOURCE = 1;

	public static final long SESSION_TICKS = 90L * 20L;
	public static final double SESSION_RANGE = 32.0D;
	public static final double SESSION_RANGE_SQ = SESSION_RANGE * SESSION_RANGE;

	private static final String TAG_FAKE = "FakePlayerUUID";
	private static final String TAG_OWNER = "OwnerUUID";
	private static final String TAG_PURPOSE = "Purpose";
	private static final String TAG_EXPIRES = "ExpiresAt";
	private static final String TAG_REGION_A = "RegionA";
	private static final String TAG_CHEST_SLOT = "ChestSlot";
	private static final String TAG_GUARD = "GuardWaypoint";
	private static final String TAG_MINER = "MinerRegion";

	public AIMarkerItem(Properties properties) {
		super(properties.stacksTo(1));
	}

	public static ItemStack make(FakePlayerEntity entity, Player owner, byte purpose, long now) {
		return make(entity, owner, purpose, CHEST_SLOT_DEPOSIT, now);
	}

	public static ItemStack make(FakePlayerEntity entity, Player owner, byte purpose, byte chestSlot, long now) {
		ItemStack stack = new ItemStack(FPItems.AI_MARKER.get());
		CompoundTag tag = new CompoundTag();
		tag.putIntArray(TAG_FAKE, UUIDUtil.uuidToIntArray(entity.getUUID()));
		tag.putIntArray(TAG_OWNER, UUIDUtil.uuidToIntArray(owner.getUUID()));
		tag.putString(TAG_PURPOSE, purposeName(purpose));
		tag.putLong(TAG_EXPIRES, now + SESSION_TICKS);
		if (purpose == PURPOSE_CHEST_PICKER) tag.putByte(TAG_CHEST_SLOT, chestSlot);
		if (purpose == PURPOSE_WAYPOINT && FPJobs.is(entity.getAIState().jobId(), FPJobs.GUARD)) tag.putBoolean(TAG_GUARD, true);
		if (purpose == PURPOSE_REGION && FPJobs.is(entity.getAIState().jobId(), FPJobs.MINER)) tag.putBoolean(TAG_MINER, true);
		writeTag(stack, tag);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(purposeLabel(purpose, chestSlot)).withStyle(ChatFormatting.AQUA));
		return stack;
	}

	public static byte chestSlotOf(ItemStack stack) {
		CompoundTag tag = readTag(stack);
		return tag == null ? CHEST_SLOT_DEPOSIT : tag.getByteOr(TAG_CHEST_SLOT, CHEST_SLOT_DEPOSIT);
	}

	public static boolean isSession(ItemStack stack) {
		if (stack.isEmpty() || !(stack.getItem() instanceof AIMarkerItem)) return false;
		CompoundTag tag = readTag(stack);
		return tag != null && tag.contains(TAG_FAKE) && tag.contains(TAG_OWNER);
	}

	@Nullable
	public static UUID fakeUUID(ItemStack stack) {
		CompoundTag tag = readTag(stack);
		return tag == null ? null : readUUID(tag, TAG_FAKE);
	}

	@Nullable
	public static UUID ownerUUID(ItemStack stack) {
		CompoundTag tag = readTag(stack);
		return tag == null ? null : readUUID(tag, TAG_OWNER);
	}

	public static long expiresAt(ItemStack stack) {
		CompoundTag tag = readTag(stack);
		return tag == null ? 0L : tag.getLongOr(TAG_EXPIRES, 0L);
	}

	public static void bumpExpiry(ItemStack stack, long now) {
		CompoundTag tag = readTag(stack);
		if (tag == null) return;
		tag.putLong(TAG_EXPIRES, now + SESSION_TICKS);
		writeTag(stack, tag);
	}

	public static byte purpose(ItemStack stack) {
		return purposeFromTag(readTag(stack));
	}

	@Nullable
	public static BlockPos regionA(ItemStack stack) {
		CompoundTag tag = readTag(stack);
		if (tag == null || !tag.contains(TAG_REGION_A)) return null;
		return BlockPos.of(tag.getLongOr(TAG_REGION_A, 0L));
	}

	@Nullable
	private static UUID readUUID(CompoundTag tag, String key) {
		return tag.getIntArray(key)
				.filter(arr -> arr.length == 4)
				.map(UUIDUtil::uuidFromIntArray)
				.orElse(null);
	}

	private static String purposeName(byte purpose) {
		return switch (purpose) {
			case PURPOSE_WAYPOINT -> "WAYPOINT";
			case PURPOSE_REGION -> "REGION";
			case PURPOSE_CHEST_PICKER -> "CHEST_PICKER";
			case PURPOSE_POOL -> "POOL";
			case PURPOSE_ANCHOR -> "ANCHOR";
			default -> "UNKNOWN";
		};
	}

	private static byte purposeFromTag(@Nullable CompoundTag tag) {
		if (tag == null) return -1;
		return switch (tag.getStringOr(TAG_PURPOSE, "")) {
			case "WAYPOINT" -> PURPOSE_WAYPOINT;
			case "REGION" -> PURPOSE_REGION;
			case "CHEST_PICKER" -> PURPOSE_CHEST_PICKER;
			case "POOL" -> PURPOSE_POOL;
			case "ANCHOR" -> PURPOSE_ANCHOR;
			default -> -1;
		};
	}

	private static String purposeLabel(byte purpose, byte chestSlot) {
		return switch (purpose) {
			case PURPOSE_WAYPOINT -> "Waypoint Marker";
			case PURPOSE_REGION -> "Region Marker";
			case PURPOSE_CHEST_PICKER -> chestSlot == CHEST_SLOT_SOURCE ? "Source Marker" : "Deposit Marker";
			case PURPOSE_POOL -> "Storage Pool Marker";
			case PURPOSE_ANCHOR -> "Anchor Marker";
			default -> "AI Marker";
		};
	}

	private static CompoundTag readTag(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? null : data.copyTag();
	}

	private static void writeTag(ItemStack stack, CompoundTag tag) {
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		if (ctx.getLevel().isClientSide()) return InteractionResult.SUCCESS;
		Player player = ctx.getPlayer();
		if (player == null) return InteractionResult.PASS;

		ItemStack stack = ctx.getItemInHand();
		CompoundTag tag = readTag(stack);
		byte purpose = purposeFromTag(tag);
		UUID fake = tag == null ? null : readUUID(tag, TAG_FAKE);
		if (purpose < 0 || fake == null) {
			silentlyConsume(player, stack);
			return InteractionResult.FAIL;
		}

		ServerLevel level = (ServerLevel) ctx.getLevel();
		Entity raw = level.getEntity(fake);
		if (!(raw instanceof FakePlayerEntity entity)) {
			silentlyConsume(player, stack);
			return InteractionResult.FAIL;
		}

		UUID boundOwner = entity.getAIState().ownerUUID();
		if (boundOwner != null && !boundOwner.equals(player.getUUID()) && !isOp(player)) {
			player.displayClientMessage(Component.literal("You do not own this fake.").withStyle(ChatFormatting.RED), true);
			silentlyConsume(player, stack);
			return InteractionResult.FAIL;
		}

		BlockPos pos = ctx.getClickedPos();

		switch (purpose) {
			case PURPOSE_WAYPOINT -> {
				if (FPJobs.is(entity.getAIState().jobId(), FPJobs.GUARD)) {
					// Reusable patrol editor: right-click adds a point, shift-right-click removes one.
					BlockPos point = pos.immutable();
					if (player.isShiftKeyDown()) {
						boolean[] removed = {false};
						entity.mutateAIState(s -> removed[0] = GuardJobExecutor.removePatrolPoint(s, point));
						player.displayClientMessage(Component.literal(removed[0] ? "Patrol point removed." : "No patrol point here.")
								.withStyle(removed[0] ? ChatFormatting.GREEN : ChatFormatting.RED), true);
					} else {
						entity.mutateAIState(s -> GuardJobExecutor.appendPatrolPoint(s, point));
						player.displayClientMessage(Component.literal("Patrol point added.").withStyle(ChatFormatting.GREEN), true);
					}
					bumpExpiry(stack, level.getGameTime());
				} else {
					entity.mutateAIState(s -> s.setWaypoint(pos.immutable()));
					player.displayClientMessage(Component.literal("Waypoint set.").withStyle(ChatFormatting.GREEN), true);
					silentlyConsume(player, stack);
				}
			}
			case PURPOSE_REGION -> {
				boolean miner = FPJobs.is(entity.getAIState().jobId(), FPJobs.MINER);
				if (!tag.contains(TAG_REGION_A)) {
					tag.putLong(TAG_REGION_A, pos.asLong());
					tag.putBoolean(TAG_MINER, miner);
					writeTag(stack, tag);
					bumpExpiry(stack, level.getGameTime());
					String hint = miner
							? "Region corner A set. Right-click for B, or sneak + right-click to dig to bedrock."
							: "Region corner A set, click another block for B.";
					player.displayClientMessage(Component.literal(hint).withStyle(ChatFormatting.YELLOW), true);
				} else {
					BlockPos a = BlockPos.of(tag.getLongOr(TAG_REGION_A, 0L));
					boolean toBedrock = miner && player.isShiftKeyDown();
					int floor = level.getMinY();
					// Keep the clicked footprint and its higher Y, regardless of which corner was higher.
					BlockPos start = toBedrock ? a.atY(Math.max(a.getY(), pos.getY())) : a;
					BlockPos end = toBedrock ? pos.atY(floor) : pos.immutable();
					if (miner) entity.resetJobExecutor();
					boolean saved = entity.mutateAIState(s -> {
						s.setRegionA(start);
						s.setRegionB(end);
						if (miner) s.setJobState(new CompoundTag());
					});
					if (!saved) {
						player.displayClientMessage(Component.literal("Could not save region.").withStyle(ChatFormatting.RED), true);
						return InteractionResult.FAIL;
					}
					String message = toBedrock ? "Quarry set to bedrock (floor Y=" + floor + ")." : "Region set.";
					player.displayClientMessage(Component.literal(message).withStyle(ChatFormatting.GREEN), true);
					silentlyConsume(player, stack);
				}
			}
			case PURPOSE_CHEST_PICKER -> {
				if (!isValidContainer(level, pos)) {
					player.displayClientMessage(Component.literal("Right-click a container.").withStyle(ChatFormatting.RED), true);
					return InteractionResult.FAIL;
				}
				byte slot = tag.getByteOr(TAG_CHEST_SLOT, CHEST_SLOT_DEPOSIT);
				BlockPos commit = pos.immutable();
				if (slot == CHEST_SLOT_SOURCE) {
					entity.mutateAIState(s -> s.setSourceChest(commit));
					player.displayClientMessage(Component.literal("Source container set.").withStyle(ChatFormatting.GREEN), true);
				} else {
					entity.mutateAIState(s -> s.setDepositChest(commit));
					player.displayClientMessage(Component.literal("Deposit container set.").withStyle(ChatFormatting.GREEN), true);
				}
				silentlyConsume(player, stack);
			}
			case PURPOSE_POOL -> {
				if (!StoragePool.isPoolable(level, pos)) {
					player.displayClientMessage(Component.literal("Right-click a chest or barrel.").withStyle(ChatFormatting.RED), true);
					return InteractionResult.FAIL;
				}
				BlockPos commit = pos.immutable();
				boolean[] added = {false};
				// stored may be false when the pool has grown past the AIState sync limit, in which
				// case nothing was written and saying "added" would be a lie
				boolean stored = entity.mutateAIState(s -> added[0] = StoragePool.toggle(s, commit));
				if (!stored) {
					player.displayClientMessage(Component.literal("This pool is too large to store any more containers.")
							.withStyle(ChatFormatting.RED), true);
					return InteractionResult.FAIL;
				}
				PoolIndex.markDirty(level, entity.getUUID());
				player.displayClientMessage(Component.literal(added[0]
								? "Container added to the pool."
								: "Container removed from the pool.")
						.withStyle(added[0] ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
				// not consumed, so one marker marks a whole storeroom
				bumpExpiry(stack, level.getGameTime());
			}
			case PURPOSE_ANCHOR -> {
				if (!player.getUUID().equals(entity.getAIState().ownerUUID())) {
					player.displayClientMessage(Component.literal("Only this fake's owner can set its anchor.").withStyle(ChatFormatting.RED), true);
					return InteractionResult.FAIL;
				}
				if (!FPJobs.is(entity.getAIState().jobId(), FPJobs.BUILDER)) {
					player.displayClientMessage(Component.literal("That fake is not a Builder.").withStyle(ChatFormatting.RED), true);
					return InteractionResult.FAIL;
				}
				BuilderParams params = BuilderParams.read(entity.getAIState());
				if (params.schematic().isBlank()) {
					player.displayClientMessage(Component.literal("Name a schematic in the AI menu first.").withStyle(ChatFormatting.RED), true);
					return InteractionResult.FAIL;
				}
				BlockPos anchorPos = pos.relative(ctx.getClickedFace()).immutable();
				int maxDist = PlayersConfig.get().builderMaxAnchorDistance;
				if (maxDist > 0 && entity.distanceToSqr(Vec3.atCenterOf(anchorPos)) > (double) maxDist * maxDist) {
					player.displayClientMessage(Component.literal("That is more than " + maxDist + " blocks from the Builder.").withStyle(ChatFormatting.RED), true);
					return InteractionResult.FAIL;
				}
				BuilderParams next = params.withAnchor(anchorPos, rotationFor(player.getDirection()),
						player.getName().getString());
				next.write(entity);
				player.displayClientMessage(Component.literal("Anchor set.").withStyle(ChatFormatting.GREEN), true);
				BuildPlan.BuildKey key = new BuildPlan.BuildKey(level.dimension(), next.schematic().trim(), next.anchor(), next.rotation(), next.mirror(), next.uploader());
				SchematicStore.Result<BuildPlan> plan = BuildPlan.get(level, key);
				if (plan.ok()) {
					for (Component line : BuildReport.lines(plan.value())) player.displayClientMessage(line, false);
				} else {
					player.displayClientMessage(Component.literal(plan.error()).withStyle(ChatFormatting.RED), false);
				}
				silentlyConsume(player, stack);
			}
		}

		return InteractionResult.CONSUME;
	}

	/** Permission level 2 or higher: may manage any fake, whoever owns it. */
	public static boolean isOp(Player player) {
		return player instanceof ServerPlayer sp && Commands.LEVEL_GAMEMASTERS.check(sp.permissions());
	}

	/** The turn a build placed by a player facing this way gets; the anchor hologram shows the same. */
	public static Rotation rotationFor(Direction facing) {
		return switch (facing) {
			case EAST -> Rotation.CLOCKWISE_90;
			case SOUTH -> Rotation.CLOCKWISE_180;
			case WEST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player.isShiftKeyDown() && !level.isClientSide() && player instanceof ServerPlayer) {
			silentlyConsume(player, player.getItemInHand(hand));
			return InteractionResult.CONSUME;
		}
		return InteractionResult.PASS;
	}

	// Vanilla's ServerPlayerGameMode.useItem/useItemOn saves the stack's count before
	// dispatching and restores it after when the player has infinite materials (creative),
	// so mutating the stack in place (stack.setCount(0)) gets silently undone. Remove it
	// through the inventory instead, by reference identity, so the restore lands on a
	// stack no longer held in any slot.
	private static void silentlyConsume(Player player, ItemStack stack) {
		Inventory inv = player.getInventory();
		NonNullList<ItemStack> items = inv.getNonEquipmentItems();
		for (int i = 0; i < items.size(); i++) {
			if (items.get(i) == stack) {
				inv.setItem(i, ItemStack.EMPTY);
				return;
			}
		}
		for (EquipmentSlot slot : MENU_EQUIPMENT_SLOTS) {
			if (player.getItemBySlot(slot) == stack) {
				player.setItemSlot(slot, ItemStack.EMPTY);
				return;
			}
		}
		stack.setCount(0);
	}

	public static boolean isValidContainer(Level level, BlockPos pos) {
		return JobHelpers.containerAt(level, pos) != null;
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
		CompoundTag tag = readTag(stack);
		if (tag == null) return;
		byte purpose = purposeFromTag(tag);
		String hint = switch (purpose) {
			case PURPOSE_WAYPOINT -> tag.getBooleanOr(TAG_GUARD, false)
					? "Right-click adds a patrol point, sneak + right-click removes one."
					: "Right-click a block to mark a waypoint.";
			case PURPOSE_REGION -> tag.contains(TAG_REGION_A)
					? "Right-click a second block for corner B."
					: "Right-click a block for corner A.";
			case PURPOSE_CHEST_PICKER -> tag.getByteOr(TAG_CHEST_SLOT, CHEST_SLOT_DEPOSIT) == CHEST_SLOT_SOURCE
					? "Right-click a container to set source target."
					: "Right-click a container to set deposit target.";
			case PURPOSE_POOL -> "Right-click containers to add them to the pool, again to remove.";
			case PURPOSE_ANCHOR -> "Right-click a block to put the build against it, facing the way you look.";
			default -> "";
		};
		if (!hint.isEmpty()) {
			tooltip.accept(Component.literal(hint).withStyle(ChatFormatting.GRAY));
			if (purpose == PURPOSE_REGION && tag.getBooleanOr(TAG_MINER, false)) {
				tooltip.accept(Component.literal("Sneak + right-click for corner B to dig to bedrock.").withStyle(ChatFormatting.GRAY));
			}
			tooltip.accept(Component.literal("Sneak + right-click air to cancel.").withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return true;
	}

	public static void clearAllFor(Player player) {
		sweepSessionItems(player, s -> true);
	}

	// 1.21.5+ Inventory.getContainerSize() includes sparse equipment-map indices
	// (mainhand alias, body, saddle) past the menu-visible 41 slots; broadcasting
	// setItem on those crashes the client. Iterate only menu-visible positions.
	private static final EquipmentSlot[] MENU_EQUIPMENT_SLOTS = {
			EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.OFFHAND
	};

	public static void sweepSessionItems(Player player, Predicate<ItemStack> shouldRemove) {
		Inventory inv = player.getInventory();
		NonNullList<ItemStack> items = inv.getNonEquipmentItems();
		for (int i = 0; i < items.size(); i++) {
			ItemStack s = items.get(i);
			if (isSession(s) && shouldRemove.test(s)) inv.setItem(i, ItemStack.EMPTY);
		}
		for (EquipmentSlot slot : MENU_EQUIPMENT_SLOTS) {
			ItemStack s = player.getItemBySlot(slot);
			if (isSession(s) && shouldRemove.test(s)) player.setItemSlot(slot, ItemStack.EMPTY);
		}
	}
}
