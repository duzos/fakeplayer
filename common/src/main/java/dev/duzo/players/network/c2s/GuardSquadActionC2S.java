package dev.duzo.players.network.c2s;

import commonnetwork.api.Network;
import commonnetwork.networking.data.PacketContext;
import commonnetwork.networking.data.Side;
import dev.duzo.players.PlayersCommon;
import dev.duzo.players.core.FPJobs;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.entities.ai.GuardJobExecutor;
import dev.duzo.players.entities.ai.GuardSquads;
import dev.duzo.players.entities.ai.GuardSquads.Squad;
import dev.duzo.players.network.s2c.GuardSquadSnapshotS2C;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Validates present ownership, job and proximity again for every snapshot and mutation. */
public record GuardSquadActionC2S(int anchor, UUID anchorUuid, UUID screen, int request,
                                  Action action, String squad, @Nullable UUID target) implements CustomPacketPayload {
	public static final Identifier LOCATION = PlayersCommon.id("guard_squad_action");
	public static final CustomPacketPayload.Type<GuardSquadActionC2S> TYPE = new CustomPacketPayload.Type<>(LOCATION);
	public static final StreamCodec<FriendlyByteBuf, GuardSquadActionC2S> CODEC = CustomPacketPayload.codec(GuardSquadActionC2S::encode, GuardSquadActionC2S::decode);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	private static final double RANGE = 12;
	private static final double RANGE_SQ = RANGE * RANGE;
	public enum Action { REFRESH, CREATE, ADD, REMOVE, PATROL, OWNER, ESCORT, DISBAND }

	public static GuardSquadActionC2S decode(FriendlyByteBuf b) {
		return new GuardSquadActionC2S(b.readVarInt(), b.readUUID(), b.readUUID(), b.readVarInt(),
				b.readEnum(Action.class), b.readUtf(24), b.readBoolean() ? b.readUUID() : null);
	}

	public void encode(FriendlyByteBuf b) {
		b.writeVarInt(anchor);
		b.writeUUID(anchorUuid);
		b.writeUUID(screen);
		b.writeVarInt(request);
		b.writeEnum(action);
		b.writeUtf(squad, 24);
		b.writeBoolean(target != null);
		if (target != null) b.writeUUID(target);
	}

	public static void handle(PacketContext<GuardSquadActionC2S> ctx) {
		if (!Side.SERVER.equals(ctx.side()) || ctx.sender() == null) return;
		ctx.message().apply(ctx.sender());
	}

	private void apply(ServerPlayer player) {
		var level = player.level();
		var owner = player.getUUID();
		var guard = FakeLookup.resolve(player, anchor);
		if (guard == null || !anchorUuid.equals(guard.getUUID()) || !nearbyOwned(player, guard) || !guard(guard)) {
			send(player, new GuardSquadSnapshotS2C(screen, request, false, "", "", "", "Only the owner of a nearby guard can manage squads.",
					true, List.of(), 0, List.of(), List.of(), false));
			return;
		}
		var store = GuardSquads.of(level.getServer());
		var selected = GuardSquads.validName(squad) ? store.find(owner, squad) : null;
		var targetFake = target == null ? null : level.getEntity(target) instanceof FakePlayerEntity fake
				&& nearbyOwned(player, fake) ? fake : null;
		String notice = "";
		boolean error = false;

		if (action == Action.CREATE) {
			boolean createdSuccessfully = false;
			if (!GuardSquads.validName(squad)) notice = "Use 1–24 letters, digits, hyphens or underscores.";
			else if (selected != null) notice = "You already have a squad with that name.";
			else if (!guard(targetFake) || store.assignment(targetFake.getUUID(), owner) != null)
				notice = "Choose one of your nearby guards that is not in a squad.";
			else {
				var created = new Squad(owner, squad, List.of(targetFake.getUUID()), GuardSquads.Mode.OWNER,
						level.dimension().identifier().toString(), List.of(), null);
				if (store.set(created)) {
					selected = created;
					createdSuccessfully = true;
					notice = "Squad created. Start its guards to have them defend you.";
				} else notice = "Could not save the guard squad.";
			}
			error = !createdSuccessfully;
		} else if (action != Action.REFRESH) {
			if (selected == null) {
				notice = "That squad no longer exists.";
				error = true;
			} else if (action == Action.DISBAND) {
				if (store.remove(selected)) {
					selected = null;
					notice = "Squad disbanded. Individual patrols are unchanged.";
				} else {
					notice = "Could not save the guard squad.";
					error = true;
				}
			} else {
				var edit = edit(store, selected, targetFake);
				if (edit.squad() == null) {
					notice = edit.notice();
					error = true;
				} else if (store.set(edit.squad())) {
					selected = edit.squad();
					notice = edit.notice();
				} else {
					notice = "Could not save the guard squad.";
					error = true;
				}
			}
		}
		if (selected == null && squad.isBlank()) selected = store.assignment(guard.getUUID(), owner);

		var owned = store.ownedBy(owner);
		String activeName = selected == null ? "" : selected.name();
		List<String> names = new ArrayList<>(owned.stream().limit(GuardSquadSnapshotS2C.MAX_SQUADS).map(Squad::name).toList());
		if (!activeName.isEmpty() && !names.contains(activeName)) names.set(names.size() - 1, activeName);
		final var activeSquad = selected;
		List<GuardSquadSnapshotS2C.Fake> members = selected == null ? List.of() : selected.members().stream().map(id ->
				level.getEntity(id) instanceof FakePlayerEntity fake && owned(player, fake)
						? describe(store, owner, fake, activeSquad)
						: new GuardSquadSnapshotS2C.Fake(id, "Away · " + id.toString(), "", false, false, 0, false)).toList();
		List<FakePlayerEntity> candidates = level.getEntitiesOfClass(FakePlayerEntity.class,
				player.getBoundingBox().inflate(RANGE), fake -> nearbyOwned(player, fake)).stream()
				.sorted(Comparator.<FakePlayerEntity>comparingDouble(player::distanceToSqr).thenComparing(FakePlayerEntity::getUUID))
				.limit(GuardSquadSnapshotS2C.MAX_NEARBY + 1).toList();
		boolean more = candidates.size() > GuardSquadSnapshotS2C.MAX_NEARBY;
		var nearby = candidates.stream().limit(GuardSquadSnapshotS2C.MAX_NEARBY)
				.map(fake -> describe(store, owner, fake, activeSquad)).toList();
		String mode = selected == null ? "" : switch (selected.mode()) {
			case PATROL -> "Patrol · " + selected.patrol().size() + " points";
			case OWNER -> "Defend owner";
			case ESCORT -> "Escort fake";
		};
		String escort = selected == null || selected.escort() == null ? "" :
				level.getEntity(selected.escort()) instanceof FakePlayerEntity fake && owned(player, fake)
					? displayName(fake) : "Away · " + selected.escort().toString();
		send(player, new GuardSquadSnapshotS2C(screen, request, true, activeName, mode, escort, notice, error, List.copyOf(names),
				owned.size(), members, nearby, more));
	}

	private record Edit(@Nullable Squad squad, String notice) {}
	private Edit edit(GuardSquads store, Squad selected, @Nullable FakePlayerEntity fake) {
		var members = new ArrayList<>(selected.members());
		return switch (action) {
			case ADD -> {
				if (!guard(fake) || store.assignment(fake.getUUID(), selected.owner()) != null) {
					yield new Edit(null, "Choose a nearby guard that is not in a squad.");
				}
				if (members.size() >= GuardSquads.MAX_MEMBERS) yield new Edit(null, "A squad can have at most 32 guards.");
				if (fake.getUUID().equals(selected.escort())) yield new Edit(null, "Change the escort target before adding that guard.");
				members.add(fake.getUUID());
				yield new Edit(selected.withMembers(members), "Guard added to the squad.");
			}
			case REMOVE -> {
				if (!members.remove(target)) yield new Edit(null, "That guard is not in this squad.");
				if (members.isEmpty()) yield new Edit(null, "Use Disband to remove the last guard.");
				yield new Edit(selected.withMembers(members), "Guard removed. Its individual patrol is unchanged.");
			}
			case PATROL -> {
				long[] route = guard(fake) ? GuardJobExecutor.readPatrolPoints(fake.getAIState()) : new long[0];
				if (route.length < 2 || route.length > GuardSquads.MAX_POINTS) yield new Edit(null, "Choose a nearby guard with 2–256 marked patrol points.");
				yield new Edit(selected.withPatrol(fake.level().dimension().identifier().toString(),
						Arrays.stream(route).boxed().toList()), "The squad now shares that guard's patrol.");
			}
			case OWNER -> new Edit(selected.withMode(GuardSquads.Mode.OWNER, null), "The squad will follow and defend you.");
			case ESCORT -> fake == null || members.contains(fake.getUUID())
					? new Edit(null, "Choose one of your nearby fakes outside this squad.")
					: new Edit(selected.withMode(GuardSquads.Mode.ESCORT, fake.getUUID()), "The squad will follow and defend that fake.");
			default -> throw new IllegalArgumentException("Not a squad edit");
		};
	}

	private static GuardSquadSnapshotS2C.Fake describe(GuardSquads store, UUID owner, FakePlayerEntity fake, @Nullable Squad selected) {
		String name = displayName(fake);
		int points = guard(fake) ? GuardJobExecutor.readPatrolPoints(fake.getAIState()).length : 0;
		var pos = fake.blockPosition();
		return new GuardSquadSnapshotS2C.Fake(fake.getUUID(), name, pos.getX() + ", " + pos.getY() + ", " + pos.getZ(), true,
				guard(fake) && store.assignment(fake.getUUID(), owner) == null,
				points, selected == null || !selected.members().contains(fake.getUUID()));
	}

	private static String displayName(FakePlayerEntity fake) {
		String name = fake.getName().getString();
		return name.length() <= 48 ? name : name.substring(0, 47) + "…";
	}

	private static boolean guard(@Nullable FakePlayerEntity fake) {
		return fake != null && FPJobs.is(fake.getAIState().jobId(), FPJobs.GUARD);
	}

	private static boolean owned(ServerPlayer player, FakePlayerEntity fake) {
		return fake.isAlive() && !fake.isVacant() && !fake.isUnreconciled() && player.getUUID().equals(fake.getAIState().ownerUUID());
	}

	private static boolean nearbyOwned(ServerPlayer player, FakePlayerEntity fake) {
		return fake.distanceToSqr(player) <= RANGE_SQ && owned(player, fake);
	}

	private static void send(ServerPlayer player, GuardSquadSnapshotS2C data) {
		Network.getNetworkHandler().sendToClient(data, player);
	}
}
