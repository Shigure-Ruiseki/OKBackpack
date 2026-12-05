package ruiseki.okbackpack.mixins.late.cofh;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import cofh.lib.util.helpers.InventoryHelper;
import ruiseki.okbackpack.common.block.TEBackpack;

@Mixin(value = InventoryHelper.class, remap = false)
public abstract class MixinInventoryHelper {

    @Inject(
        method = "insertItemStackIntoInventory(Lnet/minecraft/inventory/IInventory;Lnet/minecraft/item/ItemStack;I)Lnet/minecraft/item/ItemStack;",
        at = @At("HEAD"),
        cancellable = true,
        remap = false)
    private static void okbackpack$insertItemStackIntoInventory(IInventory inventory, ItemStack stack, int side,
        CallbackInfoReturnable<ItemStack> cir) {
        if (inventory instanceof TEBackpack backpack) {
            cir.setReturnValue(backpack.insertItemFromSide(stack, side, false));
        }
    }

    @Inject(
        method = "simulateInsertItemStackIntoInventory(Lnet/minecraft/inventory/IInventory;Lnet/minecraft/item/ItemStack;I)Lnet/minecraft/item/ItemStack;",
        at = @At("HEAD"),
        cancellable = true,
        remap = false)
    private static void okbackpack$simulateInsertItemStackIntoInventory(IInventory inventory, ItemStack stack, int side,
        CallbackInfoReturnable<ItemStack> cir) {
        if (inventory instanceof TEBackpack backpack) {
            cir.setReturnValue(backpack.insertItemFromSide(stack, side, true));
        }
    }
}
