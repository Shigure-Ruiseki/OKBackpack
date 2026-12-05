package ruiseki.okbackpack.common.block;

import static ruiseki.okbackpack.common.init.TierRegistries.LEATHER;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

import org.jetbrains.annotations.Nullable;

import com.cleanroommc.modularui.factory.inventory.InventoryType;
import com.github.bsideup.jabel.Desugar;

import cpw.mods.fml.common.network.NetworkRegistry;
import ruiseki.okbackpack.OKBackpack;
import ruiseki.okbackpack.api.IBackpackWrapper;
import ruiseki.okbackpack.api.SortType;
import ruiseki.okbackpack.api.tier.BackpackTier;
import ruiseki.okbackpack.api.tier.TierRegistry;
import ruiseki.okbackpack.api.upgrade.UpgradeSlotChangeResult;
import ruiseki.okbackpack.api.wrapper.IEntityApplicable;
import ruiseki.okbackpack.api.wrapper.IFilterUpgrade;
import ruiseki.okbackpack.api.wrapper.IInceptionUpgrade;
import ruiseki.okbackpack.api.wrapper.IInfinityUpgrade;
import ruiseki.okbackpack.api.wrapper.IInventoryModifiable;
import ruiseki.okbackpack.api.wrapper.IJukeboxUpgrade;
import ruiseki.okbackpack.api.wrapper.IPickupUpgrade;
import ruiseki.okbackpack.api.wrapper.ISlotModifiable;
import ruiseki.okbackpack.api.wrapper.ISmeltingUpgrade;
import ruiseki.okbackpack.api.wrapper.IStackSizeUpgrade;
import ruiseki.okbackpack.api.wrapper.ITickable;
import ruiseki.okbackpack.api.wrapper.IToggleable;
import ruiseki.okbackpack.api.wrapper.ITravelersUpgrade;
import ruiseki.okbackpack.api.wrapper.IUpgradeWrapper;
import ruiseki.okbackpack.client.gui.handler.BackpackItemStackHandler;
import ruiseki.okbackpack.client.gui.handler.UpgradeItemStackHandler;
import ruiseki.okbackpack.common.helpers.BackpackEntityHelpers;
import ruiseki.okbackpack.common.helpers.BackpackItemStackHelpers;
import ruiseki.okbackpack.common.helpers.BackpackSettingsTemplate;
import ruiseki.okbackpack.common.helpers.UpgradeFeatureHelper;
import ruiseki.okbackpack.common.network.PacketJukeboxPlaybackState;
import ruiseki.okbackpack.compat.thaumcraft.IUpgradeVisChargeTarget;
import ruiseki.okcore.datastructure.BlockPos;
import ruiseki.okcore.helper.ItemHandlerHelpers;
import ruiseki.okcore.helper.ItemNBTHelpers;
import ruiseki.okcore.helper.LangHelpers;

public class BackpackWrapper implements IBackpackWrapper {

    private static final double MAX_SLEEPING_BAG_DISTANCE_SQ = 32.0D * 32.0D;
    private static final int SLEEPING_BAG_DISTANCE_CHECK_INTERVAL = 10;

    public BackpackTier tier;
    public ItemStack backpack;

    public final BackpackItemStackHandler backpackHandler;
    public UpgradeItemStackHandler upgradeHandler;
    public int backpackSlots;
    public int upgradeSlots;

    public int mainColor;
    public int accentColor;

    public SortType sortType;

    public boolean lockBackpack;
    public String playerUuid;

    public boolean keepTab;

    public boolean shiftClickIntoOpenTab;

    public boolean keepSearchPhrase;
    public String searchPhrase;

    public boolean usePlayerSettings;
    public int noSortColorIndex;
    public final List<SettingsPreset> settingsPresets = new ArrayList<>();

    private int tabStartIndex = 0;

    public String customName;

    public boolean isDirty;

    private NBTTagCompound persistedContents;

    private Runnable onInventoryHandlerRefresh = () -> {};

    public String uuid;

    public boolean sleepingBagDeployed;
    public int sleepingBagX;
    public int sleepingBagY;
    public int sleepingBagZ;

    private final Set<Integer> pendingJukeboxStops = new HashSet<>();
    private List<VisChargeTargetEntry> visChargeTargetsCache = null;

    public int slotIndex = -1;
    public InventoryType type = null;

    public BackpackWrapper() {
        this(null, TierRegistry.getTier(LEATHER));
    }

    public BackpackWrapper(ItemStack backpack) {
        this(backpack, TierRegistry.getTier(LEATHER));
    }

    public BackpackWrapper(BackpackTier tier) {
        this(null, tier);
    }

    public BackpackWrapper(ItemStack backpack, BlockBackpack.ItemBackpack item) {
        this(backpack, item.getTier());
    }

    public BackpackWrapper(ItemStack backpack, BackpackTier tier) {
        this.backpack = backpack;
        this.tier = tier;
        this.backpackSlots = tier.getBackpackSlots();
        this.upgradeSlots = tier.getUpgradeSlots();
        this.mainColor = 0xFFCC613A;
        this.accentColor = 0xFF622E1A;
        this.sortType = SortType.BY_NAME;
        this.lockBackpack = false;
        this.uuid = resolveUuid(backpack);
        this.playerUuid = "";
        this.keepTab = true;
        this.shiftClickIntoOpenTab = false;
        this.keepSearchPhrase = false;
        this.searchPhrase = "";
        this.usePlayerSettings = false;
        this.noSortColorIndex = 0;
        this.sleepingBagDeployed = false;
        ensureDefaultSettingsPreset();

        this.backpackHandler = new BackpackItemStackHandler(backpackSlots, this) {

            @Override
            protected void onContentsChanged(int slot) {
                super.onContentsChanged(slot);
                markDirty();
            }
        };

        this.upgradeHandler = new UpgradeItemStackHandler(upgradeSlots, this) {

            private void detectPlayingJukeboxRemoval(int slot) {
                if (justSavingNbtChange) return;
                ItemStack existing = getStackInSlot(slot);
                if (existing != null && ItemNBTHelpers.getBoolean(existing, IJukeboxUpgrade.PLAYING_TAG, false)) {
                    pendingJukeboxStops.add(slot);
                }
            }

            @Override
            protected void onContentsChanged(int slot) {
                super.onContentsChanged(slot);
                markDirty();
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (!simulate) {
                    detectPlayingJukeboxRemoval(slot);
                }
                ItemStack extracted = super.extractItem(slot, amount, simulate);
                if (!simulate && extracted != null) {
                    NBTTagCompound tag = extracted.getTagCompound();
                    if (tag != null) {
                        if (tag.hasKey(ISmeltingUpgrade.COOK_TIME_TAG)) {
                            tag.removeTag(ISmeltingUpgrade.COOK_TIME_TAG);
                            tag.removeTag(ISmeltingUpgrade.BURN_TIME_TAG);
                            tag.removeTag(ISmeltingUpgrade.BURN_TIME_TOTAL_TAG);
                        }
                        if (tag.hasKey(IJukeboxUpgrade.PLAYING_TAG)) {
                            tag.removeTag(IJukeboxUpgrade.PLAYING_TAG);
                            tag.removeTag(IJukeboxUpgrade.PROGRESS_TICKS_TAG);
                            tag.removeTag(IJukeboxUpgrade.PENDING_STOP_SYNC_TAG);
                        }
                    }
                }
                return extracted;
            }
        };

        readFromItem();
    }

