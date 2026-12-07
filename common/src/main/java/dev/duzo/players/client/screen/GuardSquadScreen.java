package dev.duzo.players.client.screen;

import commonnetwork.api.Network;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.entities.ai.GuardSquads;
import dev.duzo.players.network.c2s.GuardSquadActionC2S;
import dev.duzo.players.network.c2s.GuardSquadActionC2S.Action;
import dev.duzo.players.network.s2c.GuardSquadSnapshotS2C;
import dev.duzo.players.network.s2c.GuardSquadSnapshotS2C.Fake;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A read-only client view of squads; changes are always confirmed by the server. */
public final class GuardSquadScreen extends Screen {
	private static final int W = 330, H = 255, PAGE_SIZE = 4;
	private static final int PANEL = LedgerTheme.PAPER, BORDER = LedgerTheme.COVER, TITLE = LedgerTheme.PAPER_SHADE;
	private static final int WHITE = LedgerTheme.INK, MUTED = LedgerTheme.MUTED, CYAN = LedgerTheme.ACCENT, RED = LedgerTheme.RED;
	private enum Tab { SQUADS, MEMBERS, CREATE, ADD, PATROL, ESCORT }
	private record Row(String name, String info, String label, boolean enabled, Runnable press) {}
	private record TextHint(int x, int y, int width, String full) {}

	private final AISubMenuScreen parent;
	private final FakePlayerEntity guard;
	private final UUID screen = UUID.randomUUID();
	private GuardSquadSnapshotS2C data;
	private int request, pendingTicks, page;
	private Action requestedAction;
	private boolean pending, confirmDisband;
	private String name = "", localNotice = "";
	private Tab tab = Tab.SQUADS;
	private EditBox nameBox;
	private List<Row> rows = List.of();
	private final List<TextHint> textHints = new ArrayList<>();
	private float scale = 1;
	private int x, y;

	public GuardSquadScreen(AISubMenuScreen parent, FakePlayerEntity guard) {
		super(Component.literal("Guard Squads"));
		this.parent = parent;
		this.guard = guard;
	}

	public void accept(GuardSquadSnapshotS2C snapshot) {
		if (!screen.equals(snapshot.screen()) || request != snapshot.request()) return;
		boolean first = data == null;
		data = snapshot;
		pending = false;
		localNotice = "";
		if (!snapshot.allowed()) tab = Tab.SQUADS;
		else if (!snapshot.error() && !snapshot.squad().isBlank() && (first || requestedAction == Action.CREATE)) {
			tab = Tab.MEMBERS;
			name = "";
			page = 0;
		} else if (snapshot.squad().isBlank() && tab != Tab.CREATE) {
			tab = Tab.SQUADS;
			page = 0;
		}
		layout();
	}

	@Override protected void init() {
		scale = Math.min(1f, Math.min(width / (float)(W + 12), height / (float)(H + 12)));
		x = (Math.round(width / scale) - W) / 2;
		y = (Math.round(height / scale) - H) / 2;
		if (request == 0) send(Action.REFRESH, "", null);
		else layout();
	}

	@Override public void tick() {
		if (pending && ++pendingTicks > 100) {
			pending = false;
			localNotice = "No reply from the server. Click Refresh.";
			layout();
		}
	}

	@Override public boolean isPauseScreen() { return false; }
	@Override public void onClose() { Minecraft.getInstance().gui.setScreen(parent); }
	@Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {}

	private void send(Action action, String squad, @Nullable UUID target) {
		if (pending) return;
		if (action == Action.CREATE && !GuardSquads.validName(squad)) {
			localNotice = "Use 1–24 letters, digits, hyphens or underscores.";
			return;
		}
		pending = true;
		requestedAction = action;
		pendingTicks = 0;
		confirmDisband = false;
		localNotice = "";
		Network.getNetworkHandler().sendToServer(new GuardSquadActionC2S(guard.getId(), guard.getUUID(), screen, ++request, action, squad, target));
		layout();
	}

	private void edit(Action action, @Nullable UUID id) { send(action, selected(), id); }
	private String selected() { return data == null ? "" : data.squad(); }
	private boolean hasSquad() { return !selected().isBlank(); }

	private void go(Tab next, boolean refresh) {
		tab = next;
		page = 0;
		confirmDisband = false;
		localNotice = "";
		if (refresh) send(Action.REFRESH, selected(), null);
		else layout();
	}

	private String notice() {
		if (pending) return "Checking with the server...";
		if (!localNotice.isBlank()) return localNotice;
		return data == null ? "No squad data. Click Refresh." : data.notice();
	}

