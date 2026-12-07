package dev.duzo.players.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

public class FlatButton extends AbstractButton {
	public interface PressHandler {
		void onPress();
	}

	/** For the few buttons that read a modifier off the click itself. */
	public interface ModifiedPressHandler {
		void onPress(InputWithModifiers input);
	}

	public static final int DEFAULT_BG = LedgerTheme.BUTTON;
	public static final int DEFAULT_BG_HOVER = LedgerTheme.BUTTON_HOVER;
	public static final int DEFAULT_BORDER = LedgerTheme.SLOT_BORDER;
	public static final int DEFAULT_BORDER_HOVER = LedgerTheme.ACCENT;
	public static final int DEFAULT_TEXT = LedgerTheme.INK;
	public static final int DEFAULT_TEXT_HOVER = LedgerTheme.INK;

	private final PressHandler handler;
	private final ModifiedPressHandler modifiedHandler;
	private int bgColor = DEFAULT_BG;
	private int hoverBgColor = DEFAULT_BG_HOVER;
	private int borderColor = DEFAULT_BORDER;
	private int hoverBorderColor = DEFAULT_BORDER_HOVER;
	private int textColor = DEFAULT_TEXT;
	private int hoverTextColor = DEFAULT_TEXT_HOVER;
	private boolean drawBorder = true;
	private boolean drawBackground = true;
	private boolean bold;

	public FlatButton(int x, int y, int w, int h, Component msg, PressHandler handler) {
		super(x, y, w, h, msg);
		this.handler = handler;
		this.modifiedHandler = null;
	}

	public FlatButton(int x, int y, int w, int h, Component msg, ModifiedPressHandler handler) {
		super(x, y, w, h, msg);
		this.handler = null;
		this.modifiedHandler = handler;
	}

	public FlatButton withBg(int bg, int hoverBg) {
		this.bgColor = bg;
		this.hoverBgColor = hoverBg;
		return this;
	}

	public FlatButton withBorder(int border, int hoverBorder) {
		this.borderColor = border;
		this.hoverBorderColor = hoverBorder;
		return this;
	}

	public FlatButton withText(int text, int hoverText) {
		this.textColor = text;
		this.hoverTextColor = hoverText;
		return this;
	}

	public FlatButton noBorder() {
		this.drawBorder = false;
		return this;
	}

	public FlatButton noBackground() {
		this.drawBackground = false;
		return this;
	}

	public FlatButton bold() {
		this.bold = true;
		return this;
	}

	public void setColors(int bg, int hoverBg, int border, int hoverBorder, int text, int hoverText) {
		this.bgColor = bg;
		this.hoverBgColor = hoverBg;
		this.borderColor = border;
		this.hoverBorderColor = hoverBorder;
		this.textColor = text;
		this.hoverTextColor = hoverText;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		if (modifiedHandler != null) modifiedHandler.onPress(input);
		else handler.onPress();
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
		boolean hovered = this.isHoveredOrFocused();
		int bg = !active ? LedgerTheme.PAPER_SHADE : hovered ? hoverBgColor : bgColor;
		int border = !active ? LedgerTheme.RULE : hovered ? hoverBorderColor : borderColor;
		int text = hovered ? hoverTextColor : textColor;

		int x0 = this.getX();
		int y0 = this.getY();
		int x1 = x0 + this.width;
		int y1 = y0 + this.height;

		if (drawBackground) {
			ctx.fill(x0 + 1, y0, x1 - 1, y1, bg);
			ctx.fill(x0, y0 + 1, x1, y1 - 1, bg);
		}

		if (drawBorder || isFocused()) {
			ctx.fill(x0 + 2,y1 - 1,x1 - 2,y1,border);
		}

		var font = Minecraft.getInstance().font;
		Component msg = this.getMessage();
		Component drawMsg = !active ? Component.literal(msg.getString()) : bold ? msg.copy().withStyle(s -> s.withBold(true)) : msg;
		if (font.width(drawMsg) > this.width - 4) {
			String clipped=font.plainSubstrByWidth(msg.getString(),Math.max(0,this.width-5-font.width("…")));
			drawMsg=Component.literal(clipped+"…");
		}
		int textW = font.width(drawMsg);
		int textX = x0 + (this.width - textW) / 2;
		int textY = y0 + (this.height - 8) / 2 + 1;
		int colorToDraw = this.active ? text : LedgerTheme.MUTED;
		ctx.text(font, drawMsg, textX, textY, colorToDraw, false);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput out) {
		this.defaultButtonNarrationText(out);
	}
}