    @Override
    public BackpackItemStackHandler getStackHandler() {
        return backpackHandler;
    }

    @Override
    public UpgradeItemStackHandler getUpgradeHandler() {
        return upgradeHandler;
    }

    @Override
    public int getSlots() {
        return backpackHandler.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        ItemStack stack = backpackHandler.getStackInSlot(slot);

        Map<Integer, IInventoryModifiable> mods = gatherCapabilityUpgrades(IInventoryModifiable.class);
        for (IInventoryModifiable mod : mods.values()) {
            stack = mod.onGet(slot, stack);
        }

        return stack;
    }

    @Override
    public void setStackInSlot(int slot, @Nullable ItemStack stack) {
        Map<Integer, IInventoryModifiable> mods = gatherCapabilityUpgrades(IInventoryModifiable.class);
        for (IInventoryModifiable mod : mods.values()) {
            stack = mod.onSet(slot, stack);
        }

        backpackHandler.setStackInSlot(slot, stack);
    }

    @Override
    public @Nullable ItemStack insertItem(int slot, @Nullable ItemStack stack, boolean simulate) {

        // Apply slot-level modifications
        Map<Integer, IInventoryModifiable> mods = gatherCapabilityUpgrades(IInventoryModifiable.class);
        for (IInventoryModifiable mod : mods.values()) {
            stack = mod.onInsert(slot, stack, simulate);
            if (stack == null) return null;
        }

        return backpackHandler.prioritizedInsertion(slot, stack, simulate);
    }

    @Override
    public @Nullable ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack extracted = backpackHandler.extractItem(slot, amount, simulate);
        if (extracted == null) return null;

        // Apply IInventoryModifiable wrappers
        Map<Integer, IInventoryModifiable> mods = gatherCapabilityUpgrades(IInventoryModifiable.class);
        for (IInventoryModifiable mod : mods.values()) {
            extracted = mod.onExtract(slot, extracted, simulate);
            if (extracted == null) return null; // cancel extraction
        }

