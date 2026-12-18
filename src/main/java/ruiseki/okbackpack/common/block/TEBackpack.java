package ruiseki.okbackpack.common.block;

import java.util.Collection;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.GuiFactories;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.gtnewhorizon.gtnhlib.capability.CapabilityProvider;
import com.gtnewhorizon.gtnhlib.capability.item.ItemIO;
import com.gtnewhorizon.gtnhlib.capability.item.ItemSink;
import com.gtnewhorizon.gtnhlib.capability.item.ItemSource;

import cofh.api.energy.IEnergyHandler;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import lombok.experimental.Delegate;
import ruiseki.okbackpack.api.tier.BackpackTier;
import ruiseki.okbackpack.api.wrapper.IBatteryUpgrade;
import ruiseki.okbackpack.api.wrapper.IInfinityUpgrade;
import ruiseki.okbackpack.api.wrapper.ITankUpgrade;
import ruiseki.okbackpack.api.wrapper.IVoidUpgrade;
import ruiseki.okbackpack.client.gui.container.BackpackModularScreen;
import ruiseki.okbackpack.common.item.stack.StackSizeCalculator;
import ruiseki.okbackpack.compat.thaumcraft.IVisChargeTarget;
import ruiseki.okcore.helper.ItemHandlerHelpers;
import ruiseki.okcore.persist.nbt.NBTPersist;
import ruiseki.okcore.tileentity.TileEntityOK;
import tconstruct.api.IExtendedStackLimitProvider;