	private void layout() {
		clearWidgets();
		nameBox = null;
		button(272, 6, 46, "Back", this::onClose, true);
		button(216, 6, 51, "Refresh", () -> send(Action.REFRESH, selected(), null), !pending);
		rows = List.of();
		if (data == null || !data.allowed()) return;
		button(12, 35, 56, "Squads", () -> go(Tab.SQUADS, false), !pending && tab != Tab.SQUADS);
		button(71, 35, 55, "Create", () -> go(Tab.CREATE, true), !pending && tab != Tab.CREATE);
		button(129, 35, 60, "Members", () -> go(Tab.MEMBERS, false), !pending && hasSquad() && tab != Tab.MEMBERS);
		button(192, 35, 63, "Set patrol", () -> go(Tab.PATROL, true), !pending && hasSquad() && tab != Tab.PATROL);
		button(258, 35, 60, "Set escort", () -> go(Tab.ESCORT, true), !pending && hasSquad() && tab != Tab.ESCORT);

		switch (tab) {
			case CREATE -> {
				nameBox = new LedgerTheme.Field(font, x + 94, y + 81, 224, 16, Component.literal("Squad name"));
				nameBox.setMaxLength(24);
				nameBox.setValue(name);
				nameBox.setResponder(value -> name = value);
				nameBox.setEditable(!pending);
				addRenderableWidget(nameBox);
			}
			case MEMBERS -> {
				button(12, 81, 88, "Add a guard", () -> go(Tab.ADD, true), !pending && data.members().size() < GuardSquads.MAX_MEMBERS);
				button(104, 81, 88, "Defend me", () -> edit(Action.OWNER, null), !pending);
				button(212, 81, 106, confirmDisband ? "Confirm disband" : "Disband", () -> {
					if (confirmDisband) edit(Action.DISBAND, null);
					else { confirmDisband = true; localNotice = "Disband removes the squad, not individual patrols."; layout(); }
				}, !pending);
			}
			case ADD -> button(12, 81, 105, "Back to members", () -> go(Tab.MEMBERS, false), !pending);
			default -> {}
		}
		rows = makeRows();
		page = Math.max(0, Math.min(page, pages() - 1));
		for (int i = 0; i < PAGE_SIZE; i++) {
			int at = page * PAGE_SIZE + i;
			if (at >= rows.size()) break;
			Row row = rows.get(at);
			button(248, 114 + 22 * i, 70, row.label(), row.press(), !pending && row.enabled());
		}
		if (pages() > 1) {
			button(12, 207, 50, "Prev", () -> { page--; layout(); }, !pending && page > 0);
			button(268, 207, 50, "Next", () -> { page++; layout(); }, !pending && page + 1 < pages());
		}
	}

	private List<Row> makeRows() {
		List<Row> out = new ArrayList<>();
		if (tab == Tab.SQUADS) {
			for (String squad : data.squads()) {
				out.add(new Row(squad, squad.equals(selected()) ? "Selected" : "", "Open", true, () -> {
					tab = Tab.MEMBERS;
					page = 0;
					send(Action.REFRESH, squad, null);
				}));
			}
		} else if (tab == Tab.MEMBERS) {
			for (Fake fake : data.members()) out.add(new Row(fake.name(), fake.loaded() ? fake.position() : "Not loaded",
					"Remove", data.members().size() > 1, () -> edit(Action.REMOVE, fake.id())));
		} else {
			for (Fake fake : data.nearby()) {
				switch (tab) {
					case CREATE -> { if (fake.freeGuard()) out.add(new Row(fake.name(), fake.id().equals(guard.getUUID()) ? "This guard" : fake.position(),
							"Create", true, () -> send(Action.CREATE, name, fake.id()))); }
					case ADD -> { if (fake.freeGuard()) out.add(new Row(fake.name(), fake.position(), "Add", true, () -> edit(Action.ADD, fake.id()))); }
					case PATROL -> { if (fake.routePoints() >= 2 && fake.routePoints() <= GuardSquads.MAX_POINTS)
						out.add(new Row(fake.name() + "  (" + fake.routePoints() + " pts)", fake.position(), "Use route", true, () -> edit(Action.PATROL, fake.id()))); }
					case ESCORT -> { if (fake.escortTarget()) out.add(new Row(fake.name(), fake.position(), "Escort", true, () -> edit(Action.ESCORT, fake.id()))); }
					default -> {}
				}
			}
		}
		return List.copyOf(out);
	}

	private int pages() { return Math.max(1, (rows.size() + PAGE_SIZE - 1) / PAGE_SIZE); }

	private void button(int left, int top, int w, String text, Runnable handler, boolean enabled) {
		FlatButton b = new FlatButton(x + left, y + top, w, 16, Component.literal(text), handler::run);
		b.active = enabled;
		addRenderableWidget(b);
	}

