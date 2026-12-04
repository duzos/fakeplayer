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
import dev.duzo.players.network.c2s.SetJobPacketC2S;
import dev.duzo.players.network.c2s.SetStockListPacketC2S;
import dev.duzo.players.network.c2s.StartStopJobPacketC2S;
import dev.duzo.players.network.c2s.ToggleFakePlayerFlagPacketC2S;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class AISubMenuScreen extends Screen {
	private static final int PANEL_W = 240;
	private static final int PANEL_H = 298;
	private static final int PADDING = 14;
	private static final int TITLE_H = 26;
	private static final int ROW_H = 18;
	private static final int MAX_PATROL_POINTS_SHOWN = 4;
	private static final int BTN_H = 16;
	private static final int RIGHT_BTN_W = 64;
	private static final int FILTER_EDIT_W = 58;
	private static final int FILTER_TOGGLE_W = 30;
	private static final int FILTER_TOGGLE_GAP = 4;
	private static final int ROT_BTN_W = 48;
	private static final int PENDING_SCHEMATIC_TICKS = 200;

	private static final int COL_PANEL = 0xFF11171F;
	private static final int COL_PANEL_BORDER = 0xFF2A3548;
	private static final int COL_PANEL_TOP = 0xFF1F262E;
	private static final int COL_TITLE_BAR = 0xFF161C24;
	private static final int COL_ACCENT = 0xFF2EC4FF;
	private static final int COL_DIVIDER = 0xFF222932;
	private static final int COL_LABEL = 0xFF6B7787;
	private static final int COL_BODY = 0xFFE6EAEF;
	private static final int COL_MUTED = 0xFF8E97A4;
	private static final int COL_GREEN = 0xFF54E08C;
	private static final int COL_YELLOW = 0xFFE7C44F;
	private static final int COL_RED = 0xFFE76060;
	private static final int COL_AQUA = 0xFF55EAFF;

	private static final int RUN_BG = 0xFF1B3A28;
	private static final int RUN_BG_HOVER = 0xFF265A3A;
	private static final int RUN_BORDER = 0xFF2F5A40;
	private static final int RUN_BORDER_HOVER = 0xFF54E08C;
	private static final int STOP_BG = 0xFF3A1E1E;
	private static final int STOP_BG_HOVER = 0xFF5A2A2A;
	private static final int STOP_BORDER = 0xFF5A2F2F;
	private static final int STOP_BORDER_HOVER = 0xFFE76060;

	private final FakePlayerEntity entity;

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

	private int ownerSectionY;
	private int behaviourSectionY;
	private int markerSectionY;
	private int rightBtnX;
	private int innerLeft;
	private int filterToggleX;

	// Shrinks the whole panel when the screen is too small to fit it (large GUI scale).
	private float uiScale = 1f;

	public AISubMenuScreen(FakePlayerEntity entity) {
		super(Component.literal("AI"));
		this.entity = entity;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	protected void init() {
		super.init();
		hints.clear();
		if (entity == null) {
			Minecraft.getInstance().setScreen(null);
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
				() -> Minecraft.getInstance().setScreen(null))
				.noBackground()
				.noBorder()
				.withText(0xFF8E97A4, 0xFFE76060);
		this.addRenderableWidget(close);

		int y = panelTop + TITLE_H + 8;

		ownerSectionY = y;
		y += 14;
		bondButton = new FlatButton(rightBtnX, y, RIGHT_BTN_W, BTN_H, Component.literal("Bond"), this::toggleBond);
		this.addRenderableWidget(bondButton);
		y += BTN_H + 8;

		behaviourSectionY = y;
		y += 14;
		noAiButton = new FlatButton(rightBtnX, y, RIGHT_BTN_W, BTN_H, Component.literal("No AI"), this::toggleNoAi);
		this.addRenderableWidget(noAiButton);
		y += ROW_H;
		jobButton = new FlatButton(rightBtnX, y, RIGHT_BTN_W, BTN_H, Component.literal("Cycle"), (FlatButton.ShiftPressHandler) shift -> cycleJob(shift ? -1 : 1));
		this.addRenderableWidget(jobButton);
		hints.add(new Hint(jobButton, Component.literal("Click for the next job, shift-click to go back.")));
		y += BTN_H + 8;

		markerSectionY = y;
		this.rightBtnX = rightBtnX;
		this.innerLeft = innerLeft;
		this.filterToggleX = rightBtnX - FILTER_TOGGLE_W - FILTER_TOGGLE_GAP;

		// All marker widgets are created once; relayout() positions and shows only the ones the current job uses.
		waypointButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Mark"), () -> giveMarker(AIMarkerItem.PURPOSE_WAYPOINT));
		this.addRenderableWidget(waypointButton);
		regionButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Mark"), () -> giveMarker(AIMarkerItem.PURPOSE_REGION));
		this.addRenderableWidget(regionButton);
		depositButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Mark"), () -> giveMarker(AIMarkerItem.PURPOSE_CHEST_PICKER, AIMarkerItem.CHEST_SLOT_DEPOSIT));
		this.addRenderableWidget(depositButton);
		sourceButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Mark"), () -> giveMarker(AIMarkerItem.PURPOSE_CHEST_PICKER, AIMarkerItem.CHEST_SLOT_SOURCE));
		this.addRenderableWidget(sourceButton);
		teachButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Teach"), this::openTeach);
		this.addRenderableWidget(teachButton);
		patrolClearButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Clear"), this::clearPatrol);
		this.addRenderableWidget(patrolClearButton);
		squadsButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Squads"), () -> Minecraft.getInstance().setScreen(new GuardSquadScreen(this, entity)));
		this.addRenderableWidget(squadsButton);
		hints.add(new Hint(squadsButton, Component.literal("Create or manage guard squads.")));
		filterEdit = new EditBox(this.font, innerLeft + 52, markerSectionY, FILTER_EDIT_W, BTN_H, Component.literal("filter"));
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
				Component.literal("Mark"), () -> giveMarker(AIMarkerItem.PURPOSE_POOL));
		this.addRenderableWidget(poolButton);
		requestButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H,
				Component.literal("Browse"), this::browseStock);
		this.addRenderableWidget(requestButton);
		hints.add(new Hint(requestButton, Component.literal(
				"See what this quartermaster has pooled, and click to request it.")));
		stockEdit = new EditBox(this.font, innerLeft + 52, markerSectionY, FILTER_EDIT_W + FILTER_TOGGLE_W + FILTER_TOGGLE_GAP,
				BTN_H, Component.literal("stock"));
		stockEdit.setMaxLength(512);
		stockEdit.setValue(StockList.text(entity.getAIState()));
		this.addRenderableWidget(stockEdit);
		hints.add(new Hint(stockEdit, Component.literal(
				"Items to keep in stock, comma-separated, each with how many: minecraft:torch 64. "
						+ "This fake asks a quartermaster for whatever it is short of and keeps working.")));
		stockButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H, Component.literal("Apply"), this::applyStock);
		this.addRenderableWidget(stockButton);

		schematicButton = new FlatButton(innerLeft + 52, markerSectionY, FILTER_EDIT_W + FILTER_TOGGLE_W + FILTER_TOGGLE_GAP,
				BTN_H, schematicLabel(), this::openSchematicPicker);
		this.addRenderableWidget(schematicButton);
		hints.add(new Hint(schematicButton, Component.literal(
				"Pick a schematic, with a preview. Lists the files in schematics/, schematics/uploaded/<you>/ and config/players/schematics/. "
						+ "A structure id such as minecraft:igloo/top can be typed in the picker.")));
		anchorButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H, Component.literal("Anchor"), this::giveAnchor);
		this.addRenderableWidget(anchorButton);
		hints.add(new Hint(anchorButton, Component.literal(
				"Get an anchor marker. Right-click a block: the build's corner goes against that face, turned to face the way you look.")));
		rotateButton = new FlatButton(rightBtnX - ROT_BTN_W - FILTER_TOGGLE_GAP, markerSectionY, ROT_BTN_W, BTN_H,
				Component.literal("Rot 0"), this::cycleRotation);
		this.addRenderableWidget(rotateButton);
		hints.add(new Hint(rotateButton, Component.literal("Turn the build a quarter turn clockwise.")));
		mirrorButton = new FlatButton(rightBtnX, markerSectionY, RIGHT_BTN_W, BTN_H, Component.literal("Mirror"), this::toggleMirror);
		this.addRenderableWidget(mirrorButton);
		hints.add(new Hint(mirrorButton, Component.literal("Flip the build left to right.")));

		int startStopY = markerSectionY + 18 + 5 * ROW_H + 30;
		startStopButton = new FlatButton(innerLeft, startStopY, innerWidth, 22, startStopLabel(), this::toggleRun).bold();
		this.addRenderableWidget(startStopButton);

		refreshLabels();
	}

	@Override
	public void tick() {
		super.tick();
		refreshLabels();
	}

	private void refreshLabels() {
		AIState s = entity.getAIState();
		if (bondButton != null) bondButton.setMessage(bondButtonLabel(s));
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
					run ? 0xFFFF8A8A : 0xFF8AFFB0,
					run ? 0xFFFFC0C0 : 0xFFC0FFD0);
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
			int btnY = markerSectionY + 18 + slot * ROW_H - 4;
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
					stockEdit.setX(innerLeft + 52);
					stockEdit.setY(btnY);
					stockEdit.visible = true;
				}
				case SCHEMATIC -> {
					BuilderParams p = BuilderParams.read(s);
					place(anchorButton, btnY);
					schematicButton.setX(innerLeft + 52);
					schematicButton.setY(btnY);
					schematicButton.visible = true;
					rotateButton.setX(rightBtnX - ROT_BTN_W - FILTER_TOGGLE_GAP);
					rotateButton.setY(btnY + ROW_H);
					rotateButton.visible = true;
					rotateButton.setMessage(Component.literal("Rot " + p.rotation().ordinal() * 90));
					place(mirrorButton, btnY + ROW_H);
					mirrorButton.setMessage(toggleLabel(p.mirror() == Mirror.NONE ? "Mirror off" : "Mirror on", p.mirror() != Mirror.NONE));
				}
				case FILTER -> {
					boolean disabled = filterDisabled(s);
					place(filterButton, btnY);
					filterButton.active = !disabled;
					filterEdit.setX(innerLeft + 52);
					filterEdit.setY(btnY);
					filterEdit.visible = true;
					filterToggle.setX(filterToggleX);
					filterToggle.setY(btnY);
					filterToggle.visible = true;
					filterToggle.setMessage(toggleLabel(disabled ? "OFF" : "ON", !disabled));
				}
			}
		}
		if (squadsButton.visible) place(squadsButton, markerSectionY + 18 + slot * ROW_H - 4);
	}

	private static int rowSlots(JobRow row, AIState state) {
		if (row == JobRow.SCHEMATIC) return 2;
		if (row != JobRow.PATROL) return 1;
		int count = GuardJobExecutor.readPatrolPoints(state).length;
		int details = Math.min(count, MAX_PATROL_POINTS_SHOWN) + (count > MAX_PATROL_POINTS_SHOWN ? 1 : 0);
		// Each patrol detail is 10px high. Reserve room for it and the next row's button.
		return Math.max(1, (14 + 10 * details + ROW_H - 1) / ROW_H);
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
		return Component.literal(text).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	private Component startStopLabel() {
		boolean run = entity.getAIState().running();
		return Component.literal(run ? "STOP JOB" : "START JOB");
	}

	@Override
	public void render(GuiGraphics ctx, int mouseX, int mouseY, float partialTick) {
		textHints.clear();
		float scale = this.uiScale;
		int viewW = Math.round(this.width / scale);
		int viewH = Math.round(this.height / scale);
		int sMouseX = Math.round(mouseX / scale);
		int sMouseY = Math.round(mouseY / scale);
		ctx.pose().pushPose();
		ctx.pose().scale(scale, scale, 1.0F);

		ctx.fill(0, 0, viewW, viewH, 0xA0050709);
		int x = (viewW - PANEL_W) / 2;
		int y = (viewH - PANEL_H) / 2;

		ctx.fill(x - 2, y - 2, x + PANEL_W + 2, y + PANEL_H + 2, 0xFF000000);
		ctx.fill(x - 1, y - 1, x + PANEL_W + 1, y + PANEL_H + 1, COL_PANEL_BORDER);
		ctx.fill(x, y, x + PANEL_W, y + PANEL_H, COL_PANEL);
		ctx.fill(x, y, x + PANEL_W, y + 1, COL_PANEL_TOP);
		ctx.fill(x, y, x + PANEL_W, y + TITLE_H, COL_TITLE_BAR);
		ctx.fill(x + PADDING, y + TITLE_H - 1, x + PANEL_W - PADDING, y + TITLE_H, COL_ACCENT);

		drawTitle(ctx, x, y);

		AIState s = entity.getAIState();

		drawSectionHeader(ctx, x, ownerSectionY, "OWNER");
		drawOwnerRow(ctx, x, ownerSectionY + 18, s);

		drawSectionHeader(ctx, x, behaviourSectionY, "BEHAVIOUR");
		drawAiRow(ctx, x, behaviourSectionY + 18);
		drawJobRow(ctx, x, behaviourSectionY + 18 + ROW_H, s);

		List<JobRow> rows = rowsFor(s.job());
		if (!rows.isEmpty()) drawSectionHeader(ctx, x, markerSectionY, "MARKERS");
		int slot = 0;
		for (JobRow row : rows) {
			int rowY = markerSectionY + 18 + slot * ROW_H;
			slot += rowSlots(row, s);
			switch (row) {
				case WAYPOINT -> drawWaypointRow(ctx, x, rowY, s);
				case REGION -> drawRegionRow(ctx, x, rowY, s);
				case DEPOSIT -> drawMarkerRow(ctx, x, rowY, "Deposit", s.depositChest());
				case SOURCE -> drawMarkerRow(ctx, x, rowY, "Source", s.sourceChest());
				case POOL -> {
					int pooled = StoragePool.read(s).size();
					drawChip(ctx, x + PADDING, rowY, pooled == 0 ? COL_MUTED : COL_GREEN,
							pooled == 0 ? "Pool  unset" : "Pool  " + pooled + (pooled == 1 ? " container" : " containers"),
							pooled == 0 ? COL_MUTED : COL_BODY);
				}
				case REQUEST -> drawChip(ctx, x + PADDING, rowY, COL_AQUA, "Request", COL_BODY);
				case STOCK -> {
					boolean set = !StockList.isEmpty(s);
					drawChip(ctx, x + PADDING, rowY, set ? COL_GREEN : COL_MUTED, "Stock",
							set ? COL_BODY : COL_MUTED);
				}
				case TEACH -> {
					CompoundTag recipe = s.jobParams().getCompound("Recipe");
					boolean learned = !recipe.isEmpty();
					drawChip(ctx, x + PADDING, rowY,
							learned ? COL_GREEN : COL_MUTED,
							learned ? "Recipe  learned" : "Recipe  teach one",
							learned ? COL_BODY : COL_MUTED);
				}
				case FILTER -> drawChip(ctx, x + PADDING, rowY, COL_AQUA, "Filter", COL_BODY);
				case SCHEMATIC -> {
					BuilderParams p = BuilderParams.read(s);
					boolean named = !p.schematic().isBlank();
					drawChip(ctx, x + PADDING, rowY, named ? COL_GREEN : COL_MUTED, "Plan", named ? COL_BODY : COL_MUTED);
					BlockPos at = p.anchor();
					String text = at == null ? "No anchor" : "At " + at.getX() + "," + at.getY() + "," + at.getZ();
					if (this.font.width(text) > 84) text = "Anchor set";
					drawChip(ctx, x + PADDING, rowY + ROW_H, at == null ? COL_MUTED : COL_GREEN, text, at == null ? COL_MUTED : COL_BODY);
				}
				case PATROL -> drawPatrolRow(ctx, x, rowY, s);
			}
		}

		if (squadsButton.visible) drawChip(ctx, x + PADDING, markerSectionY + 18 + slot * ROW_H, COL_AQUA, "Guard squads", COL_BODY);

		super.render(ctx, sMouseX, sMouseY, partialTick);
		ctx.pose().popPose();

		drawHint(ctx, sMouseX, sMouseY, mouseX, mouseY);
	}

	private void drawHint(GuiGraphics ctx, int sMouseX, int sMouseY, int mouseX, int mouseY) {
		for (Hint hint : hints) {
			if (!hint.widget().visible || !hint.widget().isMouseOver(sMouseX, sMouseY)) continue;
			ctx.renderTooltip(this.font, this.font.split(hint.text(), 180), mouseX, mouseY);
			return;
		}
		for (TextHint hint : textHints) {
			if (sMouseX >= hint.x() && sMouseX < hint.x() + hint.width()
					&& sMouseY >= hint.y() && sMouseY < hint.y() + font.lineHeight) {
				ctx.renderTooltip(font, font.split(Component.literal(hint.full()), 180), mouseX, mouseY);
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
	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		return super.mouseClicked(mouseX / this.uiScale, mouseY / this.uiScale, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		return super.mouseReleased(mouseX / this.uiScale, mouseY / this.uiScale, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		return super.mouseDragged(mouseX / this.uiScale, mouseY / this.uiScale, button, dragX / this.uiScale, dragY / this.uiScale);
	}

	private void drawTitle(GuiGraphics ctx, int x, int y) {
		MutableComponent title = Component.literal("AI").withStyle(s -> s.withColor(TextColor.fromRgb(COL_AQUA & 0xFFFFFF)).withBold(true));
		title.append(Component.literal("  -  ").withStyle(s -> s.withColor(TextColor.fromRgb(COL_LABEL & 0xFFFFFF))));
		int nameX = x + PADDING + font.width(title);
		int closeX = x + PANEL_W - PADDING - 14;
		String name = fitLabel(entity.getSkinData().name(), nameX, y + 9, closeX - nameX - 4);
		title.append(Component.literal(name).withStyle(s -> s.withColor(TextColor.fromRgb(COL_LABEL & 0xFFFFFF))));
		ctx.drawString(this.font, title, x + PADDING, y + 9, 0xFFFFFFFF, false);
	}

	private void drawSectionHeader(GuiGraphics ctx, int panelX, int y, String label) {
		ctx.drawString(this.font, Component.literal(label).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(COL_LABEL & 0xFFFFFF))),
				panelX + PADDING, y, 0xFFFFFFFF, false);
		int textW = this.font.width(label);
		int lineLeft = panelX + PADDING + textW + 6;
		int lineRight = panelX + PANEL_W - PADDING;
		ctx.fill(lineLeft, y + 3, lineRight, y + 4, COL_DIVIDER);
	}

	private void drawOwnerRow(GuiGraphics ctx, int panelX, int y, AIState s) {
		UUID self = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
		boolean ours = s.hasOwner() && s.ownerUUID().equals(self);
		int dot;
		String text;
		int textColor;
		if (ours) {
			dot = COL_GREEN; text = "bonded to you"; textColor = COL_BODY;
		} else if (s.hasOwner()) {
			dot = COL_RED; text = "owned by another"; textColor = COL_MUTED;
		} else {
			dot = COL_MUTED; text = "no owner"; textColor = COL_BODY;
		}
		drawChip(ctx, panelX + PADDING, y, dot, text, textColor);
	}

	private void drawAiRow(GuiGraphics ctx, int panelX, int y) {
		boolean on = !entity.isNoAi();
		int dot = on ? COL_GREEN : COL_RED;
		String text = on ? "AI active" : "AI disabled";
		drawChip(ctx, panelX + PADDING, y, dot, text, COL_BODY);
	}

	private void drawJobRow(GuiGraphics ctx, int panelX, int y, AIState s) {
		drawChip(ctx, panelX + PADDING, y, COL_AQUA, "Job: " + jobLabel(s), COL_BODY);
	}

	/** An unresolved job shows its raw id, so a player can see which mod is missing. */
	private String jobLabel(AIState s) {
		JobType job = s.job();
		return job == null ? s.jobId() + " (missing)" : job.displayName().getString();
	}

	private void drawMarkerRow(GuiGraphics ctx, int panelX, int y, String name, BlockPos pos) {
		int dot = pos == null ? COL_MUTED : COL_GREEN;
		String text;
		int textColor;
		if (pos == null) {
			text = name + "  unset";
			textColor = COL_MUTED;
		} else {
			text = name + "  " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
			textColor = COL_BODY;
		}
		drawChip(ctx, panelX + PADDING, y, dot, text, textColor);
	}

	private void drawWaypointRow(GuiGraphics ctx, int panelX, int y, AIState s) {
		if (FPJobs.is(s.jobId(), FPJobs.GUARD)) {
			int count = GuardJobExecutor.readPatrolPoints(s).length;
			int dot = count >= 2 ? COL_GREEN : count == 1 ? COL_YELLOW : COL_MUTED;
			String text = count == 0 ? "Waypoint  add patrol" : "Waypoint  +1 (" + count + " pts)";
			drawChip(ctx, panelX + PADDING, y, dot, text, count == 0 ? COL_MUTED : COL_BODY);
		} else {
			drawMarkerRow(ctx, panelX, y, crafterActive() ? "Table" : "Waypoint", s.waypoint());
		}
	}

	private void drawPatrolRow(GuiGraphics ctx, int panelX, int y, AIState s) {
		if (!FPJobs.is(s.jobId(), FPJobs.GUARD)) return;
		long[] points = GuardJobExecutor.readPatrolPoints(s);
		int count = points.length;
		int radius = GuardJobExecutor.readRadius(s);
		int dot = count >= 2 ? COL_GREEN : count == 1 ? COL_YELLOW : COL_RED;
		String text = "Patrol    " + count + " pts, r=" + radius;
		drawChip(ctx, panelX + PADDING, y, dot, text, count == 0 ? COL_MUTED : COL_BODY);
		int shown = Math.min(count, MAX_PATROL_POINTS_SHOWN);
		for (int i = 0; i < shown; i++) {
			BlockPos p = BlockPos.of(points[i]);
			String point = (i + 1) + ". " + p.getX() + ", " + p.getY() + ", " + p.getZ();
			drawChip(ctx, panelX + PADDING + 10, y + 11 + i * 10, COL_AQUA, point, COL_MUTED);
		}
		if (count > shown) {
			drawChip(ctx, panelX + PADDING + 10, y + 11 + shown * 10, COL_AQUA, "+" + (count - shown) + " more", COL_MUTED);
		}
	}

	private void drawRegionRow(GuiGraphics ctx, int panelX, int y, AIState s) {
		int dot;
		String text;
		int textColor;
		if (s.regionA() == null && s.regionB() == null) {
			dot = COL_MUTED; text = "Region    unset"; textColor = COL_MUTED;
		} else if (s.regionA() != null && s.regionB() == null) {
			dot = COL_YELLOW; text = "Region    A pending"; textColor = COL_BODY;
		} else {
			dot = COL_GREEN; text = "Region    set"; textColor = COL_BODY;
		}
		drawChip(ctx, panelX + PADDING, y, dot, text, textColor);
	}

	private void drawChip(GuiGraphics ctx, int x, int y, int dotColor, String text, int textColor) {
		ctx.fill(x, y + 3, x + 4, y + 7, dotColor);
		int textX = x + 10;
		String label = fitLabel(text, textX, y, Math.max(1, rightBtnX - textX - 4));
		ctx.drawString(this.font,
				Component.literal(label).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(textColor & 0xFFFFFF))),
				textX, y, 0xFFFFFFFF, false);
	}

	@Override
	public void removed() {
		super.removed();
		pendingSchematic = null;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (this.filterEdit != null && this.filterEdit.isFocused()) {
			if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_TAB) {
				return super.keyPressed(keyCode, scanCode, modifiers);
			}
			this.filterEdit.keyPressed(keyCode, scanCode, modifiers);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean charTyped(char codePoint, int modifiers) {
		if (this.filterEdit != null && this.filterEdit.isFocused()) {
			this.filterEdit.charTyped(codePoint, modifiers);
			return true;
		}
		return super.charTyped(codePoint, modifiers);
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

	private void cycleJob(int step) {
		List<ResourceLocation> order = FPJobs.selectableOrder();
		if (order.isEmpty()) return;
		// an unresolved job has no place in the order, so the cursor lands before the first entry
		// and one click moves to it. Reassigning is destructive, and it is a deliberate click.
		int current = order.indexOf(entity.getAIState().jobId());
		if (current < 0 && step < 0) current = 0;
		ResourceLocation next = order.get(Math.floorMod(current + step, order.size()));
		Network.getNetworkHandler().sendToServer(new SetJobPacketC2S(entity.getId(), next));
	}

	private void giveMarker(byte mode) {
		giveMarker(mode, AIMarkerItem.CHEST_SLOT_DEPOSIT);
	}

	private void giveMarker(byte mode, byte slot) {
		Network.getNetworkHandler().sendToServer(new GiveAIMarkerPacketC2S(entity.getId(), mode, slot));
		Minecraft.getInstance().setScreen(null);
	}

	private boolean crafterActive() {
		return FPJobs.is(entity.getAIState().jobId(), FPJobs.CRAFTER);
	}

	private void openTeach() {
		Network.getNetworkHandler().sendToServer(new OpenCrafterLearnPacketC2S(entity.getId()));
		Minecraft.getInstance().setScreen(null);
	}

	private void browseStock() {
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
			String value = filterEdit.getValue().isBlank() ? MINER_DEFAULT_FILTER : filterEdit.getValue();
			filterEdit.setValue(value);
			Network.getNetworkHandler().sendToServer(new SetAIFilterPacketC2S(entity.getId(), value));
		} else {
			filterEdit.setValue("");
			Network.getNetworkHandler().sendToServer(new SetAIFilterPacketC2S(entity.getId(), "*"));
		}
	}

	// An absent Tag means "no filter ever set", and that means different things per job: the miner
	// convention tags only moved to the c: namespace in 1.20.5, so on this version fabric supplies
	// c:ores and forge supplies forge:ores - the default has to name both or forge sees no ore at all.
	private static final String MINER_DEFAULT_FILTER = "c:ores,forge:ores";
	// defaults to ore ("c:ores,forge:ores"), the courier defaults to match-all ("*") - see
	// CourierJobExecutor#matchesFilter. The canonical constants (MinerJobExecutor.DEFAULT_FILTER,
	// SetAIFilterPacketC2S.DEFAULT_FILTER) are private and live under entities/ai/** and network/c2s/**,
	// which this branch doesn't own, so the literals are duplicated here rather than shared.
	private String defaultFilterFor(ResourceLocation jobId) {
		return FPJobs.is(jobId, FPJobs.COURIER) ? "*" : MINER_DEFAULT_FILTER;
	}

	private String effectiveFilterTag(AIState s) {
		String def = defaultFilterFor(s.jobId());
		String tag = s.filter().contains("Tag") ? s.filter().getString("Tag") : def;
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
		Minecraft.getInstance().setScreen(new SchematicPickerScreen(this, entity, schematicName()));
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
