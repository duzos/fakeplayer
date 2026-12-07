package dev.duzo.players.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import commonnetwork.api.Network;
import dev.duzo.players.Constants;
import dev.duzo.players.api.LocalSkinStore;
import dev.duzo.players.api.SkinGrabber;
import dev.duzo.players.entities.FakePlayerEntity;
import dev.duzo.players.network.c2s.SetSkinKeyPacketC2S;
import dev.duzo.players.network.c2s.UploadSkinPacketC2S;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class SkinSelectScreen extends Screen {
	private static final int W=258,H=192;
	private final FakePlayerEntity target;
	private final FakePlayerInventoryScreen parent;
	private int left,top;
	private FakePlayerEntity render;
	private int index;
	private int sizeCache;
	private String selectedSkin;
	private String uploadStatus;
	private long uploadStatusUntil;
	private FlatButton prevButton;
	private FlatButton nextButton;
	private FlatButton selectButton;
	private FlatButton uploadButton;

	public SkinSelectScreen(FakePlayerEntity target) { this(target,null); }

	public SkinSelectScreen(FakePlayerEntity target,FakePlayerInventoryScreen parent) {
		super(Component.literal("Skin gallery"));
		this.target = target;
		this.parent = parent;
		this.render = target == null ? null : new FakePlayerEntity(target.level());
		// An unspawned preview must still have a stable id for the item model resolver.
		if (this.render != null) this.render.setId(-1);

		this.index = SkinGrabber.INSTANCE.getAllKeys().indexOf(target == null ? "" : target.getSkinData().key());
		this.updateSelectedSkin();

		sizeCache = SkinGrabber.INSTANCE.getAllKeys().size();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
	}

	@Override
	protected void init() {
		super.init();
		if (target==null) { onClose();return; }
		left=(width-W)/2;top=(height-H)/2;
		prevButton=addRenderableWidget(new FlatButton(left+143,top+161,18,18,Component.literal("<"),this::previousSkin));
		nextButton=addRenderableWidget(new FlatButton(left+226,top+161,18,18,Component.literal(">"),this::nextSkin));
		selectButton=addRenderableWidget(new FlatButton(left+14,top+76,102,20,Component.literal("Use this skin"),this::selectSkin)
				.withBg(LedgerTheme.ACCENT,LedgerTheme.DARK_HOVER).withText(LedgerTheme.CREAM,LedgerTheme.CREAM));
		uploadButton=addRenderableWidget(new FlatButton(left+14,top+102,102,18,Component.literal("Import PNG"),this::uploadSkin));
		addRenderableWidget(new FlatButton(left+14,top+151,102,18,Component.literal("Back"),this::onClose));
		prevButton.setTooltip(Tooltip.create(Component.literal("Previous available skin")));
		nextButton.setTooltip(Tooltip.create(Component.literal("Next available skin")));
		selectButton.setTooltip(Tooltip.create(Component.literal("Apply the previewed skin")));
		uploadButton.setTooltip(Tooltip.create(Component.literal("Import a 64×64 or 64×32 PNG (up to 32 KB)")));
		updateButtons();
	}

	private void updateButtons() {
		boolean ready=selectedSkin!=null;
		prevButton.active=ready&&index>0;
		nextButton.active=ready&&index+1<sizeCache;
		selectButton.active=ready;
	}

	@Override public void tick() {
		super.tick();
		if (target==null || prevButton==null) return;
		int size=SkinGrabber.INSTANCE.getAllKeys().size();
		if (size!=sizeCache || selectedSkin==null && size>0) {
			if (selectedSkin!=null) index=SkinGrabber.INSTANCE.getAllKeys().indexOf(selectedSkin);
			sizeCache=size;
			updateSelectedSkin();
		}
		updateButtons();
	}

	@Override public void onClose() {
		var mc=Minecraft.getInstance();
		if (parent!=null && mc.player!=null && mc.player.containerMenu==parent.getMenu()
				&& parent.getMenu().stillValid(mc.player)) mc.gui.setScreen(parent);
		else super.onClose();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor context,int mouseX,int mouseY,float delta) {
		context.fill(0,0,width,height,LedgerTheme.SCRIM);
		LedgerTheme.spread(context,left,top,W,H,129,false);
		context.text(font,"Skin gallery",left+14,top+18,LedgerTheme.INK,false);
		context.fill(left+14,top+31,left+116,top+32,LedgerTheme.RULE);
		int px=left+143,py=top+28,pw=101,ph=118;
		context.fill(px,py,px+pw,py+ph,LedgerTheme.CELL);
		context.fill(px+6,py+ph-12,px+pw-6,py+ph-11,LedgerTheme.RULE);
		if (selectedSkin!=null && render!=null) {
			renderSkin(context,px+5,py+8,px+pw-5,py+ph-8,mouseX,mouseY,selectedSkin);
			String url=SkinGrabber.INSTANCE.getUrl(selectedSkin);
			String label=LocalSkinStore.isLocalUrl(url)
					? (selectedSkin.equals(target.getSkinData().key()) ? "Current skin" : "Imported PNG")
					: selectedSkin;
			centered(context,label,px,top+151,pw,LedgerTheme.INK);
			centered(context,(index+1)+" / "+sizeCache,px+20,top+166,pw-40,LedgerTheme.MUTED);
		} else {
			centered(context,SkinGrabber.INSTANCE.hasDownloads()?"Loading skins…":"No cached skins",px,py+50,pw,LedgerTheme.INK);
		}
		if (uploadStatus!=null && System.currentTimeMillis()<uploadStatusUntil) {
			context.textWithWordWrap(font,Component.literal(uploadStatus),left+14,top+127,102,LedgerTheme.RED);
		}
		super.extractRenderState(context,mouseX,mouseY,delta);
	}

	private void centered(GuiGraphicsExtractor g,String text,int x,int y,int w,int color) {
		if (font.width(text)>w-4) text=font.plainSubstrByWidth(text,w-4-font.width("…"))+"…";
		g.text(font,text,x+(w-font.width(text))/2,y,color,false);
	}

	private String getSelectedSkin() {
		return this.selectedSkin;
	}

	private void updateSelectedSkin() {
		if (!SkinGrabber.INSTANCE.jeryn.isDownloaded()) {
			SkinGrabber.INSTANCE.jeryn.download();
		}

		java.util.List<String> keys = SkinGrabber.INSTANCE.getAllKeys();
		if (keys.isEmpty()) {
			this.selectedSkin = null;
			return;
		}
		if (index < 0) {
			index = 0;
		}
		if (index >= keys.size()) {
			index = keys.size() - 1;
		}
		this.selectedSkin = keys.get(index);
	}

	private void nextSkin() {
				index++;

		int size = SkinGrabber.INSTANCE.getAllKeys().size();
		if (index > size - 1) {
			index = size - 1;
		}

		sizeCache = size;

		this.updateSelectedSkin();
	}

	private void previousSkin() {
				index--;
		if (index < 0) {
			index = 0;
		}
		this.updateSelectedSkin();
	}

	// 26.3 dropped tinyfd for SDL3, whose dialog is asynchronous and may call back off the render
	// thread. The filter and callback have to outlive the call, so both are freed in the callback.
	private void uploadSkin() {
		SDL_DialogFileFilter.Buffer filters = SDL_DialogFileFilter.calloc(1);
		filters.get(0).name(MemoryUtil.memUTF8("PNG image")).pattern(MemoryUtil.memUTF8("png"));
		SDL_DialogFileCallback[] holder = new SDL_DialogFileCallback[1];
		holder[0] = SDL_DialogFileCallback.create((userdata, filelist, filter) -> {
			String picked = filelist == 0L || MemoryUtil.memGetAddress(filelist) == 0L
					? null
					: MemoryUtil.memUTF8(MemoryUtil.memGetAddress(filelist));
			boolean failed = filelist == 0L;
			MemoryUtil.memFree(filters.get(0).name());
			MemoryUtil.memFree(filters.get(0).pattern());
			filters.free();
			holder[0].free();
			Minecraft.getInstance().execute(() -> {
				if (failed) setUploadStatus("error opening file picker");
				else if (picked != null) uploadPicked(picked);
			});
		});
		try {
			SDLDialog.SDL_ShowOpenFileDialog(holder[0], 0L, Minecraft.getInstance().getWindow().handle(), filters, (CharSequence) null, false);
		} catch (Exception e) {
			Constants.LOG.error("File picker failed", e);
			setUploadStatus("error opening file picker");
		}
	}

	private void uploadPicked(String picked) {
		try {
			Path path = Paths.get(picked);
			byte[] bytes = Files.readAllBytes(path);
			LocalSkinStore.validate(bytes);
			String key = LocalSkinStore.hashBytes(bytes);
			SkinGrabber.INSTANCE.registerLocalBytes(key, bytes);
			Network.getNetworkHandler().sendToServer(new UploadSkinPacketC2S(this.target.getId(), key, bytes));
			this.onClose();
		} catch (LocalSkinStore.ValidationException e) {
			setUploadStatus("invalid: " + e.reason);
		} catch (Exception e) {
			Constants.LOG.error("Failed to upload skin", e);
			setUploadStatus("upload failed");
		}
	}

	private void setUploadStatus(String text) {
		this.uploadStatus = text;
		this.uploadStatusUntil = System.currentTimeMillis() + 3000L;
	}

	private void selectSkin() {
		if (this.getSelectedSkin() == null) return;

		Network.getNetworkHandler().sendToServer(new SetSkinKeyPacketC2S(this.target.getId(), this.getSelectedSkin(), SkinGrabber.INSTANCE.getUrl(this.getSelectedSkin())));
		this.onClose();
	}

	private void renderSkin(GuiGraphicsExtractor context,int x1,int y1,int x2,int y2,int mouseX,int mouseY,String key) {
		render.setSkin(new FakePlayerEntity.SkinData(key,key,SkinGrabber.INSTANCE.getUrl(key)));
		InventoryScreen.extractEntityInInventoryFollowsMouse(context,x1,y1,x2,y2,34,0.0625F,mouseX,mouseY,render);
	}
}
