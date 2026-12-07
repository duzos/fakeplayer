package dev.duzo.players.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import commonnetwork.api.Network;
import dev.duzo.players.core.AIMarkerItem;
import dev.duzo.players.core.FPJobs;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.entities.ai.AIState;
import dev.duzo.players.entities.ai.GuardJobExecutor;
import dev.duzo.players.entities.ai.JobRow;
import dev.duzo.players.entities.ai.JobType;
import dev.duzo.players.entities.ai.builder.BuilderParams;
import dev.duzo.players.network.c2s.BondPacketC2S;
import dev.duzo.players.network.c2s.ClearPatrolPacketC2S;
import dev.duzo.players.network.c2s.GiveAIMarkerPacketC2S;
import dev.duzo.players.network.c2s.OpenCrafterLearnPacketC2S;
import dev.duzo.players.entities.ai.requests.StockList;
import dev.duzo.players.entities.ai.requests.StoragePool;
import dev.duzo.players.network.c2s.RequestStockPacketC2S;
import dev.duzo.players.network.c2s.SetAIFilterPacketC2S;
import dev.duzo.players.network.c2s.SetBuildPacketC2S;
import dev.duzo.players.network.c2s.SetStockListPacketC2S;
import dev.duzo.players.network.c2s.StartStopJobPacketC2S;
import dev.duzo.players.network.c2s.ToggleFakePlayerFlagPacketC2S;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class AISubMenuScreen extends Screen {
	private static final int PANEL_W = 260;
	private static final int PANEL_H = 326;
	private static final int PADDING = 14;
	private static final int TITLE_H = 26;
	private static final int ROW_H = 19;
	private static final int CARD_INSET = 5;
	private static final int CARD_HEADER_H = 17;
	private static final int FIELD_OFFSET = 66;
	private static final int MAX_PATROL_POINTS_SHOWN = 4;
	private static final int BTN_H = 16;
	private static final int RIGHT_BTN_W = 64;
	private static final int FILTER_EDIT_W = 58;
	private static final int FILTER_TOGGLE_W = 30;
	private static final int FILTER_TOGGLE_GAP = 4;
	private static final int ROT_BTN_W = 48;
	private static final int PENDING_SCHEMATIC_TICKS = 200;

	private static final int RUN_BG = LedgerTheme.GREEN;
	private static final int RUN_BG_HOVER = 0xFF4E7653;
	private static final int RUN_BORDER = 0xFF314C35;
	private static final int RUN_BORDER_HOVER = LedgerTheme.GREEN;
	private static final int STOP_BG = LedgerTheme.RED;
	private static final int STOP_BG_HOVER = 0xFF9C5248;
	private static final int STOP_BORDER = 0xFF6A2F29;
	private static final int STOP_BORDER_HOVER = LedgerTheme.RED;

	private final FakePlayerEntity entity;
	private final FakePlayerInventoryScreen parent;

	private FlatButton bondButton;
	private FlatButton noAiButton;
	private FlatButton jobButton;
	private FlatButton waypointButton;
	private FlatButton regionButton;
	private FlatButton depositButton;
	private FlatButton sourceButton;
	private FlatButton teachButton;
	private FlatButton patrolClearButton;
	private FlatButton squadsButton;
	private FlatButton poolButton;
	private FlatButton requestButton;
	private boolean awaitingStock;
	private EditBox filterEdit;
	private EditBox stockEdit;
	private FlatButton stockButton;
	private FlatButton filterButton;
	private FlatButton filterToggle;
	private FlatButton startStopButton;
	private FlatButton schematicButton;
	// the name just chosen, kept until the synced state catches up so a quick Rot or Anchor click does not send the old one
	private String pendingSchematic;
	private int pendingSchematicTicks;
	private FlatButton anchorButton;
	private FlatButton rotateButton;
	private FlatButton mirrorButton;

	/**
	 * Hover text, drawn by hand rather than by {@link AbstractWidget#setTooltip}. A widget tooltip
	 * positions itself with the mouse coordinates it was rendered with, which here are already
	 * divided by {@link #uiScale}, and the deferred draw then happens outside the scaled matrix.
	 * The result lands nowhere near the cursor whenever the panel is shrunk.
	 */
	private record Hint(AbstractWidget widget, Component text) {}
	private record TextHint(int x, int y, int width, String full) {}

	private final List<Hint> hints = new ArrayList<>();
	private final List<TextHint> textHints = new ArrayList<>();

	private int assignmentY;
	private int markerSectionY;
	private int rightBtnX;
	private int innerLeft;
	private int filterToggleX;

	// Shrinks the whole panel when the screen is too small to fit it (large GUI scale).
	private float uiScale = 1f;

	public AISubMenuScreen(FakePlayerEntity entity, FakePlayerInventoryScreen parent) {
		super(Component.literal("Jobs"));
		this.entity = entity;
		this.parent = parent;
	}

	@Override public void onClose() {
		var mc = Minecraft.getInstance();
		if (hasParentMenu() && parent.getMenu().stillValid(mc.player)) mc.gui.setScreen(parent);
		else closeToWorld();
	}

	public boolean acceptStock(int entityId) {
		if (!awaitingStock || !hasParentMenu() || entity.getId() != entityId) return false;
		awaitingStock = false;
		return true;
	}

	private boolean hasParentMenu() {
		var player = Minecraft.getInstance().player;
		return player != null && player.containerMenu == parent.getMenu();
	}

	private void closeToWorld() {
		var mc = Minecraft.getInstance();
		if (hasParentMenu()) mc.player.closeContainer();
		else mc.gui.setScreen(null);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	protected void init() {
		super.init();
		hints.clear();
		if (entity == null) {
			closeToWorld();
			return;
		}

		this.uiScale = Math.min(1.0F, Math.min((float) this.width / (PANEL_W + 16), (float) this.height / (PANEL_H + 16)));
		int viewW = Math.round(this.width / this.uiScale);
		int viewH = Math.round(this.height / this.uiScale);
		int panelLeft = (viewW - PANEL_W) / 2;
		int panelTop = (viewH - PANEL_H) / 2;
		int innerLeft = panelLeft + PADDING;
		int innerRight = panelLeft + PANEL_W - PADDING;
		int innerWidth = innerRight - innerLeft;
		int rightBtnX = innerRight - RIGHT_BTN_W;

		FlatButton close = new FlatButton(innerRight - 14, panelTop + 6, 14, 14,
				Component.literal("x"),
				this::onClose)
				.noBackground()
				.noBorder()
				.withText(LedgerTheme.MUTED, LedgerTheme.RED);
		this.addRenderableWidget(close);

		assignmentY = panelTop + TITLE_H + 8;
		int y = assignmentY + CARD_HEADER_H;
		jobButton = new FlatButton(rightBtnX, y, RIGHT_BTN_W, BTN_H, Component.literal("Choose job"), () -> Minecraft.getInstance().gui.setScreen(new JobPickerScreen(this, entity)));
		this.addRenderableWidget(jobButton);

		noAiButton = new FlatButton(rightBtnX, y + ROW_H, RIGHT_BTN_W, BTN_H, Component.literal("Freeze"), this::toggleNoAi);
		this.addRenderableWidget(noAiButton);
		hints.add(new Hint(noAiButton, Component.literal("Freeze or unfreeze this fake player. Use Start Job to begin the selected job.")));
		bondButton = new FlatButton(rightBtnX, y + 2 * ROW_H, RIGHT_BTN_W, BTN_H, Component.literal("Bond"), this::toggleBond);
		this.addRenderableWidget(bondButton);

		markerSectionY = y + 3 * ROW_H + 9;
		this.rightBtnX = rightBtnX;
		this.innerLeft = innerLeft;
		this.filterToggleX = rightBtnX - FILTER_TOGGLE_W - FILTER_TOGGLE_GAP;

		// All marker widgets are created once; relayout() positions and shows only the ones the current job uses.
		waypointButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Get marker"), () -> giveMarker(AIMarkerItem.PURPOSE_WAYPOINT));
		this.addRenderableWidget(waypointButton);
		regionButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Get marker"), () -> giveMarker(AIMarkerItem.PURPOSE_REGION));
		this.addRenderableWidget(regionButton);
		depositButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Get marker"), () -> giveMarker(AIMarkerItem.PURPOSE_CHEST_PICKER, AIMarkerItem.CHEST_SLOT_DEPOSIT));
		this.addRenderableWidget(depositButton);
		sourceButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Get marker"), () -> giveMarker(AIMarkerItem.PURPOSE_CHEST_PICKER, AIMarkerItem.CHEST_SLOT_SOURCE));
		this.addRenderableWidget(sourceButton);
		teachButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Teach"), this::openTeach);
		this.addRenderableWidget(teachButton);
		patrolClearButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Clear"), this::clearPatrol);
		this.addRenderableWidget(patrolClearButton);
		squadsButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Squads"), () -> Minecraft.getInstance().gui.setScreen(new GuardSquadScreen(this, entity)));
		this.addRenderableWidget(squadsButton);
		hints.add(new Hint(squadsButton, Component.literal("Create or manage guard squads.")));
		filterEdit = new LedgerTheme.Field(this.font, innerLeft + FIELD_OFFSET, markerSectionY, FILTER_EDIT_W, BTN_H, Component.literal("Item filter"));
		filterEdit.setMaxLength(512);
		filterEdit.setValue(filterText(entity.getAIState()));
		this.addRenderableWidget(filterEdit);
		hints.add(new Hint(filterEdit, Component.literal(
				"Item/block ids or #tags, comma-separated. * or blank matches everything.")));
		filterButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H, Component.literal("Apply"), this::applyFilter);
		this.addRenderableWidget(filterButton);
		filterToggle = new FlatButton(filterToggleX, markerSectionY, FILTER_TOGGLE_W, BTN_H, Component.literal("ON"), this::toggleFilter);
		this.addRenderableWidget(filterToggle);
		poolButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Get marker"), () -> giveMarker(AIMarkerItem.PURPOSE_POOL));
		this.addRenderableWidget(poolButton);
		requestButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Browse"), this::browseStock);
		this.addRenderableWidget(requestButton);
		hints.add(new Hint(requestButton, Component.literal(
				"See what this quartermaster has pooled, and click to request it.")));
		stockEdit = new LedgerTheme.Field(this.font, innerLeft + FIELD_OFFSET, markerSectionY, FILTER_EDIT_W + FILTER_TOGGLE_W + FILTER_TOGGLE_GAP,
				BTN_H, Component.literal("Stock list"));
		stockEdit.setMaxLength(512);
		stockEdit.setValue(StockList.text(entity.getAIState()));
		this.addRenderableWidget(stockEdit);
		hints.add(new Hint(stockEdit, Component.literal(
				"Items to keep in stock, comma-separated, each with how many: minecraft:torch 64. "
						+ "This fake asks a quartermaster for whatever it is short of and keeps working.")));
		stockButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H, Component.literal("Apply"), this::applyStock);
		this.addRenderableWidget(stockButton);

		schematicButton = new FlatButton(innerLeft + FIELD_OFFSET, markerSectionY, FILTER_EDIT_W + FILTER_TOGGLE_W + FILTER_TOGGLE_GAP,
				BTN_H, schematicLabel(), this::openSchematicPicker);
		this.addRenderableWidget(schematicButton);
		hints.add(new Hint(schematicButton, Component.literal(
				"Pick a schematic, with a preview. Lists the files in schematics/, schematics/uploaded/<you>/ and config/players/schematics/. "
						+ "A structure id such as minecraft:igloo/top can be typed in the picker.")));
		anchorButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H, Component.literal("Get marker"), this::giveAnchor);
		this.addRenderableWidget(anchorButton);
		hints.add(new Hint(anchorButton, Component.literal(
				"Get an anchor marker. Right-click a block: the build's corner goes against that face, turned to face the way you look.")));
		rotateButton = new FlatButton(rightBtnX - ROT_BTN_W - FILTER_TOGGLE_GAP, markerSectionY, ROT_BTN_W, BTN_H,
				Component.literal("Turn 0°"), this::cycleRotation);
		this.addRenderableWidget(rotateButton);
		hints.add(new Hint(rotateButton, Component.literal("Turn the build a quarter turn clockwise.")));
		mirrorButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H, Component.literal("Mirror"), this::toggleMirror);
		this.addRenderableWidget(mirrorButton);
		hints.add(new Hint(mirrorButton, Component.literal("Flip the build left to right.")));

		int startStopY = panelTop + PANEL_H - PADDING - 22;
		startStopButton = new FlatButton(innerLeft, startStopY, innerWidth, 22, startStopLabel(), this::toggleRun).bold();
		this.addRenderableWidget(startStopButton);

		refreshLabels();
	}

	@Override
	public void tick() {
		super.tick();
		if (!hasParentMenu() || !parent.getMenu().stillValid(Minecraft.getInstance().player)) {
			closeToWorld();
			return;
		}
		refreshLabels();
	}

	private void refreshLabels() {
		AIState s = entity.getAIState();
		if (bondButton != null) bondButton.setMessage(bondButtonLabel(s));
		noAiButton.setMessage(Component.literal(entity.isNoAi() ? "Unfreeze" : "Freeze"));
		boolean guard = FPJobs.is(s.jobId(), FPJobs.GUARD);
		waypointButton.setMessage(Component.literal(guard ? "Add point" : "Get marker"));
		relayout(s);
		if (pendingSchematic != null && (BuilderParams.read(s).schematic().equals(pendingSchematic) || ++pendingSchematicTicks > PENDING_SCHEMATIC_TICKS)) {
			pendingSchematic = null;
		}
		if (schematicButton != null) schematicButton.setMessage(schematicLabel());
		if (stockEdit != null && !stockEdit.isFocused()) {
			String stored = StockList.text(s);
			if (!stored.equals(stockEdit.getValue())) stockEdit.setValue(stored);
		}
		if (patrolClearButton != null && patrolClearButton.visible) {
			patrolClearButton.active = GuardJobExecutor.readPatrolPoints(s).length > 0;
		}
		if (startStopButton != null) {
			startStopButton.setMessage(startStopLabel());
			boolean run = s.running();
			startStopButton.setColors(
					run ? STOP_BG : RUN_BG,
					run ? STOP_BG_HOVER : RUN_BG_HOVER,
					run ? STOP_BORDER : RUN_BORDER,
					run ? STOP_BORDER_HOVER : RUN_BORDER_HOVER,
					LedgerTheme.CREAM,
					LedgerTheme.CREAM);
		}
	}

	private List<JobRow> rowsFor(@Nullable JobType job) {
		return job == null ? List.of() : job.rows();
	}

	private void relayout(AIState s) {
		waypointButton.visible = false;
		regionButton.visible = false;
		depositButton.visible = false;
		sourceButton.visible = false;
		teachButton.visible = false;
		patrolClearButton.visible = false;
		UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
		squadsButton.visible = FPJobs.is(s.jobId(), FPJobs.GUARD) && self != null && self.equals(s.ownerUUID());
		filterButton.visible = false;
		filterEdit.visible = false;
		filterToggle.visible = false;
		poolButton.visible = false;
		requestButton.visible = false;
		stockButton.visible = false;
		stockEdit.visible = false;
		schematicButton.visible = false;
		anchorButton.visible = false;
		rotateButton.visible = false;
		mirrorButton.visible = false;
		List<JobRow> rows = rowsFor(s.job());
		int slot = 0;
		for (JobRow row : rows) {
			int btnY = markerSectionY + CARD_HEADER_H + slot * ROW_H;
			slot += rowSlots(row, s);
			switch (row) {
				case WAYPOINT -> place(waypointButton, btnY);
				case REGION -> place(regionButton, btnY);
				case DEPOSIT -> place(depositButton, btnY);
				case SOURCE -> place(sourceButton, btnY);
				case TEACH -> place(teachButton, btnY);
				case PATROL -> place(patrolClearButton, btnY);
				case POOL -> place(poolButton, btnY);
				case REQUEST -> place(requestButton, btnY);
				case STOCK -> {
					place(stockButton, btnY);
					stockEdit.setX(innerLeft + FIELD_OFFSET);
					stockEdit.setY(btnY);
					stockEdit.visible = true;
				}
				case SCHEMATIC -> {
					BuilderParams p = BuilderParams.read(s);
					place(anchorButton, btnY);
					schematicButton.setX(innerLeft + FIELD_OFFSET);
					schematicButton.setY(btnY);
					schematicButton.visible = true;
					rotateButton.setX(rightBtnX - ROT_BTN_W - FILTER_TOGGLE_GAP);
					rotateButton.setY(btnY + ROW_H);
					rotateButton.visible = true;
					rotateButton.setMessage(Component.literal("Turn " + p.rotation().ordinal() * 90 + "°"));
					place(mirrorButton, btnY + ROW_H);
					mirrorButton.setMessage(toggleLabel(p.mirror() == Mirror.NONE ? "Mirror off" : "Mirror on", p.mirror() != Mirror.NONE));
				}
				case FILTER -> {
					boolean disabled = filterDisabled(s);
					place(filterButton, btnY);
					filterButton.active = !disabled;
					filterEdit.setX(innerLeft + FIELD_OFFSET);
					filterEdit.setY(btnY);
					filterEdit.visible = true;
					filterToggle.setX(filterToggleX);
					filterToggle.setY(btnY);
					filterToggle.visible = true;
					filterToggle.setMessage(toggleLabel(disabled ? "OFF" : "ON", !disabled));
				}
			}
		}
		if (squadsButton.visible) place(squadsButton, markerSectionY + CARD_HEADER_H + slot * ROW_H);
	}

	private static int rowSlots(JobRow row, AIState state) {
		if (row == JobRow.SCHEMATIC) return 2;
		if (row != JobRow.PATROL) return 1;
		int count = GuardJobExecutor.readPatrolPoints(state).length;
		int details = Math.min(count, MAX_PATROL_POINTS_SHOWN) + (count > MAX_PATROL_POINTS_SHOWN ? 1 : 0);
		// Each coordinate line starts under the summary. Reserve its full height.
		return Math.max(1, Math.ceilDiv(16 + 10 * details, ROW_H));
	}

	private void place(FlatButton b, int y) {
		b.setX(rightBtnX);
		b.setY(y);
		b.visible = true;
	}

	private Component bondButtonLabel(AIState s) {
		UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
		boolean ours = s.hasOwner() && s.ownerUUID().equals(self);
		return Component.literal(ours ? "Unbond" : "Bond");
	}

	private static Component toggleLabel(String text, boolean on) {
		return Component.literal(text).withStyle(s -> s.withColor(TextColor.fromRgb((on ? LedgerTheme.GREEN : LedgerTheme.RED) & 0xFFFFFF)));
	}

	private Component startStopLabel() {
		boolean run = entity.getAIState().running();
		return Component.literal(run ? "STOP JOB" : "START JOB");
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
		textHints.clear();
		float scale = this.uiScale;
		int viewW = Math.round(this.width / scale);
		int viewH = Math.round(this.height / scale);
		int sMouseX = Math.round(mouseX / scale);
		int sMouseY = Math.round(mouseY / scale);
		ctx.pose().pushMatrix();
		ctx.pose().scale(scale, scale);

		ctx.fill(0, 0, viewW, viewH, LedgerTheme.SCRIM);
		int x = (viewW - PANEL_W) / 2;
		int y = (viewH - PANEL_H) / 2;

		LedgerTheme.leaf(ctx,x,y,PANEL_W,PANEL_H);
		ctx.fill(x+PADDING,y+TITLE_H-1,x+PANEL_W-PADDING,y+TITLE_H,LedgerTheme.RULE);
		drawTitle(ctx, x, y);
		AIState s = entity.getAIState();
		drawCard(ctx, assignmentY, 3 * ROW_H, "Assignment");
		int first = assignmentY + CARD_HEADER_H;
		drawField(ctx, first, "Job", jobLabel(s), LedgerTheme.INK);
		drawField(ctx, first + ROW_H, "Movement", entity.isNoAi() ? "Frozen" : "Allowed",
				entity.isNoAi() ? LedgerTheme.RED : LedgerTheme.INK);
		drawOwnerRow(ctx, first + 2 * ROW_H, s);

		List<JobRow> rows = rowsFor(s.job());
		int bodyRows = rows.stream().mapToInt(row -> rowSlots(row, s)).sum() + (squadsButton.visible ? 1 : 0);
		drawCard(ctx, markerSectionY, Math.max(1, bodyRows) * ROW_H, "Job setup");
		int slot = 0;
		for (JobRow row : rows) {
			int rowY = markerSectionY + CARD_HEADER_H + slot * ROW_H;
			slot += rowSlots(row, s);
			switch (row) {
				case WAYPOINT -> {
					if (FPJobs.is(s.jobId(), FPJobs.GUARD)) label(ctx, rowY, "Patrol marker");
					else drawMarkerRow(ctx, rowY, crafterActive() ? "Crafting table" : "Waypoint", s.waypoint());
				}
				case REGION -> {
					boolean firstCorner = s.regionA() != null;
					boolean secondCorner = s.regionB() != null;
					drawField(ctx, rowY, "Work area", !firstCorner ? "Not marked" : secondCorner ? "Marked" : "Needs corner 2",
							!firstCorner ? LedgerTheme.MUTED : secondCorner ? LedgerTheme.INK : LedgerTheme.WARN);
				}
				case DEPOSIT -> drawMarkerRow(ctx, rowY, "Drop-off", s.depositChest());
				case SOURCE -> drawMarkerRow(ctx, rowY, "Pickup", s.sourceChest());
				case POOL -> {
					int pooled = StoragePool.read(s).size();
					drawField(ctx, rowY, "Storage pool", pooled + (pooled == 1 ? " container" : " containers"),
							pooled == 0 ? LedgerTheme.MUTED : LedgerTheme.INK);
				}
				case REQUEST -> label(ctx, rowY, "Request items");
				case STOCK -> label(ctx, rowY, "Stock list");
				case TEACH -> {
					CompoundTag recipe = s.jobParams().getCompoundOrEmpty("Recipe");
					drawField(ctx, rowY, "Recipe", recipe.isEmpty() ? "Not learned" : "Learned",
							recipe.isEmpty() ? LedgerTheme.MUTED : LedgerTheme.INK);
				}
				case FILTER -> label(ctx, rowY, "Item filter");
				case SCHEMATIC -> {
					label(ctx, rowY, "Schematic");
					BlockPos anchor = BuilderParams.read(s).anchor();
					label(ctx, rowY + ROW_H, "Build anchor");
					drawValue(ctx, rowY + ROW_H, innerLeft + FIELD_OFFSET, rotateButton.getX() - 4,
							anchor == null ? "Not set" : coordinates(anchor), anchor == null ? LedgerTheme.MUTED : LedgerTheme.INK);
				}
				case PATROL -> drawPatrolRow(ctx, rowY, s);
			}
		}
		if (squadsButton.visible) label(ctx, markerSectionY + CARD_HEADER_H + slot * ROW_H, "Guard squads");
		if (bodyRows == 0) {
			drawValue(ctx, markerSectionY + CARD_HEADER_H, innerLeft, rightBtnX,
					"No setup needed for this job.", LedgerTheme.MUTED);
		}
		LedgerTheme.field(ctx, filterEdit);
		LedgerTheme.field(ctx, stockEdit);
		String status = s.running() ? entity.isNoAi() ? "Job running / Movement frozen" : "Job running" : "Job stopped";
		ctx.text(this.font, status, innerLeft, startStopButton.getY() - 12,
				s.running() ? LedgerTheme.GREEN : LedgerTheme.MUTED, false);

		super.extractRenderState(ctx, sMouseX, sMouseY, partialTick);
		ctx.pose().popMatrix();

		drawHint(ctx, sMouseX, sMouseY, mouseX, mouseY);
	}

	private void drawHint(GuiGraphicsExtractor ctx, int sMouseX, int sMouseY, int mouseX, int mouseY) {
		for (Hint hint : hints) {
			if (!hint.widget().visible || !hint.widget().isMouseOver(sMouseX, sMouseY)) continue;
			ctx.setTooltipForNextFrame(this.font, this.font.split(hint.text(), 180), mouseX, mouseY);
			return;
		}
		for (TextHint hint : textHints) {
			if (sMouseX >= hint.x() && sMouseX < hint.x() + hint.width()
					&& sMouseY >= hint.y() && sMouseY < hint.y() + font.lineHeight) {
				ctx.setTooltipForNextFrame(font, font.split(Component.literal(hint.full()), 180), mouseX, mouseY);
				return;
			}
		}
	}

	private String fitLabel(String text, int x, int y, int width) {
		if (font.width(text) <= width) return text;
		textHints.add(new TextHint(x, y, width, text));
		return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
	}

	// Map real cursor coordinates into the scaled panel space so widget hit-testing lines up.
	private MouseButtonEvent scaled(MouseButtonEvent event) {
		return new MouseButtonEvent(event.x() / this.uiScale, event.y() / this.uiScale, event.buttonInfo());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return super.mouseClicked(scaled(event), doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		return super.mouseReleased(scaled(event));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		return super.mouseDragged(scaled(event), dragX / this.uiScale, dragY / this.uiScale);
	}

	private void drawTitle(GuiGraphicsExtractor ctx, int x, int y) {
		MutableComponent title = Component.literal("Jobs").withStyle(s -> s.withColor(TextColor.fromRgb(LedgerTheme.ACCENT & 0xFFFFFF)).withBold(true));
		title.append(Component.literal("  -  ").withStyle(s -> s.withColor(TextColor.fromRgb(LedgerTheme.MUTED & 0xFFFFFF))));
		int nameX = x + PADDING + font.width(title);
		int closeX = x + PANEL_W - PADDING - 14;
		String name = fitLabel(entity.getSkinData().name(), nameX, y + 9, closeX - nameX - 4);
		title.append(Component.literal(name).withStyle(s -> s.withColor(TextColor.fromRgb(LedgerTheme.MUTED & 0xFFFFFF))));
		ctx.text(this.font, title, x + PADDING, y + 9, 0xFFFFFFFF, false);
	}

	private void drawCard(GuiGraphicsExtractor ctx, int y, int bodyHeight, String title) {
		int left = innerLeft - CARD_INSET;
		int right = rightBtnX + RIGHT_BTN_W + CARD_INSET;
		int bottom = y + CARD_HEADER_H + bodyHeight + 2;
		ctx.fill(left, y, right, bottom, LedgerTheme.RULE);
		ctx.fill(left + 1, y + 1, right - 1, bottom - 1, 0xFFFFE7BB);
		ctx.fill(left + 1, y + 1, right - 1, y + CARD_HEADER_H - 2, LedgerTheme.PAPER_SHADE);
		ctx.text(this.font, Component.literal(title).withStyle(style -> style.withBold(true)),
				innerLeft, y + 4, LedgerTheme.ACCENT, false);
	}

	private void label(GuiGraphicsExtractor ctx, int y, String text) {
		ctx.text(this.font, text, innerLeft, y + (BTN_H - font.lineHeight) / 2, LedgerTheme.INK, false);
	}

	private void drawValue(GuiGraphicsExtractor ctx, int y, int left, int right, String value, int color) {
		int textY = y + (BTN_H - font.lineHeight) / 2;
		ctx.text(this.font, fitLabel(value, left, textY, right - left), left, textY, color, false);
	}

	private void drawField(GuiGraphicsExtractor ctx, int y, String name, String value, int color) {
		label(ctx, y, name);
		drawValue(ctx, y, innerLeft + FIELD_OFFSET, rightBtnX - 5, value, color);
	}

	private void drawOwnerRow(GuiGraphicsExtractor ctx, int y, AIState s) {
		UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
		boolean ours = s.hasOwner() && s.ownerUUID().equals(self);
		drawField(ctx, y, "Owner", ours ? "You" : s.hasOwner() ? "Another player" : "Unbonded",
				s.hasOwner() ? LedgerTheme.INK : LedgerTheme.MUTED);
	}

	/** An unresolved job shows its raw id, so a player can see which mod is missing. */
	private String jobLabel(AIState s) {
		JobType job = s.job();
		return job == null ? s.jobId() + " (missing)" : job.displayName().getString();
	}

	private static String coordinates(BlockPos pos) {
		return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
	}

	private void drawMarkerRow(GuiGraphicsExtractor ctx, int y, String name, BlockPos pos) {
		drawField(ctx, y, name, pos == null ? "Not marked" : coordinates(pos),
				pos == null ? LedgerTheme.MUTED : LedgerTheme.INK);
	}

	private void drawPatrolRow(GuiGraphicsExtractor ctx, int y, AIState s) {
		long[] points = GuardJobExecutor.readPatrolPoints(s);
		int count = points.length;
		int radius = GuardJobExecutor.readRadius(s);
		String value = count + (count == 1 ? " point" : " points") + " / " + radius + "m";
		drawField(ctx, y, "Patrol route", value, count == 0 ? LedgerTheme.MUTED : LedgerTheme.INK);
		int shown = Math.min(count, MAX_PATROL_POINTS_SHOWN);
		for (int i = 0; i < shown; i++) {
			int rowY = y + 16 + i * 10;
			drawValue(ctx, rowY, innerLeft + 4, innerLeft + 17, Integer.toString(i + 1), LedgerTheme.MUTED);
			drawValue(ctx, rowY, innerLeft + 20, rightBtnX - 5, coordinates(BlockPos.of(points[i])), LedgerTheme.INK);
		}
		if (count > shown) {
			drawValue(ctx, y + 16 + shown * 10, innerLeft + 20, rightBtnX - 5,
					(count - shown) + " more points", LedgerTheme.MUTED);
		}
	}

	@Override
	public void removed() {
		super.removed();
		pendingSchematic = null;
		awaitingStock = false;
	}

	private EditBox focusedVisibleEdit() {
		if (filterEdit!=null && filterEdit.isVisible() && filterEdit.isFocused()) return filterEdit;
		if (stockEdit!=null && stockEdit.isVisible() && stockEdit.isFocused()) return stockEdit;
		return null;
	}

	@Override public boolean keyPressed(KeyEvent event) {
		EditBox edit=focusedVisibleEdit();
		if (edit!=null && event.key()!=InputConstants.KEY_ESCAPE && event.key()!=InputConstants.KEY_TAB) {
			edit.keyPressed(event);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override public boolean charTyped(CharacterEvent event) {
		EditBox edit=focusedVisibleEdit();
		return edit==null?super.charTyped(event):edit.charTyped(event);
	}

	private void toggleBond() {
		AIState s = entity.getAIState();
		UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
		boolean ours = s.hasOwner() && s.ownerUUID().equals(self);
		Network.getNetworkHandler().sendToServer(new BondPacketC2S(entity.getId(), !ours));
	}

	private void toggleNoAi() {
		boolean newNoAi = !entity.isNoAi();
		Network.getNetworkHandler().sendToServer(new ToggleFakePlayerFlagPacketC2S(entity.getId(), ToggleFakePlayerFlagPacketC2S.FLAG_NO_AI, newNoAi));
	}


	private void giveMarker(byte mode) {
		giveMarker(mode, AIMarkerItem.CHEST_SLOT_DEPOSIT);
	}

	private void giveMarker(byte mode, byte slot) {
		Network.getNetworkHandler().sendToServer(new GiveAIMarkerPacketC2S(entity.getId(), mode, slot));
		closeToWorld();
	}

	private boolean crafterActive() {
		return FPJobs.is(entity.getAIState().jobId(), FPJobs.CRAFTER);
	}

	private void openTeach() {
		closeToWorld();
		Network.getNetworkHandler().sendToServer(new OpenCrafterLearnPacketC2S(entity.getId()));
	}

	private void browseStock() {
		awaitingStock = true;
		Network.getNetworkHandler().sendToServer(new RequestStockPacketC2S(entity.getId()));
	}

	private void applyStock() {
		if (stockEdit == null) return;
		Network.getNetworkHandler().sendToServer(new SetStockListPacketC2S(entity.getId(), stockEdit.getValue()));
	}

	private void applyFilter() {
		if (filterEdit == null) return;
		String value = filterEdit.getValue();
		String toSend = value.isBlank() ? "*" : value;
		Network.getNetworkHandler().sendToServer(new SetAIFilterPacketC2S(entity.getId(), toSend));
		if (toSend.equals("*")) filterEdit.setValue("");
	}

	// Blank box <=> filter disabled <=> stored value "*". Never surfaces the literal "*" to the user.
	private void toggleFilter() {
		if (filterEdit == null) return;
		if (filterDisabled(entity.getAIState())) {
			String value = filterEdit.getValue().isBlank() ? "c:ores" : filterEdit.getValue();
			filterEdit.setValue(value);
			Network.getNetworkHandler().sendToServer(new SetAIFilterPacketC2S(entity.getId(), value));
		} else {
			filterEdit.setValue("");
			Network.getNetworkHandler().sendToServer(new SetAIFilterPacketC2S(entity.getId(), "*"));
		}
	}

	// An absent Tag means "no filter ever set", and that means different things per job: the miner
	// defaults to ore-only ("c:ores"), the courier defaults to match-all ("*") - see
	// CourierJobExecutor#matchesFilter. The canonical constants (MinerJobExecutor.DEFAULT_FILTER,
	// SetAIFilterPacketC2S.DEFAULT_FILTER) are private and live under entities/ai/** and network/c2s/**,
	// which this branch doesn't own, so the literals are duplicated here rather than shared.
	private String defaultFilterFor(Identifier jobId) {
		return FPJobs.is(jobId, FPJobs.COURIER) ? "*" : "c:ores";
	}

	private String effectiveFilterTag(AIState s) {
		String def = defaultFilterFor(s.jobId());
		String tag = s.filter().getStringOr("Tag", def);
		return tag.isBlank() ? def : tag;
	}

	private boolean filterDisabled(AIState s) {
		return effectiveFilterTag(s).equals("*");
	}

	private String filterText(AIState state) {
		String tag = effectiveFilterTag(state);
		return tag.equals("*") ? "" : tag;
	}

	private String schematicName() {
		return pendingSchematic != null ? pendingSchematic : BuilderParams.read(entity.getAIState()).schematic();
	}

	private Component schematicLabel() {
		String name = schematicName();
		if (name.isBlank()) return Component.literal("Choose schematic...");
		int max = FILTER_EDIT_W + FILTER_TOGGLE_W + FILTER_TOGGLE_GAP - 8;
		return Component.literal(this.font.width(name) <= max ? name : this.font.plainSubstrByWidth(name, max - this.font.width("...")) + "...");
	}

	private void openSchematicPicker() {
		Minecraft.getInstance().gui.setScreen(new SchematicPickerScreen(this, entity, schematicName()));
	}

	/** What Enter used to send from the name field, for a name chosen in the picker. */
	String currentSchematic() {
		return schematicName();
	}

	void chooseSchematic(String name) {
		BuilderParams p = BuilderParams.read(entity.getAIState());
		pendingSchematic = name.trim();
		pendingSchematicTicks = 0;
		sendBuild(p.rotation().ordinal(), p.mirror().ordinal());
	}

	private void sendBuild(int rotation, int mirror) {
		BuilderParams p = BuilderParams.read(entity.getAIState());
		Network.getNetworkHandler().sendToServer(new SetBuildPacketC2S(entity.getId(), schematicName(), rotation, mirror, p.clear()));
	}

	private void cycleRotation() {
		BuilderParams p = BuilderParams.read(entity.getAIState());
		sendBuild((p.rotation().ordinal() + 1) % Rotation.values().length, p.mirror().ordinal());
	}

	private void toggleMirror() {
		BuilderParams p = BuilderParams.read(entity.getAIState());
		sendBuild(p.rotation().ordinal(), p.mirror() == Mirror.NONE ? Mirror.LEFT_RIGHT.ordinal() : Mirror.NONE.ordinal());
	}

	private void giveAnchor() {
		BuilderParams p = BuilderParams.read(entity.getAIState());
		sendBuild(p.rotation().ordinal(), p.mirror().ordinal());
		giveMarker(AIMarkerItem.PURPOSE_ANCHOR);
	}

	private void toggleRun() {
		Network.getNetworkHandler().sendToServer(new StartStopJobPacketC2S(entity.getId(), !entity.getAIState().running()));
	}

	private void clearPatrol() {
		Network.getNetworkHandler().sendToServer(new ClearPatrolPacketC2S(entity.getId()));
	}
}