@Optional.Interface(iface = "tconstruct.api.IExtendedStackLimitProvider", modid = "TConstruct")
public class TEBackpack extends TileEntityOK
    implements ISidedInventory, IGuiHolder<SidedPosGuiData>, TileEntityOK.ITickingTile, IEnergyHandler, IFluidHandler,
    IVisChargeTarget, IExtendedStackLimitProvider, CapabilityProvider {

    private int[] allSlots;

    @NBTPersist(BackpackWrapper.BACKPACK_NBT)
    private BackpackWrapper wrapper;

    @NBTPersist
    private boolean sleepingBagDeployed;
    @NBTPersist
    private int sbx;
    @NBTPersist
    private int sby;
    @NBTPersist
    private int sbz;

    @Delegate
    protected final TileEntityOK.ITickingTile tickingTileComponent = new TileEntityOK.TickingTileComponent(this);

    public TEBackpack() {
        this(null);
    }

    public TEBackpack(@Nullable BackpackTier tier) {
        wrapper = tier == null ? new BackpackWrapper() : new BackpackWrapper(tier);
        bindWrapperChangeHandler();
        refreshAccessibleSlots();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        int x = xCoord;
        int y = yCoord;
        int z = zCoord;
        super.readFromNBT(tag);
        if (!tag.hasKey("x") || !tag.hasKey("y") || !tag.hasKey("z")) {
            xCoord = x;
            yCoord = y;
            zCoord = z;
        }
    }

    public void setWrapper(BackpackWrapper wrapper) {
        this.wrapper = wrapper;
        bindWrapperChangeHandler();
        refreshAccessibleSlots();
    }

    public void loadFromItemStack(@Nullable ItemStack stack) {
        if (stack == null) return;

        NBTTagCompound root = stack.getTagCompound();
        if (root != null && root.hasKey(BackpackWrapper.BACKPACK_NBT, 10)) {
            this.wrapper.deserializeNBT(
                (NBTTagCompound) root.getCompoundTag(BackpackWrapper.BACKPACK_NBT)
                    .copy());
        }
        if (stack.hasDisplayName()) {
            this.wrapper.customName = stack.getDisplayName();
        }

        bindWrapperChangeHandler();
        refreshAccessibleSlots();
        markDirty();
        onSendUpdate();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        if (worldObj == null) {
            super.readFromNBT(tag);
            return;
        }

        // OKCore's ItemBlockNBT also reads the tag of the placed item into the placed tile entity. It has no position,
        // which would be read as 0, 0, 0: the world saved with that crashes when it is loaded. Everything the item
        // knows was already taken by loadFromItemStack.
        if (!tag.hasKey("x")) return;

        // Items picked from a placed backpack have the position of the original.
        int x = xCoord;
        int y = yCoord;
        int z = zCoord;
        super.readFromNBT(tag);
        xCoord = x;
        yCoord = y;
        zCoord = z;
    }

    private void bindWrapperChangeHandler() {
        if (this.wrapper != null) {
            this.wrapper.setInventorySlotChangeHandler(() -> {
                markDirty();
                onSendUpdate();
            });
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        bindWrapperChangeHandler();
        refreshAccessibleSlots();
    }

    @Override
    protected void onSendUpdate() {
        if (worldObj == null) return;
        getPos();
        super.onSendUpdate();
    }

    @Override
    public void onUpdateReceived() {
        super.onUpdateReceived();
        if (worldObj != null && worldObj.isRemote) {
            worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord);
        }
    }

    private void refreshAccessibleSlots() {
        int slotCount = wrapper == null ? 0 : wrapper.getSlots();
        if (allSlots != null && allSlots.length == slotCount) {
            return;
        }

        allSlots = new int[slotCount];
        for (int i = 0; i < allSlots.length; i++) {
            allSlots[i] = i;
        }
    }

    public BackpackWrapper getWrapper() {
        return wrapper;
    }

    public ItemStack getUpgradeStack(int slot) {
        return wrapper.getUpgradeHandler()
            .getStackInSlot(slot);
    }

    public int getUpgradeSlotCount() {
        return wrapper.getUpgradeHandler()
            .getSlots();
    }

    public int getBackpackSlotCount() {
        return wrapper.backpackSlots;
    }

    public boolean onBlockActivated(World world, EntityPlayer player, ForgeDirection side, float hitX, float hitY,
        float hitZ) {
        if (wrapper.canPlayerAccess(player.getUniqueID())) {
            if (!worldObj.isRemote) {
                GuiFactories.sidedTileEntity()
                    .open(player, xCoord, yCoord, zCoord, ForgeDirection.UNKNOWN);
            }
        }
        return true;
    }

    @Override
    protected void updateTileEntity() {
        super.updateTileEntity();

        if (wrapper.tick(worldObj, getPos())) {
            markDirty();
            onSendUpdate();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ModularScreen createScreen(SidedPosGuiData data, ModularPanel mainPanel) {
        return new BackpackModularScreen(mainPanel);
    }

    @Override
    public ModularPanel buildUI(SidedPosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        return new BackpackGuiHolder.TileEntityGuiHolder(wrapper).buildUI(data, syncManager, settings);
    }

    @Override
    public void invalidate() {
        if (worldObj != null && !worldObj.isRemote) {
            wrapper.forceStopAllJukeboxes(worldObj, xCoord + 0.5f, yCoord + 0.5f, zCoord + 0.5f);
        }
        super.invalidate();
    }

    @Override
    public void onChunkLoad() {
        super.onChunkLoad();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        refreshAccessibleSlots();
        return allSlots;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        if (slot < 0 || slot >= getSizeInventory()) {
            return false;
        }
        if (!wrapper.canInsert(slot, stack)) {
            return false;
        }
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        if (slot < 0 || slot >= getSizeInventory()) {
            return false;
        }
        ItemStack existing = wrapper.getStackInSlot(slot);
        if (existing == null || existing.stackSize < stack.stackSize) {
            return false;
        }
        if (!wrapper.canExtract(slot, stack)) {
            return false;
        }
        return stack.getItem() == existing.getItem();
    }

    @Override
    public int getSizeInventory() {
        refreshAccessibleSlots();
        return wrapper.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= getSizeInventory()) {
            return null;
        }
        return wrapper.getStackInSlot(slot);
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (slot < 0 || slot >= getSizeInventory()) {
            return null;
        }
        ItemStack fromStack = wrapper.getStackInSlot(slot);
        if (fromStack == null) {
            return null;
        }
        if (fromStack.stackSize <= amount) {
            wrapper.setStackInSlot(slot, null);
            return fromStack;
        }
        ItemStack result = fromStack.splitStack(amount);
        wrapper.setStackInSlot(slot, fromStack.stackSize > 0 ? fromStack : null);
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getSizeInventory()) return;

        if (stack != null && stack.stackSize > getExtendedStackLimit(slot, stack)) return;
        wrapper.setStackInSlot(slot, stack);
    }

    @Override
    public String getInventoryName() {
        return wrapper.getInventoryName();
    }

    @Override
    public boolean hasCustomInventoryName() {
        return wrapper.hasCustomInventoryName();
    }

    @Override
    public int getInventoryStackLimit() {
        return StackSizeCalculator.calculateStackLimit(64, wrapper.applySlotLimitModifiers());
    }

    public int getExtendedStackLimit(int slot, ItemStack stack) {
        if (stack == null) {
            return 0;
        }
        return wrapper.getStackHandler()
            .getStackLimit(slot, stack);
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return canInteractWith(player);
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getSizeInventory() || stack == null) {
            return false;
        }
        return wrapper.getStackHandler()
            .isItemValid(slot, stack) && wrapper.canAddStack(slot, stack);
    }

    @Override
    public @Nullable <T> T getCapability(@NotNull Class<T> capability, @NotNull ForgeDirection side) {
        if (capability == ItemIO.class || capability == ItemSink.class || capability == ItemSource.class) {
            return capability.cast(new BackpackItemIO(this, side));
        }
        return null;
    }

    public boolean hasInsertableSpace(int side) {
        return hasInsertableSpace(side, null, Integer.MAX_VALUE);
    }

    public boolean hasInsertableSpace(int side, @Nullable int[] allowedSlots, int maxSlotStackLimit) {
        if (maxSlotStackLimit <= 0) {
            return false;
        }
        int[] candidateSlots = resolveCandidateSlots(side, allowedSlots);
        if (candidateSlots.length == 0) {
            return false;
        }
        for (int slot : candidateSlots) {
            ItemStack existing = getStackInSlot(slot);
            if (existing == null || existing.stackSize <= 0) {
                return true;
            }
            int limit = Math.min(getExtendedStackLimit(slot, existing), maxSlotStackLimit);
            if (existing.stackSize < limit) {
                return true;
            }
        }
        return !wrapper.gatherCapabilityUpgrades(IVoidUpgrade.class)
            .isEmpty();
    }

    public @Nullable ItemStack insertItemFromSide(@Nullable ItemStack stack, int side, boolean simulate) {
        return insertItemFromSide(stack, side, null, Integer.MAX_VALUE, simulate);
    }

    public @Nullable ItemStack insertItemFromSide(@Nullable ItemStack stack, int side, @Nullable int[] allowedSlots,
        int maxSlotStackLimit, boolean simulate) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        if (maxSlotStackLimit <= 0) {
            return stack.copy();
        }

        int[] candidateSlots = resolveCandidateSlots(side, allowedSlots);
        if (candidateSlots.length == 0) {
            return stack.copy();
        }

        ItemStack remaining = stack.copy();
        if (canVoidIncoming(remaining, IVoidUpgrade.VoidType.ANY, candidateSlots)) {
            return null;
        }

        boolean changed = false;

        // Pass 1: memorized slots with existing matching stacks
        for (int slot : candidateSlots) {
            if (remaining == null || remaining.stackSize <= 0) break;
            if (!wrapper.isSlotMemorized(slot)) continue;
            ItemStack existing = getStackInSlot(slot);
            if (existing == null || !ItemHandlerHelpers.canItemStacksStack(existing, remaining)) continue;
            int inserted = insertIntoSlot(slot, remaining, existing, side, maxSlotStackLimit, simulate);
            if (inserted > 0) {
                changed = true;
                remaining.stackSize -= inserted;
                if (remaining.stackSize <= 0) remaining = null;
            }
        }

        // Pass 2: empty memorized slots
        for (int slot : candidateSlots) {
            if (remaining == null || remaining.stackSize <= 0) break;
            if (!wrapper.isSlotMemorized(slot)) continue;
            if (getStackInSlot(slot) != null) continue;
            int inserted = insertIntoSlot(slot, remaining, null, side, maxSlotStackLimit, simulate);
            if (inserted > 0) {
                changed = true;
                remaining.stackSize -= inserted;
                if (remaining.stackSize <= 0) remaining = null;
            }
        }

        // Pass 3: non-memorized slots with existing matching stacks
        for (int slot : candidateSlots) {
            if (remaining == null || remaining.stackSize <= 0) break;
            if (wrapper.isSlotMemorized(slot)) continue;
            ItemStack existing = getStackInSlot(slot);
            if (existing == null || !ItemHandlerHelpers.canItemStacksStack(existing, remaining)) continue;
            int inserted = insertIntoSlot(slot, remaining, existing, side, maxSlotStackLimit, simulate);
            if (inserted > 0) {
                changed = true;
                remaining.stackSize -= inserted;
                if (remaining.stackSize <= 0) remaining = null;
            }
        }

        if (remaining != null && remaining.stackSize > 0
            && hasMatchingStoredStack(remaining)
            && canVoidIncoming(remaining, IVoidUpgrade.VoidType.OVERFLOW, candidateSlots)) {
            if (changed && !simulate) {
                markDirty();
            }
            return null;
        }

        // Pass 4: empty non-memorized slots
        for (int slot : candidateSlots) {
            if (remaining == null || remaining.stackSize <= 0) break;
            if (wrapper.isSlotMemorized(slot)) continue;
            if (getStackInSlot(slot) != null) continue;
            int inserted = insertIntoSlot(slot, remaining, null, side, maxSlotStackLimit, simulate);
            if (inserted > 0) {
                changed = true;
                remaining.stackSize -= inserted;
                if (remaining.stackSize <= 0) remaining = null;
            }
        }

        if (changed && !simulate) {
            markDirty();
        }

        return remaining != null && remaining.stackSize > 0 ? remaining : null;
    }

    private int[] resolveCandidateSlots(int side, @Nullable int[] allowedSlots) {
        int[] accessible = getAccessibleSlotsFromSide(side);
        if (allowedSlots == null) {
            return accessible;
        }
        int slotCount = getSizeInventory();
        if (slotCount <= 0 || allowedSlots.length == 0) {
            return new int[0];
        }
        boolean[] seen = new boolean[slotCount];
        int[] filtered = new int[Math.min(allowedSlots.length, slotCount)];
        int count = 0;
        for (int slot : allowedSlots) {
            if (slot >= 0 && slot < slotCount && !seen[slot]) {
                seen[slot] = true;
                filtered[count++] = slot;
            }
        }
        if (count == filtered.length) {
            return filtered;
        }
        int[] trimmed = new int[count];
        System.arraycopy(filtered, 0, trimmed, 0, count);
        return trimmed;
    }

    private boolean canVoidIncoming(ItemStack stack, IVoidUpgrade.VoidType expectedType, int[] candidateSlots) {
        Map<Integer, IVoidUpgrade> voidUpgrades = wrapper.gatherCapabilityUpgrades(IVoidUpgrade.class);
        if (voidUpgrades.isEmpty()) {
            return false;
        }
        boolean allowedByFilter = false;
        for (int slot : candidateSlots) {
            if (wrapper.canInsert(slot, stack)) {
                allowedByFilter = true;
                break;
            }
        }
        if (!allowedByFilter) {
            return false;
        }
        for (IVoidUpgrade upgrade : voidUpgrades.values()) {
            if (upgrade.getVoidType() == expectedType && upgrade.canVoid(stack)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasMatchingStoredStack(ItemStack stack) {
        int slotCount = getSizeInventory();
        for (int i = 0; i < slotCount; i++) {
            ItemStack existing = getStackInSlot(i);
            if (existing != null && ItemHandlerHelpers.canItemStacksStack(existing, stack)) {
                return true;
            }
        }
        return false;
    }

    private int insertIntoSlot(int slot, ItemStack incoming, @Nullable ItemStack existing, int side,
        int maxSlotStackLimit, boolean simulate) {
        if (!canInsertItem(slot, incoming, side)) {
            return 0;
        }
        int limit = Math.min(getExtendedStackLimit(slot, incoming), maxSlotStackLimit);
        if (limit <= 0) {
            return 0;
        }
        int current = existing == null ? 0 : existing.stackSize;
        int space = limit - current;
        if (space <= 0) {
            return 0;
        }
        int toInsert = Math.min(incoming.stackSize, space);
        if (!simulate) {
            ItemStack updated;
            if (existing == null) {
                updated = incoming.copy();
                updated.stackSize = !wrapper.gatherCapabilityUpgrades(IInfinityUpgrade.class)
                    .isEmpty() ? Integer.MAX_VALUE : toInsert;
            } else {
                updated = existing.copy();
                updated.stackSize = current + toInsert;
            }
            wrapper.getStackHandler()
                .setStackInSlot(slot, updated);
        }
        return toInsert;
    }

    public int getMainColor() {
        return wrapper.getMainColor();
    }

    public int getAccentColor() {
        return wrapper.getAccentColor();
    }

    public boolean isSleepingBagDeployed() {
        return this.sleepingBagDeployed;
    }

    public void setSleepingBagDeployed(boolean state) {
        this.sleepingBagDeployed = state;
        markDirty();
        onSendUpdate();
    }

    public boolean deploySleepingBag(EntityPlayer player, World world, int meta, int cX, int cY, int cZ) {
        if (world.isRemote) return false;

        sleepingBagDeployed = BlockSleepingBag.spawnSleepingBag(player, world, meta, cX, cY, cZ);
        if (sleepingBagDeployed) {
            sbx = cX;
            sby = cY;
            sbz = cZ;
            markDirty();
            onSendUpdate();
        }
        return sleepingBagDeployed;
    }

    public void removeSleepingBag(World world) {
        if (sleepingBagDeployed && world.blockExists(sbx, sby, sbz)
            && world.getBlock(sbx, sby, sbz) == BlockSleepingBagConfig._instance.getInstance())
            world.func_147480_a(sbx, sby, sbz, false);

        sleepingBagDeployed = false;
        markDirty();
    }

    private IBatteryUpgrade getBatteryUpgrade() {
        Map<Integer, IBatteryUpgrade> batteries = wrapper.gatherCapabilityUpgrades(IBatteryUpgrade.class);
        if (batteries.isEmpty()) return null;
        return batteries.values()
            .iterator()
            .next();
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        IBatteryUpgrade battery = getBatteryUpgrade();
        if (battery == null) return 0;
        int received = battery.receiveEnergy(maxReceive, simulate);
        if (!simulate && received > 0) {
            markDirty();
        }
        return received;
    }

    @Override
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
        IBatteryUpgrade battery = getBatteryUpgrade();
        if (battery == null) return 0;
        int extracted = battery.extractEnergy(maxExtract, simulate);
        if (!simulate && extracted > 0) {
            markDirty();
        }
        return extracted;
    }

    @Override
    public int getEnergyStored(ForgeDirection forgeDirection) {
        IBatteryUpgrade battery = getBatteryUpgrade();
        return battery != null ? battery.getEnergyStored() : 0;
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection forgeDirection) {
        IBatteryUpgrade battery = getBatteryUpgrade();
        return battery != null ? battery.getMaxEnergyStored() : 0;
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return getBatteryUpgrade() != null;
    }

    private ITankUpgrade getTankForFill(Fluid fluid) {
        ITankUpgrade emptyTank = null;
        for (ITankUpgrade tank : wrapper.gatherCapabilityUpgrades(ITankUpgrade.class)
            .values()) {
            FluidStack contents = tank.getContents();
            if (contents != null && contents.getFluid() == fluid) {
                if (contents.amount < tank.getTankCapacity()) return tank;
            } else if (contents == null && emptyTank == null) {
                emptyTank = tank;
            }
        }
        return emptyTank;
    }

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        if (resource == null || resource.amount <= 0) return 0;
        ITankUpgrade tank = getTankForFill(resource.getFluid());
        if (tank == null) return 0;
        int filled = tank.fill(resource, doFill);
        if (doFill && filled > 0) markDirty();
        return filled;
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        if (resource == null || resource.amount <= 0) return null;
        for (ITankUpgrade tank : wrapper.gatherCapabilityUpgrades(ITankUpgrade.class)
            .values()) {
            FluidStack contents = tank.getContents();
            if (contents != null && contents.getFluid() == resource.getFluid()) {
                FluidStack drained = tank.drain(resource.amount, doDrain);
                if (drained != null && doDrain) markDirty();
                return drained;
            }
        }
        return null;
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        if (maxDrain <= 0) return null;
        for (ITankUpgrade tank : wrapper.gatherCapabilityUpgrades(ITankUpgrade.class)
            .values()) {
            FluidStack contents = tank.getContents();
            if (contents != null && contents.amount > 0) {
                FluidStack drained = tank.drain(maxDrain, doDrain);
                if (drained != null && doDrain) markDirty();
                return drained;
            }
        }
        return null;
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        if (fluid == null) return false;
        return getTankForFill(fluid) != null;
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        for (ITankUpgrade tank : wrapper.gatherCapabilityUpgrades(ITankUpgrade.class)
            .values()) {
            FluidStack contents = tank.getContents();
            if (contents != null && (fluid == null || contents.getFluid() == fluid)) return true;
        }
        return false;
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        Collection<ITankUpgrade> tanks = wrapper.gatherCapabilityUpgrades(ITankUpgrade.class)
            .values();
        FluidTankInfo[] info = new FluidTankInfo[tanks.size()];
        int i = 0;
        for (ITankUpgrade tank : tanks) {
            info[i++] = new FluidTankInfo(tank.getContents(), tank.getTankCapacity());
        }
        return info;
    }

    @Override
    public Iterable<ItemStack> getVisChargeableStacks() {
        return wrapper.getVisChargeableStacks();
    }

    @Override
    public void onVisCharged() {
        markDirty();
    }

}
