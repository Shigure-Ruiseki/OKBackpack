package ruiseki.okbackpack.client.gui.slot;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import ruiseki.okbackpack.api.IStorageWrapper;
import ruiseki.okbackpack.common.item.stack.StackSizeCalculator;
import ruiseki.okcore.client.mui.gui.component.slot.ModularItemSlot;
import ruiseki.okcore.helper.ItemHandlerHelpers;

public class ModularBackpackSlot extends ModularItemSlot {

    protected final IStorageWrapper wrapper;

    public ModularBackpackSlot(IStorageWrapper wrapper, int index) {
        super(wrapper, index);
        this.wrapper = wrapper;
    }

    public ItemStack getMemoryStack() {
        return wrapper.getMemoryStack(getSlotIndex());
    }

    @Override
    public boolean canTakeStack(EntityPlayer player) {
        ItemStack current = getStack();
        if (current != null) {
            ItemStack cursor = player.inventory.getItemStack();
            if (cursor != null) {
                if (current.stackSize > current.getMaxStackSize()
                    && !ItemHandlerHelpers.canItemStacksStack(current, cursor)) {
                    return false;
                }
            }
        }
        return super.canTakeStack(player);
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        ItemStack current = getStack();
        if (current != null && current.stackSize > current.getMaxStackSize()) {
            if (!ItemHandlerHelpers.canItemStacksStack(current, stack)) {
                return false;
            }
        }
        return super.isItemValid(stack);
    }

    @Override
    public int getItemStackLimit(ItemStack stack) {
        double mod = wrapper.applyStackLimitModifiers();
        return StackSizeCalculator.calculateStackLimit(stack.getMaxStackSize(), mod);
    }

    @Override
    public int getSlotStackLimit() {
        double mod = wrapper.applySlotLimitModifiers();
        return StackSizeCalculator.calculateStackLimit(64, mod);
    }
}
