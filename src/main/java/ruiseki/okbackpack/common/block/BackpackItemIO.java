package ruiseki.okbackpack.common.block;

import java.util.OptionalInt;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.gtnewhorizon.gtnhlib.GTNHLib;
import com.gtnewhorizon.gtnhlib.capability.item.ItemIO;
import com.gtnewhorizon.gtnhlib.item.ImmutableItemStack;
import com.gtnewhorizon.gtnhlib.item.InventoryIterator;
import com.gtnewhorizon.gtnhlib.item.ItemStack2IntFunction;
import com.gtnewhorizon.gtnhlib.item.ItemStackPredicate;
import com.gtnewhorizon.gtnhlib.item.StandardInventoryIterator;
import com.gtnewhorizon.gtnhlib.util.ItemUtil;

import ruiseki.okcore.helper.ItemHandlerHelpers;

public class BackpackItemIO implements ItemIO {

    private final TEBackpack backpack;
    private final ForgeDirection side;

    private int[] allowedSinkSlots;
    private int[] allowedSourceSlots;
    private int slotStackLimit = Integer.MAX_VALUE;

    public BackpackItemIO(TEBackpack backpack, ForgeDirection side) {
        this.backpack = backpack;
        this.side = side == null ? ForgeDirection.UNKNOWN : side;
    }

    @Override
    public void resetSink() {
        allowedSinkSlots = null;
        slotStackLimit = Integer.MAX_VALUE;
    }

    @Override
    public void resetSource() {
        allowedSourceSlots = null;
    }

    @Override
    public void setAllowedSinkSlots(int @Nullable [] slots) {
        this.allowedSinkSlots = slots;
    }

    @Override
    public void setAllowedSourceSlots(int @Nullable [] slots) {
        this.allowedSourceSlots = slots;
    }

    @Override
    public void setSlotStackLimit(int limit) {
        this.slotStackLimit = limit;
    }

    @Override
    public boolean mayAcceptItems() {
        return backpack.hasInsertableSpace(side.ordinal(), allowedSinkSlots, slotStackLimit);
    }

    @Override
    public int store(ImmutableItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        ItemStack remaining = backpack
            .insertItemFromSide(stack.toStack(), side.ordinal(), allowedSinkSlots, slotStackLimit, false);
        return remaining == null ? 0 : remaining.stackSize;
    }

    @Override
    public OptionalInt simulateStore(ImmutableItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return ZERO;
        }
        ItemStack remaining = backpack
            .insertItemFromSide(stack.toStack(), side.ordinal(), allowedSinkSlots, slotStackLimit, true);
        return OptionalInt.of(remaining == null ? 0 : remaining.stackSize);
    }

    @Override
    public @Nullable ItemStack pull(@Nullable ItemStackPredicate filter, @Nullable ItemStack2IntFunction amount) {
        StandardInventoryIterator iter = sourceIterator();
        while (iter.hasNext()) {
            ImmutableItemStack slot = iter.next();
            if (slot == null || slot.isEmpty()) continue;

            if (filter == null || filter.test(slot)) {
                int toExtract = amount == null ? slot.getStackSize() : amount.apply(slot);
                if (toExtract > 0) {
                    return iter.extract(toExtract, false);
                }
            }
        }
        return null;
    }

    @Override
    public @NotNull StandardInventoryIterator sinkIterator() {
        return new BackpackSinkIterator(false);
    }

    @Override
    public @Nullable InventoryIterator simulatedSinkIterator() {
        return new BackpackSinkIterator(true);
    }

    @Override
    public @NotNull StandardInventoryIterator sourceIterator() {
        int[] inventorySlots = backpack.getAccessibleSlotsFromSide(side.ordinal());
        return new StandardInventoryIterator(backpack, side, inventorySlots, allowedSourceSlots) {

            @Override
            protected boolean canAccess(ItemStack stack, int slot) {
                return canExtract(stack, slot);
            }

            @Override
            protected int getSlotStackLimit(int slot, ItemStack stack) {
                return backpack.getExtendedStackLimit(slot, stack);
            }
        };
    }

    private final class BackpackSinkIterator extends StandardInventoryIterator {

        private final boolean simulated;

        private BackpackSinkIterator(boolean simulated) {
            super(backpack, side, backpack.getAccessibleSlotsFromSide(side.ordinal()), allowedSinkSlots);
            this.simulated = simulated;
        }

        @Override
        protected boolean canAccess(ItemStack stack, int slot) {
            return canInsert(stack, slot);
        }

        @Override
        protected int getSlotStackLimit(int slot, ItemStack stack) {
            return Math.min(backpack.getExtendedStackLimit(slot, stack), slotStackLimit);
        }

        @Override
        public int insert(ImmutableItemStack stack, boolean forced) {
            if (stack == null || stack.isEmpty()) {
                return 0;
            }

            int slotIndex = getCurrentSlot();
            ItemStack inSlot = getStackInSlot(slotIndex);
            ItemStack partialCopy = stack.toStackFast();

            if (!forced && !canInsert(partialCopy, slotIndex)) {
                return stack.getStackSize();
            }

            int maxStack = getSlotStackLimit(slotIndex, partialCopy);
            if (maxStack <= 0) {
                return stack.getStackSize();
            }

            if (!ItemUtil.isStackEmpty(inSlot)) {
                if (!forced && inSlot.stackSize >= maxStack) {
                    return stack.getStackSize();
                }
                if (!ItemHandlerHelpers.canItemStacksStack(inSlot, partialCopy)) {
                    return stack.getStackSize();
                }
                int toInsert = forced ? stack.getStackSize()
                    : Math.min(maxStack - inSlot.stackSize, stack.getStackSize());
                if (toInsert <= 0) {
                    return stack.getStackSize();
                }
                if (!simulated) {
                    ItemStack merged = inSlot.copy();
                    merged.stackSize += toInsert;
                    backpack.getWrapper()
                        .getStackHandler()
                        .setStackInSlot(slotIndex, merged);
                    markDirty();
                }
                return stack.getStackSize() - toInsert;
            }

            int toInsert = forced ? stack.getStackSize() : Math.min(maxStack, stack.getStackSize());
            if (toInsert <= 0) {
                return stack.getStackSize();
            }
            if (!simulated) {
                backpack.getWrapper()
                    .getStackHandler()
                    .setStackInSlot(slotIndex, stack.toStack(toInsert));
                markDirty();
            }
            return stack.getStackSize() - toInsert;
        }

        @Override
        protected void setInventorySlotContents(int slot, ItemStack stack) {
            if (!simulated) {
                super.setInventorySlotContents(slot, stack);
            }
        }

        @Override
        protected void markDirty() {
            if (!simulated) {
                super.markDirty();
            }
        }

        @Override
        protected boolean canExtract(ItemStack stack, int slot) {
            return !simulated && super.canExtract(stack, slot);
        }

        @Override
        public ItemStack extract(int amount, boolean forced) {
            if (simulated) {
                throw new UnsupportedOperationException();
            }
            return super.extract(amount, forced);
        }

        @Override
        public ImmutableItemStack previous() {
            if (simulated) {
                GTNHLib.LOG.warn("This simulated sink iterator doesn't support backward traversal");
                return null;
            }
            return super.previous();
        }
    }
}
