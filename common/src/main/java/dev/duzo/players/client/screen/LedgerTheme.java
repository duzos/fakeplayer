package dev.duzo.players.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Shared palette and page binding for Fake Players' own screens. */
final class LedgerTheme {
    static final int INK=0xFF392D24, MUTED=0xFF66503C, ACCENT=0xFF624D34;
    static final int PAPER=0xFFFFEBC1, PAPER_SHADE=0xFFF2D9B3, PAGE_EDGE=0xFFC5A57E;
    static final int COVER=0xFF654637, RULE=0xFFD3B78F, CELL=0xFFE3C69A, SLOT_BORDER=0xFFB99A70;
    static final int BUTTON=0xFFE5C797, BUTTON_HOVER=0xFFFFE6B9;
    static final int DARK_HOVER=0xFF806449, CREAM=0xFFFFF4DC;
    static final int GREEN=0xFF3F6344, WARN=0xFF82591D, RED=0xFF873D35;
    static final int SCRIM=0xA0050709;

    private LedgerTheme() {}

    static void back(GuiGraphicsExtractor g,int x,int y,int w,int h) {
        g.fill(x-2,y+3,x+w+2,y+h+2,0xA832221B);
        g.fill(x,y,x+w,y+h,COVER);
        g.fill(x+3,y+4,x+w-3,y+h-3,PAGE_EDGE);
    }
    static void leaf(GuiGraphicsExtractor g,int x,int y,int w,int h) {
        back(g,x,y,w,h);
        g.fill(x+4,y+3,x+w-4,y+h-6,PAPER);
        g.fill(x+6,y+5,x+7,y+h-8,0xFFEACE9F);
    }
    static void spread(GuiGraphicsExtractor g,int x,int y,int w,int h,int fold,boolean inventoryFirst) {
        back(g,x,y,w,h);
        g.fill(x+5,y+3,x+fold-2,y+h-6,inventoryFirst?PAPER:PAPER_SHADE);
        g.fill(x+fold+3,y+3,x+w-5,y+h-6,inventoryFirst?PAPER_SHADE:PAPER);
        g.fill(x+fold-3,y+5,x+fold-1,y+h-7,0xFFE3C59A);
        g.fill(x+fold-1,y+4,x+fold+2,y+h-6,0xFFBA996F);
        g.fill(x+fold+2,y+5,x+fold+4,y+h-7,0xFFD0AD82);
    }
    static void slot(GuiGraphicsExtractor g,int x,int y) {
        g.fill(x-1,y-1,x+17,y+17,SLOT_BORDER);
        g.fill(x,y,x+16,y+16,CELL);
    }
    /**
     * Borderless vanilla EditBox positions its contents at the top.
     * Offset rendering only: focus, cursor hit testing, and the field bounds stay unchanged.
     */
    static final class Field extends EditBox {
        private final Font fieldFont;

        Field(Font font,int x,int y,int width,int height,Component message) {
            super(font,x,y,width,height,message);
            fieldFont=font;
            setBordered(false);
            setTextColor(INK);
            setTextColorUneditable(MUTED);
            setTextShadow(false);
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float delta) {
            int offset=Math.max(0,(getHeight()-fieldFont.lineHeight)/2);
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(0,offset);
                super.extractWidgetRenderState(graphics,mouseX,mouseY-offset,delta);
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }
    static void field(GuiGraphicsExtractor g,EditBox e) {
        if (e==null||!e.isVisible()) return;
        int x=e.getX(),y=e.getY(),w=e.getWidth(),h=e.getHeight();
        g.fill(x-3,y,x+w+2,y+h,0xFFFFEECF);
        g.fill(x-3,y+h-1,x+w+2,y+h,e.isFocused()?ACCENT:SLOT_BORDER);
    }
}
