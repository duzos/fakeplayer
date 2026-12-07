package dev.duzo.players.mixin;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value = Slot.class, remap = false)
public interface FolioSlotPosition {
    @Mutable @Accessor("x") void players$setFolioX(int x);
    @Mutable @Accessor("y") void players$setFolioY(int y);
}
