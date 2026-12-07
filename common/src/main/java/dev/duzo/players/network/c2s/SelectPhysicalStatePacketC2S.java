package dev.duzo.players.network.c2s;

import commonnetwork.networking.data.PacketContext;
import commonnetwork.networking.data.Side;
import dev.duzo.players.PlayersCommon;
import dev.duzo.players.entities.FakePlayerEntity.PhysicalState;
import dev.duzo.players.menu.FakePlayerMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record SelectPhysicalStatePacketC2S(int id,int pose) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SelectPhysicalStatePacketC2S> TYPE = new CustomPacketPayload.Type<>(PlayersCommon.id("select_physical_state"));
    public static final StreamCodec<FriendlyByteBuf, SelectPhysicalStatePacketC2S> CODEC = CustomPacketPayload.codec(SelectPhysicalStatePacketC2S::encode, SelectPhysicalStatePacketC2S::decode);

    @Override public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static final Identifier LOCATION=PlayersCommon.id("select_physical_state");
    public void encode(FriendlyByteBuf buf) { buf.writeInt(id);buf.writeByte(pose); }
    public static SelectPhysicalStatePacketC2S decode(FriendlyByteBuf buf) {
        return new SelectPhysicalStatePacketC2S(buf.readInt(),buf.readUnsignedByte());
    }
    public static void handle(PacketContext<SelectPhysicalStatePacketC2S> ctx) {
        if (!Side.SERVER.equals(ctx.side()) || ctx.sender()==null) return;
        var msg=ctx.message();var states=PhysicalState.values();
        if (msg.pose<0 || msg.pose>=states.length) return;
        if (!(ctx.sender().containerMenu instanceof FakePlayerMenu menu) || !menu.stillValid(ctx.sender())) return;
        var fake=FakeLookup.resolve(ctx.sender(),msg.id);
        if (fake!=null && menu.getEntity()==fake) fake.setPhysicalState(states[msg.pose]);
    }
}
