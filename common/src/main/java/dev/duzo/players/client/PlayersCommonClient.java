package dev.duzo.players.client;

import dev.duzo.players.api.SkinGrabber;
import dev.duzo.players.client.renderers.AnchorHologram;
import dev.duzo.players.client.screen.QuartermasterStockScreen;
import dev.duzo.players.client.screen.AISubMenuScreen;
import dev.duzo.players.client.screen.GuardSquadScreen;
import dev.duzo.players.network.s2c.GuardSquadSnapshotS2C;
import dev.duzo.players.client.screen.SchematicPickerScreen;
import dev.duzo.players.client.screen.SkinSelectScreen;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.entities.ai.builder.SchematicPreview;
import dev.duzo.players.network.s2c.SchematicListS2C;
import dev.duzo.players.network.s2c.SchematicPreviewS2C;
import dev.duzo.players.network.s2c.StockListPacketS2C;
import net.minecraft.client.Minecraft;

import java.util.List;

public class PlayersCommonClient {
	public static void init() {
		// registered from the client side so the packet class itself never names a Screen: a
		// dedicated server refuses to load client classes, and it loads every packet it registers
		StockListPacketS2C.setOpener(PlayersCommonClient::openStockScreen);
		SchematicListS2C.setReceiver(PlayersCommonClient::receiveSchematicList);
		SchematicPreviewS2C.setReceiver(PlayersCommonClient::receiveSchematicPreview);
		GuardSquadSnapshotS2C.setReceiver(snapshot -> {
			if (Minecraft.getInstance().gui.screen() instanceof GuardSquadScreen screen) screen.accept(snapshot);
		});
		PossessionDisguises.init();
	}

	private static void receiveSchematicList(int entityId, List<String> names, boolean truncated) {
		if (Minecraft.getInstance().gui.screen() instanceof SchematicPickerScreen picker && picker.entityId() == entityId) {
			picker.onList(names, truncated);
		}
	}

	private static void receiveSchematicPreview(int entityId, String name, SchematicPreview.Data data, String error, boolean busy) {
		AnchorHologram.onPreview(entityId, name, data, error, busy);
		if (Minecraft.getInstance().gui.screen() instanceof SchematicPickerScreen picker && picker.entityId() == entityId) {
			picker.onPreview(name, data, error, busy);
		}
	}

	private static void openStockScreen(int entityId, List<StockListPacketS2C.Entry> stock, int total,
	                                    List<StockListPacketS2C.Pending> pending) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) return;
		if (!(minecraft.level.getEntity(entityId) instanceof FakePlayerEntity entity)) return;
		// an already open picker takes the new snapshot in place, or its polling would reset the
		// page and drop the scroll position once a second
		if (minecraft.gui.screen() instanceof QuartermasterStockScreen open && open.entityId() == entityId) {
			open.update(stock, total, pending);
			return;
		}
		// Ignore a late response after exiting Jobs or after returning from the storeroom.
		if (minecraft.gui.screen() instanceof AISubMenuScreen parent && parent.acceptStock(entityId)) {
			minecraft.gui.setScreen(new QuartermasterStockScreen(entity, stock, total, pending, parent));
		}
	}

	public static void tick(Minecraft client) {
		SkinGrabber.INSTANCE.tick();
		FPKeybinds.tick(client);
	}

	public static void openSelectScreen(FakePlayerEntity entity) {
		Minecraft.getInstance().gui.setScreen(new SkinSelectScreen(entity));
	}

	/** Disguises are tied to the server that sent them, so none outlive the connection. */
	public static void onDisconnect() {
		PossessionDisguises.clear();
		AnchorHologram.reset();
	}

	/**
	 * Called when the client is stopping.
	 * Except on forge, because that doesnt exist as an event for some reason.
	 * On forge its called when the player logs out.
	 */
	public static void onClientStopping() {
		SkinGrabber.INSTANCE.onStopping();
	}
}
