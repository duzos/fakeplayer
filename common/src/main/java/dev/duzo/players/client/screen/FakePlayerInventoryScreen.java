package dev.duzo.players.client.screen;

import commonnetwork.api.Network;
import com.mojang.blaze3d.platform.InputConstants;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.entities.FakePlayerEntity.PhysicalState;
import dev.duzo.players.menu.FakePlayerMenu;
import dev.duzo.players.mixin.FolioSlotPosition;
import dev.duzo.players.network.c2s.ApplyFakePlayerSkinPacketC2S;
import dev.duzo.players.network.c2s.SelectPhysicalStatePacketC2S;
import dev.duzo.players.network.c2s.SetFakePlayerNamePacketC2S;
import dev.duzo.players.network.c2s.ToggleFakePlayerFlagPacketC2S;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public class FakePlayerInventoryScreen extends AbstractContainerScreen<FakePlayerMenu> {
    private static final int W=326,H=238,INK=0xFF392D24,MUTED=0xFF6C513F,ACCENT=0xFF65513C;
    private static final PhysicalState[] POSES={PhysicalState.STANDING,PhysicalState.SITTING,PhysicalState.LAYING};
    private static final String[] POSE_TEXT={"Stand","Sit","Lie"};
    private static final Identifier[] GEAR={
        Identifier.withDefaultNamespace("container/slot/helmet"),
        Identifier.withDefaultNamespace("container/slot/chestplate"),
        Identifier.withDefaultNamespace("container/slot/leggings"),
        Identifier.withDefaultNamespace("container/slot/boots"),
        Identifier.withDefaultNamespace("container/slot/shield")
    };
    private int panelWidth=W;
    private boolean appearance;
    private EditBox nameEdit;
    private final Button[] poseActions=new Button[3];
    private Button slim,tag;
    private int worker() {return 14;}
    private int grid() {return panelWidth<326?141:148;}

    public FakePlayerInventoryScreen(FakePlayerMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,W,H);
    }
    @Override protected void init() {
        panelWidth=width<326?312:326;
        super.init();
        leftPos=(width-panelWidth)/2;
        for (var slot:menu.slots) {
            int i=slot.index,x,y;
            if (i<GEAR.length) {x=worker()+12+i*18;y=33;}
            else {
                boolean own=i>=FakePlayerMenu.PLAYER_START;
                int n=i-(own?FakePlayerMenu.PLAYER_START:FakePlayerMenu.FP_STORAGE_START);
                x=grid()+18*(n%9);y=(own?151:40)+(n/9)*18+(n/9==3?4:0);
            }
            var pos=(FolioSlotPosition)slot;
            pos.players$setFolioX(x);pos.players$setFolioY(y);
        }
        nameEdit=null;slim=null;tag=null;
        java.util.Arrays.fill(poseActions,null);
        var fake=menu.getEntity();
        if (fake==null) return;
        int x=worker()+6;
        if (!appearance) {
            button("Manage jobs",x,165,110,20,1,() -> {
                // Keep the backing menu open so the server keeps its owner-follow override.
                Minecraft.getInstance().gui.setScreen(new AISubMenuScreen(fake,this));
            }).setTooltip(Tooltip.create(Component.literal("Open jobs and assignments")));
            button("Appearance",x,195,110,18,0,() -> switchPage(true));
        } else {
            nameEdit=new LedgerTheme.Field(font,leftPos+x+4,topPos+75,102,15,Component.literal("Name"));
            nameEdit.setMaxLength(16);
            nameEdit.setValue(fake.getSkinData().name());
            nameEdit.setResponder(value -> Network.getNetworkHandler().sendToServer(new SetFakePlayerNamePacketC2S(fake.getId(),value)));
            addRenderableWidget(nameEdit);
            button("Apply skin",x,95,57,16,0,() -> Network.getNetworkHandler()
                    .sendToServer(new ApplyFakePlayerSkinPacketC2S(fake.getId(),nameEdit.getValue())))
                    .setTooltip(Tooltip.create(Component.literal("Apply the skin matching the name above")));
            button("Skins",x+63,95,47,16,0,() -> Minecraft.getInstance().gui.setScreen(new SkinSelectScreen(fake,this)))
                    .setTooltip(Tooltip.create(Component.literal("Open the skin gallery")));
            for (int i=0;i<POSES.length;i++) {
                PhysicalState target=POSES[i];
                poseActions[i]=button(POSE_TEXT[i],x+i*38,133,34,16,3,() -> Network.getNetworkHandler()
                        .sendToServer(new SelectPhysicalStatePacketC2S(fake.getId(),target.ordinal())));
            }
            slim=button("Slim arms",x,157,110,15,2,() -> setFlag(fake,ToggleFakePlayerFlagPacketC2S.FLAG_SLIM,!fake.isSlim()));
            tag=button("Name tag",x,177,110,15,2,() -> setFlag(fake,ToggleFakePlayerFlagPacketC2S.FLAG_NAMETAG,!fake.isCustomNameVisible()));
            button("Back to worker",x,203,110,18,0,() -> switchPage(false));
            refresh(fake);
        }
    }
    private void switchPage(boolean open) {appearance=open;rebuildWidgets();}
    private void setFlag(FakePlayerEntity fake,byte flag,boolean state) {
        Network.getNetworkHandler().sendToServer(new ToggleFakePlayerFlagPacketC2S(fake.getId(),flag,state));
    }
    @Override protected void containerTick() {
        super.containerTick();
        var fake=menu.getEntity();
        if (fake!=null && appearance) refresh(fake);
    }
    private void refresh(FakePlayerEntity fake) {
        if (slim!=null) slim.setMessage(Component.literal("Slim arms: "+(fake.isSlim()?"enabled":"disabled")));
        if (tag!=null) tag.setMessage(Component.literal("Name tag: "+(fake.isCustomNameVisible()?"enabled":"disabled")));
        for (int i=0;i<POSES.length;i++) if (poseActions[i]!=null) {
            poseActions[i].setMessage(Component.literal(POSE_TEXT[i]+(fake.getPhysicalState()==POSES[i]?" (selected)":"")));
        }
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (nameEdit!=null && nameEdit.isFocused() && event.key()!=InputConstants.KEY_ESCAPE && event.key()!=InputConstants.KEY_TAB) {
            nameEdit.keyPressed(event);return true;
        }
        return super.keyPressed(event);
    }
    @Override public boolean charTyped(CharacterEvent e) {
        if (nameEdit!=null && nameEdit.isFocused()) {nameEdit.charTyped(e);return true;}
        return super.charTyped(e);
    }
    private Button button(String text,int x,int y,int w,int h,int kind,Runnable press) {
        return addRenderableWidget(new FolioButton(text,leftPos+x,topPos+y,w,h,kind,press));
    }
    private class FolioButton extends Button {
        private final int kind;
        private final String caption;
        FolioButton(String text,int x,int y,int w,int h,int kind,Runnable press) {
            super(x,y,w,h,Component.literal(text),b -> press.run(),DEFAULT_NARRATION);
            this.kind=kind;caption=text;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial) {
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            String state=getMessage().getString();
            boolean selected=kind==3 && state.endsWith("(selected)"), primary=kind==1||selected;
            if (kind==2) {
                if (isHoveredOrFocused()) g.fill(x,y,x+w,y+h,0xFFE3C99E);
                text(g,caption,x+3,y+4,w-25,INK);
                int rx=x+w-21,ry=y+3;
                boolean on=state.endsWith(": enabled");
                g.fill(rx,ry,rx+19,ry+9,on?ACCENT:0xFFAC9271);
                int knob=on?rx+12:rx+2;
                g.fill(knob,ry+1,knob+5,ry+8,0xFFFFEDD1);
            } else {
                int bg=primary?(isHoveredOrFocused()?0xFF856952:ACCENT)
                        :(isHoveredOrFocused()?0xFFFFE6B9:0xFFE5C797);
                g.fill(x+1,y,x+w-1,y+h,bg);
                g.fill(x,y+1,x+w,y+h-1,bg);
                centered(g,caption,x,y+(h-8)/2,w,primary?0xFFFFF4DC:INK);
                if (selected) g.fill(x+3,y+h-2,x+w-3,y+h-1,0xFFFFD4A1);
            }
            if (isFocused()) g.fill(x+2,y+h-1,x+w-2,y+h,primary?0xFFFFD5A3:ACCENT);
        }
    }

    private void text(GuiGraphicsExtractor g,String value,int x,int y,int max,int color) {
        if (font.width(value)>max) value=font.plainSubstrByWidth(value,max-font.width("…"))+"…";
        g.text(font,value,x,y,color,false);
    }
    private void centered(GuiGraphicsExtractor g,String value,int x,int y,int width,int color) {
        if (font.width(value)>width-4) value=font.plainSubstrByWidth(value,width-4-font.width("…"))+"…";
        g.text(font,value,x+(width-font.width(value))/2,y,color,false);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float pt) {
        super.extractBackground(g,mx,my,pt);
        int x=leftPos,y=topPos;
        LedgerTheme.spread(g,x,y,panelWidth,imageHeight,grid()-8,false);

        int gx=x+grid(), wx=x+worker();
        text(g,"Fake inventory",gx,y+24,160,INK);
        text(g,"Your inventory",gx,y+134,160,INK);
        g.fill(gx,y+125,gx+160,y+126,0xFFD3B78F);
        text(g,"Equipment",wx+12,y+19,99,MUTED);
        var fake=menu.getEntity();
        if (!appearance) {
            centered(g,fake==null?"":fake.getSkinData().name(),wx+6,y+63,110,INK);
            g.fill(wx+6,y+78,wx+116,y+150,0xFFE7C69A);
            g.fill(wx+14,y+142,wx+108,y+143,0xFFCEAB80);
            if (fake!=null) InventoryScreen.extractEntityInInventoryFollowsMouse(g,
                    wx+15,y+79,wx+107,y+149,28,0.0625F,mx,my,fake);
        } else {
            text(g,"Name",wx+6,y+63,110,MUTED);
            g.fill(wx+6,y+74,wx+116,y+90,0xFFFFEECF);
            g.fill(wx+6,y+90,wx+116,y+91,nameEdit!=null&&nameEdit.isFocused()?ACCENT:0xFFB6936E);
            text(g,"Pose",wx+6,y+121,110,MUTED);
        }
        for (var slot:menu.slots) {
            int sx=x+slot.x,sy=y+slot.y;
            LedgerTheme.slot(g,sx,sy);
            if (slot.index==FakePlayerMenu.MAINHAND_INDEX) {
                int outline=LedgerTheme.GREEN;
                g.fill(sx-1,sy-1,sx+17,sy,outline);
                g.fill(sx-1,sy+16,sx+17,sy+17,outline);
                g.fill(sx-1,sy,sx,sy+16,outline);
                g.fill(sx+16,sy,sx+17,sy+16,outline);
            }
            if (slot.index<GEAR.length && !slot.hasItem()) {
                g.blitSprite(RenderPipelines.GUI_TEXTURED,GEAR[slot.index],sx,sy,16,16,0.55F);
            }
        }
    }
    @Override protected void extractLabels(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {}

    @Override protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return mouseX<left || mouseY<top || mouseX>=left+panelWidth || mouseY>=top+imageHeight;
    }
}
