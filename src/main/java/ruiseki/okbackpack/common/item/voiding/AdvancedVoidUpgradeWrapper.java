package ruiseki.okbackpack.common.item.voiding;

import java.util.function.Consumer;

import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import ruiseki.okbackpack.api.IStorageWrapper;
import ruiseki.okbackpack.api.wrapper.IVoidUpgrade;
import ruiseki.okbackpack.common.item.AdvancedUpgradeWrapper;
import ruiseki.okcore.helper.ItemHandlerHelpers;
import ruiseki.okcore.helper.ItemNBTHelpers;

public class AdvancedVoidUpgradeWrapper extends AdvancedUpgradeWrapper implements IVoidUpgrade {

    public AdvancedVoidUpgradeWrapper(ItemStack upgrade, IStorageWrapper storage, Consumer<ItemStack> upgradeConsumer) {
        super(upgrade, storage, upgradeConsumer);
    }

    @Override
    public String getSettingLangKey() {
        return "gui.backpack.advanced_void_settings";
    }

    @Override
    public boolean canVoid(ItemStack stack) {
        return checkFilter(stack);
    }

    @Override
    public VoidType getVoidType() {
        int ordinal = ItemNBTHelpers.getInt(upgrade, VOID_TYPE_TAG, VoidType.OVERFLOW.ordinal());
        VoidType[] types = VoidType.values();
        if (ordinal < 0 || ordinal >= types.length) return VoidType.OVERFLOW;
        return types[ordinal];
    }

    @Override
    public void setVoidType(VoidType type) {
        if (type == null) type = VoidType.OVERFLOW;
        ItemNBTHelpers.setInt(upgrade, VOID_TYPE_TAG, type.ordinal());
        save();
    }

    @Override
    public VoidInput getVoidInput() {
        int ordinal = ItemNBTHelpers.getInt(upgrade, VOID_INPUT_TAG, VoidInput.ALL.ordinal());
        VoidInput[] types = VoidInput.values();
        if (ordinal < 0 || ordinal >= types.length) return VoidInput.ALL;
        return types[ordinal];
    }

    @Override
    public void setVoidInput(VoidInput type) {
        if (type == null) type = VoidInput.ALL;
        ItemNBTHelpers.setInt(upgrade, VOID_INPUT_TAG, type.ordinal());
        save();
    }

    @Override
    public ItemStack onInsert(int slot, ItemStack stack, boolean simulate) {
        if (stack == null) return null;

        if (!canVoid(stack)) {
            return stack;
        }

        VoidType type = getVoidType();

        if (type == VoidType.ANY) {
            return simulate ? stack : null;
        }

        if (type == VoidType.OVERFLOW) {

            int remaining = stack.stackSize;

            for (int i = 0; i < storage.getSlots(); i++) {
                ItemStack existing = storage.getStackInSlot(i);
                if (existing == null) continue;

                if (!ItemHandlerHelpers.canItemStacksStack(existing, stack)) continue;

                int limit = storage.getStackHandler()
                    .getStackLimit(i, existing);
                int space = limit - existing.stackSize;

                if (space <= 0) continue;

                int toInsert = Math.min(space, remaining);

                if (!simulate) {
                    existing.stackSize += toInsert;
                    storage.setStackInSlot(i, existing);
                }

                remaining -= toInsert;

                if (remaining <= 0) {
                    return null;
                }
            }

            for (int i = 0; i < storage.getSlots(); i++) {
                ItemStack existing = storage.getStackInSlot(i);
                if (existing != null && ItemHandlerHelpers.canItemStacksStack(existing, stack)) {
                    return simulate ? stack : null;
                }
            }

            return stack;
        }

        return stack;
    }

    @Override
    public ItemStack onSet(int slot, @Nullable ItemStack stack) {
        if (stack == null) return null;

        if (!canVoid(stack)) {
            return stack;
        }

        VoidType type = getVoidType();

        if (type == VoidType.ANY) {
            return null;
        }

        if (type == VoidType.OVERFLOW) {

            int remaining = stack.stackSize;
            boolean foundMatch = false;

            for (int i = 0; i < storage.getSlots(); i++) {
                if (i == slot) continue;

                ItemStack existing = storage.getStackInSlot(i);
                if (existing == null) continue;

                if (!ItemHandlerHelpers.canItemStacksStack(existing, stack)) continue;

                foundMatch = true;

                int limit = storage.getStackHandler()
                    .getStackLimit(i, existing);
                int space = limit - existing.stackSize;

                if (space <= 0) continue;

                int toInsert = Math.min(space, remaining);

                existing.stackSize += toInsert;
                storage.setStackInSlot(i, existing);

                remaining -= toInsert;

                if (remaining <= 0) {
                    return null;
                }
            }

            if (foundMatch) {
                return null;
            }

            return stack;
        }

        return stack;
    }
}
