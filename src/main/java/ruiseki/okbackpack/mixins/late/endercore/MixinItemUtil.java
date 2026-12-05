package ruiseki.okbackpack.mixins.late.endercore;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.enderio.core.common.util.InventoryWrapper;
import com.enderio.core.common.util.ItemUtil;

import ruiseki.okbackpack.common.block.TEBackpack;

@Mixin(value = ItemUtil.class, remap = false)
public abstract class MixinItemUtil {

    @Inject(
        method = "doInsertItemInv(Lnet/minecraft/inventory/IInventory;Lnet/minecraft/item/ItemStack;Lnet/minecraftforge/common/util/ForgeDirection;Z)I",
        at = @At("HEAD"),
        cancellable = true,
        remap = false)
    private static void okbackpack$doInsertItemInv(IInventory inv, ItemStack item, ForgeDirection inventorySide,
        boolean doInsert, CallbackInfoReturnable<Integer> cir) {
        TEBackpack backpack = okbackpack$unwrap(inv);
        if (backpack == null) return;

        if (item == null || item.stackSize <= 0) {
            cir.setReturnValue(0);
            return;
        }

        int side = inventorySide == null ? ForgeDirection.UNKNOWN.ordinal() : inventorySide.ordinal();
        ItemStack remaining = backpack.insertItemFromSide(item, side, !doInsert);
        cir.setReturnValue(item.stackSize - (remaining == null ? 0 : remaining.stackSize));
    }

    @Inject(
        method = "doInsertItem(Lnet/minecraft/inventory/IInventory;IILnet/minecraft/item/ItemStack;)I",
        at = @At("HEAD"),
        cancellable = true,
        remap = false)
    private static void okbackpack$doInsertItemRange(IInventory inv, int startSlot, int endSlot, ItemStack item,
        CallbackInfoReturnable<Integer> cir) {
        okbackpack$insertRange(inv, startSlot, endSlot, item, true, cir);
    }

    @Inject(
        method = "doInsertItem(Lnet/minecraft/inventory/IInventory;IILnet/minecraft/item/ItemStack;Z)I",
        at = @At("HEAD"),
        cancellable = true,
        remap = false)
    private static void okbackpack$doInsertItemRangeSimulated(IInventory inv, int startSlot, int endSlot,
        ItemStack item, boolean doInsert, CallbackInfoReturnable<Integer> cir) {
        okbackpack$insertRange(inv, startSlot, endSlot, item, doInsert, cir);
    }

    @Unique
    private static void okbackpack$insertRange(IInventory inv, int startSlot, int endSlot, ItemStack item,
        boolean doInsert, CallbackInfoReturnable<Integer> cir) {
        TEBackpack backpack = okbackpack$unwrap(inv);
        if (backpack == null) return;

        if (item == null || item.stackSize <= 0 || endSlot <= startSlot) {
            cir.setReturnValue(0);
            return;
        }

        int start = Math.max(0, startSlot);
        int end = Math.min(backpack.getSizeInventory(), endSlot);
        if (end <= start) {
            cir.setReturnValue(0);
            return;
        }

        int[] allowedSlots = new int[end - start];
        for (int i = 0; i < allowedSlots.length; i++) {
            allowedSlots[i] = start + i;
        }

        ItemStack remaining = backpack
            .insertItemFromSide(item, ForgeDirection.UNKNOWN.ordinal(), allowedSlots, Integer.MAX_VALUE, !doInsert);
        cir.setReturnValue(item.stackSize - (remaining == null ? 0 : remaining.stackSize));
    }

    @Unique
    private static TEBackpack okbackpack$unwrap(IInventory inv) {
        if (inv instanceof InventoryWrapper wrapper) {
            inv = wrapper.getWrappedInv();
        }
        return inv instanceof TEBackpack backpack ? backpack : null;
    }
}