	private String help() {
		return switch (tab) {
			case SQUADS -> rows.isEmpty() ? "No squads yet. Click Create to start one." : "Open a squad to manage its guards.";
			case CREATE -> "Create a squad with one nearby unassigned guard.";
			case MEMBERS -> "Start each guard’s job in its Jobs menu.";
			case ADD -> "Choose an unassigned guard within 12 blocks.";
			case PATROL -> "Pick a nearby guard with 2 or more patrol points.";
			case ESCORT -> "Choose one of your nearby fakes outside this squad.";
		};
	}

	@Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		textHints.clear();
		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		g.fill(0, 0, Math.round(width / scale), Math.round(height / scale), LedgerTheme.SCRIM);
		LedgerTheme.leaf(g,x,y,W,H);
		g.fill(x+12,y+27,x+318,y+28,LedgerTheme.RULE);
		LedgerTheme.field(g,nameBox);
		g.text(font, title, x + 12, y + 10, CYAN, false);
		if (data != null && data.allowed()) {
			draw(g, hasSquad() ? selected() + "  /  " + data.mode() + (data.escort().isBlank() ? "" : ": " + data.escort()) : "No squad selected", 12, 59, 306, WHITE);
			draw(g, help(), 12, 70, 306, MUTED);
			if (tab == Tab.CREATE) draw(g, "Squad name", 12, 86, 78, WHITE);
			if (tab == Tab.MEMBERS) {
				draw(g, data.members().size() + " / " + GuardSquads.MAX_MEMBERS + " guards", 12, 101, 306, MUTED);
			}
			if (rows.isEmpty() && tab != Tab.SQUADS && !pending) draw(g, "No eligible entries. Refresh to check again.", 12, 117, 306, MUTED);
			for (int i = 0; i < PAGE_SIZE && page * PAGE_SIZE + i < rows.size(); i++) {
				Row row = rows.get(page * PAGE_SIZE + i);
				int yy = 113 + 22 * i;
				g.fill(x + 12, y + yy, x + 318, y + yy + 18, LedgerTheme.PAPER_SHADE);
				draw(g, row.name(), 17, yy + 5, 131, WHITE, true);
				draw(g, row.info(), 151, yy + 5, 91, MUTED);
			}
			if (pages() > 1) draw(g, "Page " + (page + 1) + " / " + pages(), 137, 211, 95, MUTED);
			if (data.moreNearby() && tab != Tab.SQUADS && tab != Tab.MEMBERS) draw(g, "Showing the closest fakes.", 12, 199, 306, MUTED);
			if (tab == Tab.SQUADS && data.squadTotal() > data.squads().size()) draw(g, "Showing the first " + data.squads().size() + " squads.", 12, 199, 306, MUTED);
		}
		String note = notice();
		if (!note.isBlank()) draw(g, note, 12, 233, 306, !localNotice.isBlank() || data != null && data.error() ? RED : CYAN);
		super.extractRenderState(g, Math.round(mouseX / scale), Math.round(mouseY / scale), delta);
		g.pose().popMatrix();
		double mx = mouseX / scale, my = mouseY / scale;
		for (TextHint hint : textHints) {
			if (mx >= hint.x() && mx < hint.x() + hint.width() && my >= hint.y() && my < hint.y() + font.lineHeight) {
				g.setTooltipForNextFrame(font, font.split(Component.literal(hint.full()), 200), mouseX, mouseY);
				break;
			}
		}
	}

	private void draw(GuiGraphicsExtractor g, String value, int left, int top, int max, int colour) {
		draw(g, value, left, top, max, colour, false);
	}

	private void draw(GuiGraphicsExtractor g, String value, int left, int top, int max, int colour, boolean keepSuffix) {
		if (font.width(value) > max) {
			textHints.add(new TextHint(x + left, y + top, max, value));
			int suffixStart = value.offsetByCodePoints(value.length(), -Math.min(7, value.codePointCount(0, value.length())));
			String suffix = keepSuffix ? value.substring(suffixStart) : "";
			String end = "…" + suffix;
			value = font.plainSubstrByWidth(value, Math.max(0, max - font.width(end))) + end;
		}
		g.text(font, value, x + left, y + top, colour, false);
	}

	private MouseButtonEvent scaled(MouseButtonEvent e) { return new MouseButtonEvent(e.x() / scale, e.y() / scale, e.buttonInfo()); }
	@Override public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) { return super.mouseClicked(scaled(e), doubleClick); }
	@Override public boolean mouseReleased(MouseButtonEvent e) { return super.mouseReleased(scaled(e)); }
	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { return super.mouseDragged(scaled(e), dx / scale, dy / scale); }
}
