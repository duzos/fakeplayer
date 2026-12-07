package dev.duzo.players.client.screen;

import commonnetwork.api.Network;
import dev.duzo.players.core.FPJobs;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.entities.ai.JobType;
import dev.duzo.players.network.c2s.SetJobPacketC2S;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Direct selection. Browsing jobs does not mutate the current assignment. */
final class JobPickerScreen extends Screen {
    private static final int PADDING = 14;
    private static final int GAP = 6;
    private static final int ROW_H = 22;
    private static final int HEADER = 50;
    private static final int FOOTER = 66;

    private final Screen parent;
    private final FakePlayerEntity worker;
    private final Map<ResourceLocation, FlatButton> choices = new LinkedHashMap<>();
    private ResourceLocation selected;
    private FlatButton assign;
    private int page, pages, x, y, panelW, panelH;

    JobPickerScreen(Screen parent, FakePlayerEntity worker) {
        super(Component.literal("Choose a job"));
        this.parent = parent;
        this.worker = worker;
        this.selected = worker.getAIState().jobId();
    }

    @Override protected void init() {
        choices.clear();
        List<ResourceLocation> jobs = FPJobs.selectableOrder();
        panelW = Math.min(260, width - 12);
        int columns = panelW >= 170 ? 2 : 1;
        int rows = Math.max(1, Math.min(8, (height - HEADER - FOOTER - 12) / ROW_H));
        int perPage = rows * columns;
        pages = Math.max(1, (jobs.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        if (pages == 1) rows = Math.max(1, (jobs.size() + columns - 1) / columns);
        panelH = HEADER + rows * ROW_H + FOOTER;
        x = (width - panelW) / 2;
        y = (height - panelH) / 2;

        int inner = panelW - 2 * PADDING;
        int cell = (inner - (columns - 1) * GAP) / columns;
        int start = page * perPage;
        for (int i = start; i < Math.min(start + perPage, jobs.size()); ++i) {
            ResourceLocation id = jobs.get(i);
            String name = name(id);
            int pos = i - start;
            FlatButton choice = new FlatButton(x + PADDING + (pos % columns) * (cell + GAP),
                    y + HEADER + (pos / columns) * ROW_H, cell, 18, Component.literal(name), () -> select(id));
            choices.put(id, addRenderableWidget(choice));
        }
        if (pages > 1) {
            int navY = y + panelH - 60;
            addRenderableWidget(new FlatButton(x + PADDING, navY, 50, 16, Component.literal("Previous"), () -> turn(-1))).active = page > 0;
            addRenderableWidget(new FlatButton(x + panelW - PADDING - 50, navY, 50, 16, Component.literal("More"), () -> turn(1))).active = page + 1 < pages;
        }
        int footerY = y + panelH - 26;
        int half = (inner - GAP) / 2;
        addRenderableWidget(new FlatButton(x + PADDING, footerY, half, 18, Component.literal("Back"), this::onClose));
        assign = addRenderableWidget(new FlatButton(x + PADDING + half + GAP, footerY, inner - half - GAP,
                18, Component.literal("Assign job"), this::assign).bold()
                .withBg(LedgerTheme.GREEN, 0xFF4E7653).withText(LedgerTheme.CREAM, LedgerTheme.CREAM));
        refreshSelection();
    }

    private void turn(int step) {
        page = Math.max(0, Math.min(pages - 1, page + step));
        rebuildWidgets();
    }

    private static String name(ResourceLocation id) {
        JobType job = FPJobs.get(id);
        return job == null ? String.valueOf(id) : job.displayName().getString();
    }

    private void select(ResourceLocation id) {
        selected = id;
        refreshSelection();
    }

    private void refreshSelection() {
        var current = worker.getAIState().jobId();
        choices.forEach((id, button) -> {
            boolean picked = id.equals(selected);
            boolean assigned = id.equals(current);
            String label = name(id) + (assigned ? " (current)" : "");
            button.setMessage(Component.literal(label));
            button.setTooltip(Tooltip.create(Component.literal(label)));
            button.withBg(picked ? LedgerTheme.GREEN : LedgerTheme.BUTTON, picked ? 0xFF4E7653 : LedgerTheme.BUTTON_HOVER)
                    .withText(picked ? LedgerTheme.CREAM : LedgerTheme.INK, picked ? LedgerTheme.CREAM : LedgerTheme.INK);
        });
        assign.active = selected != null && !selected.equals(current);
        assign.setMessage(Component.literal(assign.active ? "Assign " + name(selected) : "Assign job"));
    }

    private void assign() {
        if (selected == null || selected.equals(worker.getAIState().jobId())) return;
        JobType job = FPJobs.get(selected);
        if (job == null || !job.selectable()) return;
        Network.getNetworkHandler().sendToServer(new SetJobPacketC2S(worker.getId(), selected));
        onClose();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) { }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, LedgerTheme.SCRIM);
        LedgerTheme.leaf(graphics, x, y, panelW, panelH);
        graphics.drawString(font, getTitle().copy().withStyle(style -> style.withBold(true)), x + PADDING, y + 10, LedgerTheme.INK, false);
        String subtitle = "Current: " + name(worker.getAIState().jobId());
        graphics.drawString(font, font.plainSubstrByWidth(subtitle, panelW - 2 * PADDING), x + PADDING, y + 24, LedgerTheme.MUTED, false);
        graphics.fill(x + PADDING, y + 37, x + panelW - PADDING, y + 38, LedgerTheme.RULE);
        if (pages > 1) {
            graphics.drawCenteredString(font, (page + 1) + " / " + pages, width / 2, y + panelH - 55, LedgerTheme.MUTED);
        }
        String note = "Changing jobs stops the current job.";
        graphics.drawString(font, font.plainSubstrByWidth(note, panelW - 2 * PADDING),
                x + PADDING, y + panelH - 40, LedgerTheme.MUTED, false);
        super.render(graphics, mouseX, mouseY, delta);
    }
}
