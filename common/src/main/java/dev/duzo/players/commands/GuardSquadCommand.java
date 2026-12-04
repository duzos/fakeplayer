package dev.duzo.players.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.duzo.players.Constants;
import dev.duzo.players.core.FPJobs;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.entities.ai.GuardJobExecutor;
import dev.duzo.players.entities.ai.GuardSquads;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class GuardSquadCommand {
	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(Constants.MOD_ID).then(Commands.literal("squad")
				.then(Commands.literal("create").then(Commands.argument("name", StringArgumentType.word())
						.then(Commands.literal("nearby").executes(GuardSquadCommand::createNearby))
						.then(Commands.argument("guards", EntityArgument.entities())
								.executes(c -> create(c, EntityArgument.getEntities(c, "guards"))))))
				.then(Commands.literal("patrol").then(Commands.argument("name", StringArgumentType.word())
						.then(Commands.literal("nearest").executes(c -> applyNear(c, true)))
						.then(Commands.argument("route", EntityArgument.entity())
								.executes(c -> patrol(c, EntityArgument.getEntity(c, "route"))))))
				.then(Commands.literal("owner").then(Commands.argument("name", StringArgumentType.word())
						.executes(c -> change(c, GuardSquads.Mode.OWNER, null))))
				.then(Commands.literal("escort").then(Commands.argument("name", StringArgumentType.word())
						.then(Commands.literal("nearest").executes(c -> applyNear(c, false)))
						.then(Commands.argument("worker", EntityArgument.entity())
								.executes(c -> change(c, GuardSquads.Mode.ESCORT, EntityArgument.getEntity(c, "worker"))))))
				.then(Commands.literal("disband").then(Commands.argument("name", StringArgumentType.word())
						.executes(GuardSquadCommand::disband)))));
	}

	private static List<FakePlayerEntity> nearby(ServerPlayer player, CommandSourceStack source) {
		return source.getLevel().getEntitiesOfClass(FakePlayerEntity.class, player.getBoundingBox().inflate(12),
				fake -> owns(fake, player.getUUID()) && fake.distanceToSqr(player) <= 144);
	}

	private static int createNearby(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		var source = ctx.getSource();
		var player = source.getPlayerOrException();
		return create(ctx, nearby(player, source).stream()
				.filter(fake -> FPJobs.is(fake.getAIState().jobId(), FPJobs.GUARD)).toList());
	}

	private static int applyNear(CommandContext<CommandSourceStack> ctx, boolean patrol) throws CommandSyntaxException {
		var source = ctx.getSource();
		var player = source.getPlayerOrException();
		var squad = GuardSquads.of(source.getServer()).find(player.getUUID(), StringArgumentType.getString(ctx, "name"));
		if (squad == null) return fail(ctx, "You don't have a squad with that name.");
		var target = nearby(player, source).stream().filter(fake -> patrol
						? FPJobs.is(fake.getAIState().jobId(), FPJobs.GUARD) && GuardJobExecutor.readPatrolPoints(fake.getAIState()).length >= 2
						: !squad.members().contains(fake.getUUID()))
				.min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
		if (target == null) return fail(ctx, "No eligible fake within 12 blocks.");
		return patrol ? patrol(ctx, target) : change(ctx, GuardSquads.Mode.ESCORT, target);
	}

	private static int create(CommandContext<CommandSourceStack> ctx, Collection<? extends Entity> guards) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		GuardSquads squads = GuardSquads.of(ctx.getSource().getServer());
		UUID owner = player.getUUID();
		String name = StringArgumentType.getString(ctx, "name");
		if (!GuardSquads.validName(name)) return fail(ctx, "Use 1–24 letters, digits, hyphens or underscores for a squad name.");
		if (squads.find(owner, name) != null) return fail(ctx, "You already have a squad with that name.");
		Set<UUID> members = new LinkedHashSet<>();
		for (Entity entity : guards) {
			if (!owns(entity, owner) || !FPJobs.is(((FakePlayerEntity) entity).getAIState().jobId(), FPJobs.GUARD)) {
				return fail(ctx, "Select only your own fakes assigned to the Guard job.");
			}
			if (squads.assignment(entity.getUUID(), owner) != null) return fail(ctx, "One of those guards is already in a squad.");
			members.add(entity.getUUID());
		}
		if (members.isEmpty()) return fail(ctx, "No eligible guards found.");
		if (members.size() > GuardSquads.MAX_MEMBERS) return fail(ctx, "A squad can have at most 32 guards.");
		var squad = new GuardSquads.Squad(owner, name, List.copyOf(members), GuardSquads.Mode.OWNER,
				ctx.getSource().getLevel().dimension().identifier().toString(), List.of(), null);
		return saved(ctx, squads.set(squad), "Created squad " + name + ". Start its guards to have them follow you.");
	}

	private static int patrol(CommandContext<CommandSourceStack> ctx, Entity route) throws CommandSyntaxException {
		var source = ctx.getSource();
		UUID owner = source.getPlayerOrException().getUUID();
		var squads = GuardSquads.of(source.getServer());
		var squad = squads.find(owner, StringArgumentType.getString(ctx, "name"));
		if (squad == null) return fail(ctx, "You don't have a squad with that name.");
		if (!owns(route, owner) || !FPJobs.is(((FakePlayerEntity) route).getAIState().jobId(), FPJobs.GUARD)) {
			return fail(ctx, "Select one of your own guards with a marked patrol.");
		}
		long[] points = GuardJobExecutor.readPatrolPoints(((FakePlayerEntity) route).getAIState());
		if (points.length < 2 || points.length > GuardSquads.MAX_POINTS) return fail(ctx, "Mark 2–256 patrol points first.");
		return saved(ctx, squads.set(squad.withPatrol(route.level().dimension().identifier().toString(),
				Arrays.stream(points).boxed().toList())), "The squad now shares that guard's patrol.");
	}

	private static int change(CommandContext<CommandSourceStack> ctx, GuardSquads.Mode mode, Entity worker) throws CommandSyntaxException {
		var source = ctx.getSource();
		UUID owner = source.getPlayerOrException().getUUID();
		var squads = GuardSquads.of(source.getServer());
		var squad = squads.find(owner, StringArgumentType.getString(ctx, "name"));
		if (squad == null) return fail(ctx, "You don't have a squad with that name.");
		UUID target = null;
		if (mode == GuardSquads.Mode.ESCORT) {
			if (!owns(worker, owner) || squad.members().contains(worker.getUUID())) {
				return fail(ctx, "Select one of your own fakes outside that squad.");
			}
			target = worker.getUUID();
		}
		return saved(ctx, squads.set(squad.withMode(mode, target)), mode == GuardSquads.Mode.OWNER
				? "The squad will follow and defend you." : "The squad will follow and defend that fake.");
	}

	private static int disband(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		var source = ctx.getSource();
		var squads = GuardSquads.of(source.getServer());
		var squad = squads.find(source.getPlayerOrException().getUUID(), StringArgumentType.getString(ctx, "name"));
		if (squad == null) return fail(ctx, "You don't have a squad with that name.");
		return saved(ctx, squads.remove(squad), "Squad disbanded. Individual patrols are unchanged.");
	}

	private static boolean owns(Entity entity, UUID owner) {
		return entity instanceof FakePlayerEntity fake && fake.isAlive() && !fake.isVacant()
				&& owner.equals(fake.getAIState().ownerUUID());
	}

	private static int saved(CommandContext<CommandSourceStack> ctx, boolean ok, String message) {
		if (!ok) return fail(ctx, "Could not save the guard squad.");
		ctx.getSource().sendSuccess(() -> Component.literal(message), false);
		return 1;
	}

	private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
		ctx.getSource().sendFailure(Component.literal(message));
		return 0;
	}
}
