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

import org.jetbrains.annotations.Nullable;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.GuiFactories;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;

import cofh.api.energy.IEnergyHandler;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import lombok.experimental.Delegate;
import ruiseki.okbackpack.api.tier.BackpackTier;
import ruiseki.okbackpack.api.wrapper.IBatteryUpgrade;
import ruiseki.okbackpack.api.wrapper.ITankUpgrade;
import ruiseki.okbackpack.client.gui.container.BackpackModularScreen;
import ruiseki.okbackpack.compat.thaumcraft.IVisChargeTarget;
import ruiseki.okcore.persist.nbt.NBTPersist;
import ruiseki.okcore.tileentity.TileEntityOK;
import tconstruct.api.IExtendedStackLimitProvider;

@Optional.Interface(iface = "tconstruct.api.IExtendedStackLimitProvider", modid = "TConstruct")
public class TEBackpack extends TileEntityOK implements ISidedInventory, IGuiHolder<SidedPosGuiData>,
    TileEntityOK.ITickingTile, IEnergyHandler, IFluidHandler, IVisChargeTarget, IExtendedStackLimitProvider {

    private int[] allSlots;

    @NBTPersist
    private ForgeDirection facing = ForgeDirection.NORTH;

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

    public ForgeDirection getFacing() {
        return facing;
    }

    public void setFacing(ForgeDirection facing) {
        this.facing = facing;
        markDirty();
        onSendUpdate();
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
        double mod = wrapper.applySlotLimitModifiers();
        double raw = 64.0 * mod;
        if (raw >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) Math.ceil(raw);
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
        return true;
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
