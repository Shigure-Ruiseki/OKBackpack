package ruiseki.okbackpack.common.item.stack;

import java.util.function.Consumer;

import net.minecraft.item.ItemStack;

import ruiseki.okbackpack.api.IStorageWrapper;
import ruiseki.okbackpack.api.upgrade.UpgradeSlotChangeResult;
import ruiseki.okbackpack.api.wrapper.IInfinityUpgrade;
import ruiseki.okbackpack.api.wrapper.IStackSizeUpgrade;
import ruiseki.okbackpack.common.item.UpgradeWrapperBase;
import ruiseki.okbackpack.common.item.infinity.ItemInfinityUpgrade;
import ruiseki.okbackpack.common.item.infinity.ItemSurvivalInfinityUpgrade;

public class StackUpgradeWrapper extends UpgradeWrapperBase implements IStackSizeUpgrade {

    public StackUpgradeWrapper(ItemStack upgrade, IStorageWrapper storage, Consumer<ItemStack> upgradeConsumer) {
        super(upgrade, storage, upgradeConsumer);
    }

    @Override
    public boolean canAddUpgrade(int slot, ItemStack stack) {
        return true;
    }

    @Override
    public boolean canRemoveUpgrade(int slotIndex) {
        return getRemoveUpgradeResult(slotIndex).isSuccessful();
    }

    @Override
    public UpgradeSlotChangeResult getRemoveUpgradeResult(int slotIndex) {
        if (!storage.gatherCapabilityUpgrades(IInfinityUpgrade.class)
            .isEmpty()) {
            return UpgradeSlotChangeResult.success();
        }

        double totalMultiplier = StackSizeCalculator
            .calculateMultiplierExcluding(storage.gatherCapabilityUpgrades(IStackSizeUpgrade.class), slotIndex);
        return ItemStackUpgrade.checkCapacityConflictForMultiplier(storage, totalMultiplier, slotIndex);
    }

    @Override
    public boolean canReplaceUpgrade(int slotIndex, ItemStack replacement) {
        return getReplaceUpgradeResult(slotIndex, replacement).isSuccessful();
    }

    @Override
    public UpgradeSlotChangeResult getReplaceUpgradeResult(int slotIndex, ItemStack replacement) {
        if (replacement == null) {
            return getRemoveUpgradeResult(slotIndex);
        }

        if (!storage.gatherCapabilityUpgrades(IInfinityUpgrade.class)
            .isEmpty() || replacement.getItem() instanceof ItemInfinityUpgrade
            || replacement.getItem() instanceof ItemSurvivalInfinityUpgrade) {
            return UpgradeSlotChangeResult.success();
        }

        double extraUpgradeMultiplier = 1.0;
        double extraDowngradeDivisor = 1.0;
        if (replacement.getItem() instanceof ItemStackUpgrade) {
            if (ItemStackUpgrade.isDowngrade(replacement)) {
                extraDowngradeDivisor = ItemStackUpgrade.divisor(replacement);
            } else {
                extraUpgradeMultiplier = ItemStackUpgrade.multiplier(replacement);
            }
        }

        double totalMultiplier = StackSizeCalculator.calculateMultiplierWithExtra(
            storage.gatherCapabilityUpgrades(IStackSizeUpgrade.class),
            slotIndex,
            extraUpgradeMultiplier,
            extraDowngradeDivisor);
        return ItemStackUpgrade.checkCapacityConflictForMultiplier(storage, totalMultiplier, slotIndex);
    }

    @Override
    public double getMultiplier() {
        return ItemStackUpgrade.multiplier(upgrade);
    }

    @Override
    public boolean isDowngrade() {
        return ItemStackUpgrade.isDowngrade(upgrade);
    }

    @Override
    public double getDivisor() {
        return isDowngrade() ? ItemStackUpgrade.divisor(upgrade) : 1.0;
    }
}
