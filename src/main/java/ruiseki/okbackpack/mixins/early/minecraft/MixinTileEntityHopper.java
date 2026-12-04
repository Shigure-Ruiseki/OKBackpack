package ruiseki.okbackpack.mixins.early.minecraft;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityHopper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import ruiseki.okbackpack.common.block.TEBackpack;

@Mixin(TileEntityHopper.class)
public abstract class MixinTileEntityHopper {

    @Inject(method = "func_152102_a", at = @At("HEAD"), cancellable = true)
    private void okbackpack$isBackpackInventoryFull(IInventory inventory, int side,
        CallbackInfoReturnable<Boolean> cir) {
        if (inventory instanceof TEBackpack backpack) {
            cir.setReturnValue(!backpack.hasInsertableSpace(side));
        }
    }

    @Inject(method = "func_145889_a", at = @At("HEAD"), cancellable = true)
    private static void okbackpack$insertIntoBackpack(IInventory inventory, ItemStack stack, int side,
        CallbackInfoReturnable<ItemStack> cir) {
        if (inventory instanceof TEBackpack backpack) {
            cir.setReturnValue(backpack.insertItemFromSide(stack, side, false));
        }
    }
}
