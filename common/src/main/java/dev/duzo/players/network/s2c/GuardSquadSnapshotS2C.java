package dev.duzo.players.network.s2c;

import commonnetwork.networking.data.PacketContext;
import commonnetwork.networking.data.Side;
import dev.duzo.players.PlayersCommon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Owner-only snapshot; does not depend on client classes on a dedicated server. */
public record GuardSquadSnapshotS2C(UUID screen, int request, boolean allowed, String squad,
                                    String mode, String escort, String notice, boolean error, List<String> squads,
                                    int squadTotal, List<Fake> members, List<Fake> nearby, boolean moreNearby) implements CustomPacketPayload {
	public static final Identifier LOCATION = PlayersCommon.id("guard_squad_snapshot");
	public static final CustomPacketPayload.Type<GuardSquadSnapshotS2C> TYPE = new CustomPacketPayload.Type<>(LOCATION);
	public static final StreamCodec<FriendlyByteBuf, GuardSquadSnapshotS2C> CODEC = CustomPacketPayload.codec(GuardSquadSnapshotS2C::encode, GuardSquadSnapshotS2C::decode);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static final int MAX_SQUADS = 256, MAX_NEARBY = 128, MAX_MEMBERS = 32;
	private static Consumer<GuardSquadSnapshotS2C> receiver;

	public record Fake(UUID id, String name, String position, boolean loaded, boolean freeGuard, int routePoints, boolean escortTarget) {}

	public static void setReceiver(Consumer<GuardSquadSnapshotS2C> value) { receiver = value; }

	public static void handle(PacketContext<GuardSquadSnapshotS2C> ctx) {
		if (Side.CLIENT.equals(ctx.side()) && receiver != null) receiver.accept(ctx.message());
	}

	public static GuardSquadSnapshotS2C decode(FriendlyByteBuf b) {
		UUID screen = b.readUUID();
		int request = b.readVarInt();
		boolean allowed = b.readBoolean();
		String squad = b.readUtf(24), mode = b.readUtf(32), escort = b.readUtf(48), notice = b.readUtf(160);
		boolean error = b.readBoolean();
		int total = b.readVarInt();
		List<String> squads = new ArrayList<>();
		for (int n = size(b, MAX_SQUADS); n > 0; n--) squads.add(b.readUtf(24));
		return new GuardSquadSnapshotS2C(screen, request, allowed, squad, mode, escort, notice, error, List.copyOf(squads),
				total, readFakes(b, MAX_MEMBERS), readFakes(b, MAX_NEARBY), b.readBoolean());
	}

	public void encode(FriendlyByteBuf b) {
		b.writeUUID(screen);
		b.writeVarInt(request);
		b.writeBoolean(allowed);
		b.writeUtf(squad, 24);
		b.writeUtf(mode, 32);
		b.writeUtf(escort, 48);
		b.writeUtf(notice, 160);
		b.writeBoolean(error);
		b.writeVarInt(squadTotal);
		b.writeVarInt(squads.size());
		for (String name : squads) b.writeUtf(name, 24);
		writeFakes(b, members);
		writeFakes(b, nearby);
		b.writeBoolean(moreNearby);
	}

	private static int size(FriendlyByteBuf b, int limit) {
		int n = b.readVarInt();
		if (n < 0 || n > limit) throw new IllegalArgumentException("Invalid guard squad list size");
		return n;
	}

	private static List<Fake> readFakes(FriendlyByteBuf b, int limit) {
		List<Fake> rows = new ArrayList<>();
		for (int n = size(b, limit); n > 0; n--) rows.add(
				new Fake(b.readUUID(), b.readUtf(48), b.readUtf(36), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readBoolean()));
		return List.copyOf(rows);
	}

	private static void writeFakes(FriendlyByteBuf b, List<Fake> rows) {
		b.writeVarInt(rows.size());
		for (Fake row : rows) {
			b.writeUUID(row.id());
			b.writeUtf(row.name(), 48);
			b.writeUtf(row.position(), 36);
			b.writeBoolean(row.loaded());
			b.writeBoolean(row.freeGuard());
			b.writeVarInt(row.routePoints());
			b.writeBoolean(row.escortTarget());
		}
	}
}