        return extracted;
    }

    private @Nullable ItemStack insertItemDirect(int slot, @Nullable ItemStack stack, boolean simulate) {
        if (stack == null || stack.stackSize <= 0) return null;
        if (!backpackHandler.isVisualSlot(slot) || !canAddStack(slot, stack)) {
            return stack;
        }

        Map<Integer, IInventoryModifiable> mods = gatherCapabilityUpgrades(IInventoryModifiable.class);
        for (IInventoryModifiable mod : mods.values()) {
            stack = mod.onInsert(slot, stack, simulate);
            if (stack == null) return null;
        }

        return backpackHandler.insertItem(slot, stack, simulate);
    }

    @Override
    public @Nullable ItemStack insertItem(@Nullable ItemStack stack, boolean simulate) {
        if (stack == null || stack.stackSize <= 0) return null;

        ItemStack remaining = ItemHandlerHelpers.copyStackWithSize(stack, stack.stackSize);
        int slotCount = backpackHandler.getSlots();
        boolean attempted = false;

        // Pass 1: memorized slots with existing matching stacks
        for (int i = 0; i < slotCount && remaining != null; i++) {
            if (!backpackHandler.isSlotMemorized(i)) continue;
            ItemStack existing = backpackHandler.getStackInSlot(i);
            if (existing != null && ItemHandlerHelpers.canItemStacksStack(existing, remaining)) {
                attempted = true;
                remaining = insertItemDirect(i, remaining, simulate);
            }
        }

        // Pass 2: empty memorized slots
        for (int i = 0; i < slotCount && remaining != null; i++) {
            if (!backpackHandler.isSlotMemorized(i)) continue;
            if (backpackHandler.getStackInSlot(i) == null) {
                attempted = true;
                remaining = insertItemDirect(i, remaining, simulate);
            }
        }

        // Pass 3: non-memorized slots with existing matching stacks
        for (int i = 0; i < slotCount && remaining != null; i++) {
            if (backpackHandler.isSlotMemorized(i)) continue;
            ItemStack existing = backpackHandler.getStackInSlot(i);
            if (existing != null && ItemHandlerHelpers.canItemStacksStack(existing, remaining)) {
                attempted = true;
                remaining = insertItemDirect(i, remaining, simulate);
            }
        }

        // Pass 4: empty non-memorized slots
        for (int i = 0; i < slotCount && remaining != null; i++) {
            if (backpackHandler.isSlotMemorized(i)) continue;
            if (backpackHandler.getStackInSlot(i) == null) {
                attempted = true;
                remaining = insertItemDirect(i, remaining, simulate);
            }
        }

        if (!attempted && remaining != null && slotCount > 0) {
            remaining = insertItemDirect(0, remaining, simulate);
        }

        return remaining;
    }

    @Override
    public ItemStack extractItem(ItemStack wanted, int amount, boolean simulate) {
        if (wanted == null || amount <= 0) return null;

        int remaining = amount;
        ItemStack result = null;

        for (int i = 0; i < backpackHandler.getSlots(); i++) {
            ItemStack slotStack = getStackInSlot(i);
            if (slotStack != null && slotStack.isItemEqual(wanted)) {
                int take = Math.min(slotStack.stackSize, remaining);
                ItemStack extracted = extractItem(i, take, simulate);

                if (result == null) {
                    result = extracted;
                } else if (extracted != null) {
                    result.stackSize += extracted.stackSize;
                }

                remaining -= take;
                if (remaining <= 0) break;
            }
        }

        return result;
    }

    @Override
    public int getSlotLimit(int slot) {
        return backpackHandler.getSlotLimit(slot);
    }

    // Setting
    @Override
    public boolean isSlotMemorized(int slotIndex) {
        return backpackHandler.isSlotMemorized(slotIndex);
    }

    @Override
    public ItemStack getMemoryStack(int slotIndex) {
        return backpackHandler.getMemoryStack(slotIndex);
    }

    @Override
    public void setMemoryStack(int slotIndex, boolean respectNBT) {
        ItemStack currentStack = getStackInSlot(slotIndex);
        if (currentStack == null) return;

        ItemStack copiedStack = currentStack.copy();
        copiedStack.stackSize = 1;
        backpackHandler.setMemoryStack(slotIndex, copiedStack);
        backpackHandler.setRespectNBT(slotIndex, respectNBT);
    }

    @Override
    public void unsetMemoryStack(int slotIndex) {
        backpackHandler.setMemoryStack(slotIndex, null);
        backpackHandler.setRespectNBT(slotIndex, false);
    }

    @Override
    public boolean isMemoryStackRespectNBT(int slotIndex) {
        return backpackHandler.isRespectNBT(slotIndex);
    }

    @Override
    public void setMemoryStackRespectNBT(int slotIndex, boolean respect) {
        backpackHandler.setRespectNBT(slotIndex, respect);
    }

    @Override
    public boolean isSlotLocked(int slotIndex) {
        return backpackHandler.isSlotLocked(slotIndex);
    }

    @Override
    public void setSlotLocked(int slotIndex, boolean locked) {
        backpackHandler.setSlotLocked(slotIndex, locked);
    }

    @Override
    public double applyStackLimitModifiers() {
        if (!gatherCapabilityUpgrades(IInfinityUpgrade.class).isEmpty()) {
            return Integer.MAX_VALUE;
        }

        Map<Integer, IStackSizeUpgrade> gathered = gatherCapabilityUpgrades(IStackSizeUpgrade.class);
        if (gathered.isEmpty()) return 1;

        double additiveTotal = 0;
        double downgradeProduct = 1;
        boolean hasAdditive = false;
        for (IStackSizeUpgrade mod : gathered.values()) {
            if (mod.isDowngrade()) {
                downgradeProduct *= mod.getMultiplier();
            } else {
                additiveTotal += mod.getMultiplier();
                hasAdditive = true;
            }
        }

        double total = (hasAdditive ? additiveTotal : 1) * downgradeProduct;

        return total <= 0 ? 1 : total;
    }

    @Override
    public double applySlotLimitModifiers() {
        if (!gatherCapabilityUpgrades(IInfinityUpgrade.class).isEmpty()) {
            return Integer.MAX_VALUE;
        }

        Map<Integer, IStackSizeUpgrade> gathered = gatherCapabilityUpgrades(IStackSizeUpgrade.class);
        if (gathered.isEmpty()) return 1;

        double additiveTotal = 0;
        double downgradeProduct = 1;
        boolean hasAdditive = false;
        for (IStackSizeUpgrade mod : gathered.values()) {
            if (mod.isDowngrade()) {
                downgradeProduct *= mod.getMultiplier();
            } else {
                additiveTotal += mod.getMultiplier();
                hasAdditive = true;
            }
        }

        double total = (hasAdditive ? additiveTotal : 1) * downgradeProduct;

        return total <= 0 ? 1 : total;
    }

    @Override
    public boolean canAddUpgrade(int slot, ItemStack stack) {
        for (int i = 0; i < upgradeSlots; i++) {
            ItemStack upgradeStack = upgradeHandler.getStackInSlot(i);
            if (upgradeStack == null) continue;

            IUpgradeWrapper wrapper = this.getUpgradeHandler()
                .getWrapperInSlot(i);
            if (wrapper == null) continue;
            if (wrapper instanceof IToggleable toggleable && !toggleable.isEnabled()) continue;

            if (wrapper instanceof ISlotModifiable modifiable) {
                if (!modifiable.canAddUpgrade(slot, stack)) return false;
            }
        }
        return true;
    }

    @Override
    public boolean canAddStack(int slot, ItemStack stack) {
        if (BackpackEntityHelpers.isBackpackStack(stack, false)) {
            for (int i = 0; i < upgradeSlots; i++) {
                ItemStack upgradeStack = upgradeHandler.getStackInSlot(i);
                if (upgradeStack == null) continue;

                IUpgradeWrapper wrapper = this.getUpgradeHandler()
                    .getWrapperInSlot(i);
                if (!(wrapper instanceof IInceptionUpgrade inception)) continue;
                if (!UpgradeFeatureHelper.isUpgradeRuntimeEnabled(wrapper) || !inception.isEnabled()) continue;

                if (((ISlotModifiable) inception).canAddStack(slot, stack)) {
                    return true;
                }
            }

            return false;
        }

        for (int i = 0; i < upgradeSlots; i++) {
            ItemStack upgradeStack = upgradeHandler.getStackInSlot(i);
            if (upgradeStack == null) continue;

            IUpgradeWrapper wrapper = this.getUpgradeHandler()
                .getWrapperInSlot(i);
            if (wrapper == null || !UpgradeFeatureHelper.isUpgradeRuntimeEnabled(wrapper)) continue;
            if (wrapper instanceof IToggleable toggleable && !toggleable.isEnabled()) continue;

            if (wrapper instanceof ISlotModifiable modifiable && !modifiable.canAddStack(slot, stack)) {
                return false;
            }
        }

        return true;
    }

    @Override
    public boolean canRemoveUpgrade(int slot) {
        return getRemoveUpgradeResult(slot).isSuccessful();
    }

    @Override
    public UpgradeSlotChangeResult getRemoveUpgradeResult(int slot) {
        ItemStack upgradeStack = upgradeHandler.getStackInSlot(slot);
        if (upgradeStack == null) return UpgradeSlotChangeResult.success();

        IUpgradeWrapper wrapper = this.getUpgradeHandler()
            .getWrapperInSlot(slot);
        if (wrapper == null) return UpgradeSlotChangeResult.success();
        if (wrapper instanceof IToggleable toggleable && !toggleable.isEnabled()
            && !(wrapper instanceof IInceptionUpgrade)) return UpgradeSlotChangeResult.success();

        if (wrapper instanceof ISlotModifiable modifiable) {
            return modifiable.getRemoveUpgradeResult(slot);
        }

        return UpgradeSlotChangeResult.success();
    }

    @Override
    public boolean canReplaceUpgrade(int slot, ItemStack replacement) {
        return getReplaceUpgradeResult(slot, replacement).isSuccessful();
    }

    @Override
    public UpgradeSlotChangeResult getReplaceUpgradeResult(int slot, ItemStack replacement) {
        ItemStack upgradeStack = upgradeHandler.getStackInSlot(slot);
        if (upgradeStack == null) return UpgradeSlotChangeResult.success();

        IUpgradeWrapper wrapper = this.getUpgradeHandler()
            .getWrapperInSlot(slot);
        if (wrapper == null) return UpgradeSlotChangeResult.success();
        if (wrapper instanceof IToggleable toggleable && !toggleable.isEnabled()
            && !(wrapper instanceof IInceptionUpgrade)) return UpgradeSlotChangeResult.success();

        if (wrapper instanceof ISlotModifiable modifiable) {
            return modifiable.getReplaceUpgradeResult(slot, replacement);
        }
        return UpgradeSlotChangeResult.success();
    }

    @Override
    public boolean tick(EntityPlayer player) {
        Map<Integer, ITickable> gathered = gatherCapabilityUpgrades(ITickable.class);

        boolean dirty = clearSleepingBagWhenTooFar(player);

        for (ITickable wrapper : gathered.values()) {
            dirty |= wrapper.tick(player);
        }

        // Process disabled jukebox upgrades that have a pending stop sync
        for (int i = 0; i < upgradeSlots; i++) {
            if (gathered.containsKey(i)) continue;
            ItemStack stack = upgradeHandler.getStackInSlot(i);
            if (stack == null) continue;
            if (!ItemNBTHelpers.getBoolean(stack, IJukeboxUpgrade.PENDING_STOP_SYNC_TAG, false)) continue;
            IUpgradeWrapper wrapper2 = this.getUpgradeHandler()
                .getWrapperInSlot(i);
            if (wrapper2 instanceof ITickable tickable) {
                dirty |= tickable.tick(player);
            }
        }

        // Process removed jukebox upgrades that were playing
        processPendingJukeboxStops(player);

        return dirty;
    }

    public boolean tickNonTravelers(EntityPlayer player) {
        Map<Integer, ITickable> gathered = gatherCapabilityUpgrades(ITickable.class);

        boolean dirty = clearSleepingBagWhenTooFar(player);

        for (ITickable wrapper : gathered.values()) {
            if (wrapper instanceof ITravelersUpgrade) continue;
            dirty |= wrapper.tick(player);
        }

        // Process disabled jukebox upgrades that have a pending stop sync
        for (int i = 0; i < upgradeSlots; i++) {
            if (gathered.containsKey(i)) continue;
            ItemStack stack = upgradeHandler.getStackInSlot(i);
            if (stack == null) continue;
            if (!ItemNBTHelpers.getBoolean(stack, IJukeboxUpgrade.PENDING_STOP_SYNC_TAG, false)) continue;
            IUpgradeWrapper wrapper2 = this.getUpgradeHandler()
                .getWrapperInSlot(i);
            if (wrapper2 instanceof ITickable tickable && !(wrapper2 instanceof ITravelersUpgrade)) {
                dirty |= tickable.tick(player);
            }
        }

        // Process removed jukebox upgrades that were playing
        processPendingJukeboxStops(player);

        return dirty;
    }

    @Override
    public boolean tick(World world, BlockPos pos) {
        Map<Integer, ITickable> gathered = gatherCapabilityUpgrades(ITickable.class);

        boolean dirty = false;

        for (ITickable wrapper : gathered.values()) {
            dirty |= wrapper.tick(world, pos);
        }

        // Process disabled jukebox upgrades that have a pending stop sync
        for (int i = 0; i < upgradeSlots; i++) {
            if (gathered.containsKey(i)) continue;
            ItemStack stack = upgradeHandler.getStackInSlot(i);
            if (stack == null) continue;
            if (!ItemNBTHelpers.getBoolean(stack, IJukeboxUpgrade.PENDING_STOP_SYNC_TAG, false)) continue;
            IUpgradeWrapper wrapper2 = this.getUpgradeHandler()
                .getWrapperInSlot(i);
            if (wrapper2 instanceof ITickable tickable) {
                dirty |= tickable.tick(world, pos);
            }
        }

        // Process removed jukebox upgrades that were playing
        processPendingJukeboxStops(world, pos);

        return dirty;
    }

    public void processPendingJukeboxStops(EntityPlayer player) {
        if (pendingJukeboxStops.isEmpty()) return;
        if (!(player instanceof EntityPlayerMP playerMP)) return;
        float x = (float) player.posX;
        float y = (float) player.posY;
        float z = (float) player.posZ;
        int carrierEntityId = player.getEntityId();
        var targetPoint = new NetworkRegistry.TargetPoint(player.worldObj.provider.dimensionId, x, y, z, 64);
        for (int slot : pendingJukeboxStops) {
            var packet = new PacketJukeboxPlaybackState(uuid, slot, false, 0, 0, x, y, z, "", carrierEntityId);
            OKBackpack._instance.getPacketHandler()
                .sendToAllAround(packet, targetPoint);
        }
        pendingJukeboxStops.clear();
    }

    public void processPendingJukeboxStops(World world, BlockPos pos) {
        if (pendingJukeboxStops.isEmpty()) return;
        float x = pos.x + 0.5f;
        float y = pos.y + 0.5f;
        float z = pos.z + 0.5f;
        var targetPoint = new NetworkRegistry.TargetPoint(world.provider.dimensionId, x, y, z, 64);
        for (int slot : pendingJukeboxStops) {
            var packet = new PacketJukeboxPlaybackState(uuid, slot, false, 0, 0, x, y, z, "", -1);
            OKBackpack._instance.getPacketHandler()
                .sendToAllAround(packet, targetPoint);
        }
        pendingJukeboxStops.clear();
    }

    public void forceStopAllJukeboxes(World world, float x, float y, float z) {
        if (world.isRemote) return;
        var targetPoint = new NetworkRegistry.TargetPoint(world.provider.dimensionId, x, y, z, 64);
        for (int i = 0; i < upgradeSlots; i++) {
            ItemStack stack = upgradeHandler.getStackInSlot(i);
            if (stack == null) continue;
            if (!ItemNBTHelpers.getBoolean(stack, IJukeboxUpgrade.PLAYING_TAG, false)) continue;
            var packet = new PacketJukeboxPlaybackState(uuid, i, false, 0, 0, x, y, z, "", -1);
            OKBackpack._instance.getPacketHandler()
                .sendToAllAround(packet, targetPoint);
            IUpgradeWrapper wrapper = upgradeHandler.getWrapperInSlot(i);
            if (wrapper instanceof IJukeboxUpgrade jukebox) {
                jukebox.stop();
            }
        }
    }

    public void writeAdditionalInfo(World world, float x, float y, float z) {
        forceStopAllJukeboxes(world, x, y, z);
        writeToItem();
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        if (!backpackHandler.isVisualSlot(slot)) return false;
        Map<Integer, IFilterUpgrade> gathered = gatherCapabilityUpgrades(IFilterUpgrade.class);
        if (gathered.isEmpty()) return true;
        for (IFilterUpgrade mod : gathered.values()) {
            if (!mod.canInsert(slot, stack)) return false;
        }
        return true;
    }

    @Override
    public boolean canExtract(int slot, ItemStack stack) {
        if (!backpackHandler.isVisualSlot(slot)) return false;
        Map<Integer, IFilterUpgrade> gathered = gatherCapabilityUpgrades(IFilterUpgrade.class);
        if (gathered.isEmpty()) return true;
        for (IFilterUpgrade mod : gathered.values()) {
            if (!mod.canExtract(slot, stack)) return false;
        }
        return true;
    }

    public boolean canPickupItem(ItemStack stack) {
        Map<Integer, IPickupUpgrade> gathered = gatherCapabilityUpgrades(IPickupUpgrade.class);
        if (gathered.isEmpty()) return false;
        for (IPickupUpgrade upgrade : gathered.values()) {
            if (upgrade.canPickup(stack)) {
                return true;
            }
        }
        return false;
    }

    public Iterable<ItemStack> getVisChargeableStacks() {
        return collectVisChargeableStacks(-1);
    }

    public Iterable<ItemStack> getVisChargeableStacksExcluding(int excludedUpgradeSlot) {
        return collectVisChargeableStacks(excludedUpgradeSlot);
    }

    public Iterable<ItemStack> collectVisChargeableStacks(int excludedUpgradeSlot) {
        List<ItemStack> stacks = new ArrayList<>();
        for (VisChargeTargetEntry entry : getVisChargeTargetEntries()) {
            if (entry.slotIndex() == excludedUpgradeSlot) continue;

            for (ItemStack stack : entry.target()
                .getVisChargeableStacks()) {
                if (stack != null) {
                    stacks.add(stack);
                }
            }
        }
        return stacks;
    }

    public List<VisChargeTargetEntry> getVisChargeTargetEntries() {
        if (visChargeTargetsCache != null) {
            return visChargeTargetsCache;
        }

        List<VisChargeTargetEntry> entries = new ArrayList<>();
        for (int i = 0; i < upgradeSlots; i++) {
            ItemStack stack = upgradeHandler.getStackInSlot(i);
            if (stack == null) continue;

            IUpgradeWrapper wrapper = this.getUpgradeHandler()
                .getWrapperInSlot(i);
            if (wrapper == null || !UpgradeFeatureHelper.isUpgradeRuntimeEnabled(wrapper)) continue;
            if (wrapper instanceof IToggleable toggleable && !toggleable.isEnabled()) continue;
            if (wrapper instanceof IUpgradeVisChargeTarget target) {
                entries.add(new VisChargeTargetEntry(i, target));
            }
        }

        visChargeTargetsCache = entries;
        return visChargeTargetsCache;
    }

    public void invalidateVisChargeTargetCache() {
        visChargeTargetsCache = null;
    }

    @Override
    public void applyContainerEntity(World world, Entity selfEntity) {
        Map<Integer, IEntityApplicable> gathered = gatherCapabilityUpgrades(IEntityApplicable.class);
        if (gathered.isEmpty()) return;
        for (IEntityApplicable mod : gathered.values()) {
            mod.applyContainerEntity(world, selfEntity);
        }
    }

    @Override
    public boolean canPlayerAccess(UUID playerUUID) {
        if (!lockBackpack) return true;
        if (playerUUID == null || playerUuid == null || playerUuid.isEmpty()) return false;
        return playerUUID.equals(UUID.fromString(playerUuid));
    }

    @Override
    public NBTTagCompound getBackpackNBT() {
        if (backpack == null) {
            return null;
        }
        return backpack.getTagCompound();
    }

    private static String resolveUuid(@Nullable ItemStack backpack) {
        if (backpack != null) {
            NBTTagCompound existing = ItemNBTHelpers.getCompound(backpack, BACKPACK_NBT, false);
            if (existing != null && existing.hasKey(UUID_TAG, 8)) {
                String stored = existing.getString(UUID_TAG);
                if (!stored.isEmpty()) return stored;
            }
        }

        return UUID.randomUUID()
            .toString();
    }

    public ItemStack findStackByUUID(EntityPlayer player) {
        if (player == null || uuid == null || uuid.isEmpty()) return backpack;

        ItemStack found = BackpackEntityHelpers.findBackpackByUuid(player, uuid, type);
        return found != null ? found : backpack;
    }

    @Override
    public void writeToItem() {
        if (backpack == null) return;

        NBTTagCompound root = backpack.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            backpack.setTagCompound(root);
        }

        NBTTagCompound contents = serializeNBT();
        root.setTag(BACKPACK_NBT, contents);
        backpack.setTagCompound(root);
        persistedContents = (NBTTagCompound) contents.copy();
    }

    @Override
    public void readFromItem() {
        if (backpack == null) return;
        NBTTagCompound tag = ItemNBTHelpers.getNBT(backpack);
        NBTTagCompound contents = tag.hasKey(BACKPACK_NBT, 10) ? tag.getCompoundTag(BACKPACK_NBT) : null;
        if (contents != null) deserializeNBT(contents);
        persistedContents = contents == null ? null : (NBTTagCompound) contents.copy();
    }

    public boolean matchesPersistedContents(ItemStack stack) {
        if (backpack != stack) return false;
        NBTTagCompound root = stack.getTagCompound();
        NBTTagCompound contents = root != null && root.hasKey(BACKPACK_NBT, 10) ? root.getCompoundTag(BACKPACK_NBT)
            : null;
        // Compare the last loaded/saved state, not the live inventory: a lookup
        // during a pending save must preserve changes that have not been written yet.
        return persistedContents == null ? contents == null : persistedContents.equals(contents);
    }

    @Override
    public void writeToItem(EntityPlayer player) {
        this.backpack = findStackByUUID(player);
        writeToItem();
    }

    @Override
    public InventoryType getType() {
        return type;
    }

    @Override
    public void setType(InventoryType type) {
        this.type = type;
    }

    @Override
    public int getSlotIndex() {
        return slotIndex;
    }

    @Override
    public void setSlotIndex(int slotIndex) {
        this.slotIndex = slotIndex;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = new NBTTagCompound();

        if (backpackHandler.isSizeInconsistent(backpackSlots)) {
            backpackHandler.resize(backpackSlots);
        }
        if (getUpgradeHandler().isSizeInconsistent(upgradeSlots)) {
            getUpgradeHandler().resize(upgradeSlots);
        }

        tag.setInteger(BACKPACK_SLOTS, backpackSlots);
        tag.setInteger(UPGRADE_SLOTS, upgradeSlots);
        if (tier != null && tier.getId() != null) {
            tag.setString(TIER_TAG, tier.getId());
        }
        tag.setInteger(MAIN_COLOR, mainColor);
        tag.setInteger(ACCENT_COLOR, accentColor);

        tag.setTag(BACKPACK_INV, backpackHandler.serializeNBT());
        tag.setTag(UPGRADE_INV, upgradeHandler.serializeNBT());

        NBTTagCompound memoryTag = new NBTTagCompound();
        BackpackItemStackHelpers.saveAllSlotsExtended(memoryTag, backpackHandler.getMemorizedStacks());
        tag.setTag(MEMORY_STACK_ITEMS_TAG, memoryTag);

        List<Boolean> respectList = backpackHandler.getRespectNBTList();
        byte[] respectBytes = new byte[backpackSlots];
        for (int i = 0; i < backpackSlots; i++) {
            boolean val = i < respectList.size() && respectList.get(i);
            respectBytes[i] = (byte) (val ? 1 : 0);
        }
        tag.setByteArray(MEMORY_STACK_RESPECT_NBT_TAG, respectBytes);

        List<Boolean> locked = backpackHandler.getLockedSlotList();
        byte[] lockedBytes = new byte[backpackSlots];
        for (int i = 0; i < backpackSlots; i++) {
            boolean val = i < locked.size() && locked.get(i);
            lockedBytes[i] = (byte) (val ? 1 : 0);
        }
        tag.setByteArray(LOCKED_SLOTS_TAG, lockedBytes);

        tag.setByte(SORT_TYPE_TAG, (byte) sortType.ordinal());

        tag.setBoolean(LOCKED_BACKPACK_TAG, lockBackpack);

        tag.setBoolean(KEEP_TAB_TAG, keepTab);
        tag.setBoolean(SHIFT_CLICK_INTO_OPEN_TAB_TAG, shiftClickIntoOpenTab);
        tag.setBoolean(KEEP_SEARCH_PHRASE_TAG, keepSearchPhrase);
        tag.setString(SEARCH_PHRASE_TAG, searchPhrase == null ? "" : searchPhrase);
        tag.setBoolean(USE_PLAYER_SETTINGS_TAG, usePlayerSettings);
        tag.setInteger(NO_SORT_COLOR_INDEX_TAG, noSortColorIndex);
        tag.setInteger(TAB_INDEX_TAG, tabStartIndex);

        tag.setString(UUID_TAG, uuid);

        if (lockBackpack && playerUuid != null) {
            tag.setString(PLAYER_UUID_TAG, playerUuid);
        }

        if (hasCustomInventoryName() && this.customName != null) {
            tag.setString(CUSTOM_NAME_TAG, this.customName);
        }

        tag.setBoolean(SLEEPING_BAG_DEPLOYED_TAG, sleepingBagDeployed);
        tag.setInteger(SLEEPING_BAG_X, sleepingBagX);
        tag.setInteger(SLEEPING_BAG_Y, sleepingBagY);
        tag.setInteger(SLEEPING_BAG_Z, sleepingBagZ);

        NBTTagList presetsTag = new NBTTagList();
        for (SettingsPreset preset : settingsPresets) {
            presetsTag.appendTag(preset.serializeNBT());
        }
        tag.setTag(SETTINGS_PRESETS_TAG, presetsTag);

        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        if (tag == null) return;

        if (tag.hasKey(TIER_TAG, 8)) {
            String tierId = tag.getString(TIER_TAG);
            // The registry is only populated after the tiers are registered, so an unknown id is left alone
            // rather than being replaced by the default tier.
            if (TierRegistry.isRegistered(tierId)) {
                BackpackTier loadedTier = TierRegistry.getTier(tierId);
                if (loadedTier != null && loadedTier != this.tier) {
                    this.tier = loadedTier;
                    this.backpackSlots = Math.max(this.backpackSlots, loadedTier.getBackpackSlots());
                    this.upgradeSlots = Math.max(this.upgradeSlots, loadedTier.getUpgradeSlots());
                }
            }
        }

        if (tag.hasKey(BACKPACK_SLOTS, 3)) {
            int loadedSlots = tag.getInteger(BACKPACK_SLOTS);
            if (loadedSlots > this.backpackSlots) {
                this.backpackSlots = loadedSlots;
            }
        }

        if (tag.hasKey(UPGRADE_SLOTS, 3)) {
            int loadedUpgrades = tag.getInteger(UPGRADE_SLOTS);
            if (loadedUpgrades > this.upgradeSlots) {
                this.upgradeSlots = loadedUpgrades;
            }
        }

        if (tag.hasKey(MAIN_COLOR, 3)) this.mainColor = tag.getInteger(MAIN_COLOR);
        if (tag.hasKey(ACCENT_COLOR, 3)) this.accentColor = tag.getInteger(ACCENT_COLOR);

        if (tag.hasKey(BACKPACK_INV, 10)) {
            backpackHandler.deserializeNBT(tag.getCompoundTag(BACKPACK_INV));

            if (backpackHandler.isSizeInconsistent(this.backpackSlots)) {
                backpackHandler.resize(this.backpackSlots);
            }
            if (backpackHandler.getVisualSize() < this.backpackSlots) {
                backpackHandler.setVisualSize(this.backpackSlots);
            }

            BackpackItemStackHelpers
                .loadAllItemsExtended(tag.getCompoundTag(BACKPACK_INV), backpackHandler.getStacks());
        }

        if (tag.hasKey(MEMORY_STACK_ITEMS_TAG, 10)) {
            BackpackItemStackHelpers
                .loadAllItemsExtended(tag.getCompoundTag(MEMORY_STACK_ITEMS_TAG), backpackHandler.getMemorizedStacks());
        }

        if (tag.hasKey(MEMORY_STACK_RESPECT_NBT_TAG, 7)) {
            byte[] respectArr = tag.getByteArray(MEMORY_STACK_RESPECT_NBT_TAG);
            for (int i = 0; i < respectArr.length && i < this.backpackSlots; i++) {
                setMemoryStackRespectNBT(i, respectArr[i] != 0);
            }
        }

        if (tag.hasKey(LOCKED_SLOTS_TAG, 7)) {
            byte[] lockedArr = tag.getByteArray(LOCKED_SLOTS_TAG);
            for (int i = 0; i < lockedArr.length && i < this.backpackSlots; i++) {
                setSlotLocked(i, lockedArr[i] != 0);
            }
        }

        if (tag.hasKey(UPGRADE_INV, 10)) {
            upgradeHandler.deserializeNBT(tag.getCompoundTag(UPGRADE_INV));
            if (upgradeHandler.isSizeInconsistent(this.upgradeSlots)) {
                upgradeHandler.resize(this.upgradeSlots);
            }
            if (upgradeHandler.getVisualSize() < this.upgradeSlots) {
                upgradeHandler.setVisualSize(this.upgradeSlots);
            }
        }

        if (tag.hasKey(SORT_TYPE_TAG, 1)) {
            byte type = tag.getByte(SORT_TYPE_TAG);
            if (type >= 0 && type < SortType.values().length) {
                this.sortType = SortType.values()[type];
            }
        }

        if (tag.hasKey(LOCKED_BACKPACK_TAG, 1)) this.lockBackpack = tag.getBoolean(LOCKED_BACKPACK_TAG);
        if (tag.hasKey(KEEP_TAB_TAG, 1)) this.keepTab = tag.getBoolean(KEEP_TAB_TAG);
        if (tag.hasKey(SHIFT_CLICK_INTO_OPEN_TAB_TAG, 1))
            this.shiftClickIntoOpenTab = tag.getBoolean(SHIFT_CLICK_INTO_OPEN_TAB_TAG);
        if (tag.hasKey(KEEP_SEARCH_PHRASE_TAG, 1)) this.keepSearchPhrase = tag.getBoolean(KEEP_SEARCH_PHRASE_TAG);
        if (tag.hasKey(SEARCH_PHRASE_TAG, 8)) {
            this.searchPhrase = tag.getString(SEARCH_PHRASE_TAG);
        }
        if (tag.hasKey(USE_PLAYER_SETTINGS_TAG, 1)) {
            this.usePlayerSettings = tag.getBoolean(USE_PLAYER_SETTINGS_TAG);
        }
        if (tag.hasKey(NO_SORT_COLOR_INDEX_TAG, 3)) {
            this.noSortColorIndex = tag.getInteger(NO_SORT_COLOR_INDEX_TAG);
        }
        if (tag.hasKey(TAB_INDEX_TAG, 3)) this.tabStartIndex = tag.getInteger(TAB_INDEX_TAG);

        if (tag.hasKey(UUID_TAG, 8)) {
            String storedUuid = tag.getString(UUID_TAG);
            if (!storedUuid.isEmpty()) {
                this.uuid = storedUuid;
            }
        }

        if (tag.hasKey(PLAYER_UUID_TAG, 8)) {
            this.playerUuid = tag.getString(PLAYER_UUID_TAG);
        }

        if (tag.hasKey("display", 10)) {
            NBTTagCompound display = tag.getCompoundTag("display");
            if (display.hasKey("Name", 8)) this.customName = display.getString("Name");
        } else if (tag.hasKey(CUSTOM_NAME_TAG, 8)) {
            this.customName = tag.getString(CUSTOM_NAME_TAG);
        }

        if (tag.hasKey(SLEEPING_BAG_DEPLOYED_TAG, 1))
            this.sleepingBagDeployed = tag.getBoolean(SLEEPING_BAG_DEPLOYED_TAG);
        if (tag.hasKey(SLEEPING_BAG_X, 3)) this.sleepingBagX = tag.getInteger(SLEEPING_BAG_X);
        if (tag.hasKey(SLEEPING_BAG_Y, 3)) this.sleepingBagY = tag.getInteger(SLEEPING_BAG_Y);
        if (tag.hasKey(SLEEPING_BAG_Z, 3)) this.sleepingBagZ = tag.getInteger(SLEEPING_BAG_Z);

        settingsPresets.clear();
        if (tag.hasKey(SETTINGS_PRESETS_TAG, 9)) {
            NBTTagList presetsTag = tag.getTagList(SETTINGS_PRESETS_TAG, 10);
            for (int i = 0; i < presetsTag.tagCount(); i++) {
                settingsPresets.add(SettingsPreset.fromNBT(presetsTag.getCompoundTagAt(i), backpackSlots));
            }
        }
        ensureDefaultSettingsPreset();
    }

    @Override
    public <T> Map<Integer, T> gatherCapabilityUpgrades(Class<T> capabilityClass) {
        Map<Integer, T> result = new LinkedHashMap<>();

        for (int i = 0; i < upgradeSlots; i++) {
            ItemStack stack = upgradeHandler.getStackInSlot(i);
            if (stack == null) continue;

            IUpgradeWrapper wrapper = this.getUpgradeHandler()
                .getWrapperInSlot(i);
            if (wrapper == null) continue;
            if (!UpgradeFeatureHelper.isUpgradeRuntimeEnabled(wrapper)) continue;
            if (capabilityClass.isAssignableFrom(wrapper.getClass())) {
                result.put(i, capabilityClass.cast(wrapper));
            }
        }

        return result;
    }

    @Override
    public void setSortType(SortType sortType) {
        this.sortType = sortType;
    }

    @Override
    public SortType getSortType() {
        return sortType;
    }

    @Override
    public boolean isKeepTab() {
        return keepTab;
    }

    @Override
    public void setKeepTab(boolean keepTab) {
        this.keepTab = keepTab;
        if (!keepTab) setTabStartIndex(0);
    }

    @Override
    public int getTabStartIndex() {
        return tabStartIndex;
    }

    @Override
    public void setTabStartIndex(int index) {
        this.tabStartIndex = index;
    }

    @Override
    public boolean isShiftClickIntoOpenTab() {
        return shiftClickIntoOpenTab;
    }

    @Override
    public void setShiftClickIntoOpenTab(boolean shiftClickIntoOpenTab) {
        this.shiftClickIntoOpenTab = shiftClickIntoOpenTab;
    }

    @Override
    public boolean isKeepSearchPhrase() {
        return keepSearchPhrase;
    }

    @Override
    public void setKeepSearchPhrase(boolean keepSearchPhrase) {
        this.keepSearchPhrase = keepSearchPhrase;
    }

    @Override
    public boolean isUsePlayerSettings() {
        return usePlayerSettings;
    }

    @Override
    public void setUsePlayerSettings(boolean usePlayerSettings) {
        this.usePlayerSettings = usePlayerSettings;
    }

    @Override
    public String getSearchPhrase() {
        return searchPhrase == null ? "" : searchPhrase;
    }

    @Override
    public void setSearchPhrase(String searchPhrase) {
        this.searchPhrase = searchPhrase == null ? "" : searchPhrase;
    }

    @Override
    public int getNoSortColorIndex() {
        return noSortColorIndex;
    }

    @Override
    public void setNoSortColorIndex(int noSortColorIndex) {
        this.noSortColorIndex = Math.floorMod(noSortColorIndex, 16);
    }

    @Override
    public int getSettingsPresetCount() {
        return settingsPresets.size();
    }

    @Override
    public String getSettingsPresetName(int index) {
        if (index < 0 || index >= settingsPresets.size()) {
            return "";
        }
        return settingsPresets.get(index).name;
    }

    @Override
    public void saveSettingsPreset(int index, String name) {
        ensurePresetIndex(index);
        settingsPresets.set(
            index,
            new SettingsPreset(name == null ? "" : name.trim(), BackpackSettingsTemplate.fromWrapper(this)));
        markDirty();
    }

    @Override
    public int addSettingsPreset(String name, BackpackSettingsTemplate template) {
        settingsPresets.add(
            new SettingsPreset(
                name == null ? "" : name.trim(),
                template == null ? new BackpackSettingsTemplate(backpackSlots) : template));
        markDirty();
        return settingsPresets.size() - 1;
    }

    @Override
    public boolean loadSettingsPreset(int index) {
        if (index < 0 || index >= settingsPresets.size()) {
            return false;
        }

        settingsPresets.get(index).template.applyTo(this);
        markDirty();
        return true;
    }

    @Override
    public int deleteSettingsPreset(int index) {
        if (index < 0 || index >= settingsPresets.size()) {
            return 0;
        }

        settingsPresets.remove(index);
        ensureDefaultSettingsPreset();
        markDirty();
        return Math.min(index, settingsPresets.size() - 1);
    }

    private void ensurePresetIndex(int index) {
        while (settingsPresets.size() <= index) {
            settingsPresets.add(new SettingsPreset("", new BackpackSettingsTemplate(backpackSlots)));
        }
    }

    private void ensureDefaultSettingsPreset() {
        if (settingsPresets.isEmpty()) {
            settingsPresets.add(new SettingsPreset("", new BackpackSettingsTemplate(backpackSlots)));
        }
    }

    @Override
    public boolean isLockStorage() {
        return lockBackpack;
    }

    @Override
    public void setLockStorage(boolean lockStorage) {
        this.lockBackpack = lockStorage;
    }

    @Override
    public String getPlayerUUID() {
        return playerUuid;
    }

    @Override
    public void setPlayerUUID(String playerUUID) {
        this.playerUuid = playerUUID;
    }

    @Override
    public boolean deploySleepingBag(EntityPlayer player, World world, int meta, int cX, int cY, int cZ) {
        if (world.isRemote) return false;

        if (sleepingBagDeployed) removeSleepingBag(world);

        sleepingBagDeployed = BlockSleepingBag.spawnSleepingBag(player, world, meta, cX, cY, cZ);
        if (sleepingBagDeployed) {
            sleepingBagX = cX;
            sleepingBagY = cY;
            sleepingBagZ = cZ;
            writeToItem();
        }
        return sleepingBagDeployed;
    }

    @Override
    public void removeSleepingBag(World world) {
        if (this.sleepingBagDeployed) {
            destroySleepingBagIfLoaded(world);
        }
        this.sleepingBagDeployed = false;
        writeToItem();
    }

    private boolean clearSleepingBagWhenTooFar(EntityPlayer player) {
        if (!sleepingBagDeployed) return false;
        if (!shouldCheckSleepingBagDistance(player)) return false;
        if (player.getDistanceSq(sleepingBagX + 0.5D, sleepingBagY + 0.5D, sleepingBagZ + 0.5D)
            <= MAX_SLEEPING_BAG_DISTANCE_SQ) {
            return false;
        }
        removeSleepingBag(player.worldObj);
        return true;
    }

    private boolean shouldCheckSleepingBagDistance(EntityPlayer player) {
        int checkOffset = slotIndex >= 0 ? slotIndex : 0;
        return (player.ticksExisted + checkOffset) % SLEEPING_BAG_DISTANCE_CHECK_INTERVAL == 0;
    }

    private void destroySleepingBagIfLoaded(World world) {
        if (!world.blockExists(sleepingBagX, sleepingBagY, sleepingBagZ)) return;
        if (world.getBlock(sleepingBagX, sleepingBagY, sleepingBagZ)
            == BlockSleepingBagConfig._instance.getInstance()) {
            world.func_147480_a(sleepingBagX, sleepingBagY, sleepingBagZ, false);
        }
    }

    @Override
    public boolean isDirty() {
        return isDirty;
    }

    @Override
    public void markDirty() {
        this.isDirty = true;
        invalidateVisChargeTargetCache();
        if (onInventoryHandlerRefresh != null) {
            onInventoryHandlerRefresh.run();
        }
    }

    @Override
    public void markClean() {
        this.isDirty = false;
    }

    @Override
    public void setInventorySlotChangeHandler(Runnable contentsChangeHandler) {
        this.onInventoryHandlerRefresh = contentsChangeHandler;
    }

    @Override
    public int getAccentColor() {
        return accentColor;
    }

    @Override
    public int getMainColor() {
        return mainColor;
    }

    @Override
    public void setColors(int mainColor, int accentColor) {
        this.mainColor = mainColor;
        this.accentColor = accentColor;
    }

    @Override
    public IBackpackWrapper setBackpackStack(ItemStack backpackStack) {
        this.backpack = backpackStack;
        return this;
    }

    @Override
    public ItemStack getBackpack() {
        return backpack;
    }

    @Desugar
    public record VisChargeTargetEntry(int slotIndex, IUpgradeVisChargeTarget target) {}

    @Desugar
    public record SettingsPreset(String name, BackpackSettingsTemplate template) {

        private static final String NAME_TAG = "Name";
        private static final String TEMPLATE_TAG = "Template";

        public SettingsPreset(String name, BackpackSettingsTemplate template) {
            this.name = name == null ? "" : name;
            this.template = template;
        }

        public NBTTagCompound serializeNBT() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString(NAME_TAG, name);
            tag.setTag(TEMPLATE_TAG, template.serializeNBT());
            return tag;
        }

        public static SettingsPreset fromNBT(NBTTagCompound tag, int slotCount) {
            String name = tag.hasKey(NAME_TAG, 8) ? tag.getString(NAME_TAG) : "";
            BackpackSettingsTemplate template = BackpackSettingsTemplate
                .fromNBT(tag.getCompoundTag(TEMPLATE_TAG), slotCount);
            return new SettingsPreset(name, template);
        }
    }

    public boolean hasCustomInventoryName() {
        return this.customName != null && !this.customName.isEmpty();
    }

    @Override
    public String getInventoryName() {
        if (hasCustomInventoryName()) {
            return this.customName;
        }

        String tierName = getTierInventoryName();
        if (tierName != null) {
            return tierName;
        }

        return LangHelpers.localize("container.inventory");
    }

    public String getTierInventoryName() {
        if (tier == null) return null;

        return TierRegistry.getDisplayName(tier);
    }
}
