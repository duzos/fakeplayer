package dev.duzo.players.client.screen;

import commonnetwork.api.Network;
import dev.duzo.players.menu.FakeCrafterMenu;
import dev.duzo.players.mixin.FolioSlotPosition;
import dev.duzo.players.network.c2s.LearnRecipePacketC2S;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class FakeCrafterScreen extends AbstractContainerScreen<FakeCrafterMenu> {
	private int panelWidth=326;
	public FakeCrafterScreen(FakeCrafterMenu menu, Inventory playerInventory, Component title) {
		super(menu,playerInventory,title,326,178);
	}

	@Override protected void init() {
		panelWidth=width<326?312:326;
		super.init();
		leftPos=(width-panelWidth)/2;
		int gridX=panelWidth<326?141:148;
		for (var slot:menu.slots) {
			int i=slot.index,x,y;
			if (i<FakeCrafterMenu.GRID_END) {
				x=17+i%3*18;y=49+i/3*18;
			} else if (i==FakeCrafterMenu.RESULT_SLOT) {x=93;y=67;}
			else {int n=i-FakeCrafterMenu.INV_START;
				x=gridX+18*(n%9);y=49+18*(n/9)+(n/9==3?4:0);
			}
			var pos=(FolioSlotPosition)slot;
			pos.players$setFolioX(x);pos.players$setFolioY(y);
		}
		addRenderableWidget(new FlatButton(leftPos+17,topPos+130,104,20,Component.literal("Teach recipe"),this::learn)
				.withBg(LedgerTheme.ACCENT,LedgerTheme.DARK_HOVER).withText(LedgerTheme.CREAM,LedgerTheme.CREAM))
				.setTooltip(Tooltip.create(Component.literal("Teach the fake player the recipe shown above")));
	}

	private void learn() {
		if (menu.fake()!=null) Network.getNetworkHandler().sendToServer(new LearnRecipePacketC2S(menu.fake().getId()));
	}

	@Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float delta) {
        super.extractBackground(g,mx,my,delta);
		int x=leftPos,y=topPos,gridX=panelWidth<326?141:148;
		LedgerTheme.spread(g,x,y,panelWidth,imageHeight,gridX-8,false);
		g.text(font,"Teach a recipe",x+17,y+19,LedgerTheme.INK,false);
		g.text(font,"Your inventory",x+gridX,y+19,LedgerTheme.INK,false);
		g.fill(x+17,y+33,x+121,y+34,LedgerTheme.RULE);
		g.fill(x+gridX,y+33,x+gridX+160,y+34,LedgerTheme.RULE);
		g.text(font,"→",x+76,y+71,LedgerTheme.MUTED,false);
		g.text(font,"Result preview",x+17,y+113,LedgerTheme.MUTED,false);
		for (var slot:menu.slots) LedgerTheme.slot(g,x+slot.x,y+slot.y);
	}

	@Override protected void extractLabels(GuiGraphicsExtractor g,int mouseX,int mouseY) {}

    @Override protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return mouseX<left || mouseY<top || mouseX>=left+panelWidth || mouseY>=top+imageHeight;
    }
}
