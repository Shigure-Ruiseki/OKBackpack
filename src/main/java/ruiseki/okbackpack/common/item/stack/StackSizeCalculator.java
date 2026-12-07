package ruiseki.okbackpack.common.item.stack;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ruiseki.okbackpack.Reference;
import ruiseki.okbackpack.api.wrapper.IStackSizeUpgrade;

public final class StackSizeCalculator {

    private static final Logger LOGGER = LogManager.getLogger(Reference.MOD_ID);
    private static final double INTEGER_SNAP_REL_TOLERANCE = 1e-12;

    private StackSizeCalculator() {}

    public static double calculateMultiplier(Collection<IStackSizeUpgrade> upgrades) {
        if (upgrades == null || upgrades.isEmpty()) {
            return 1.0;
        }

        double upgradeProduct = 1.0;
        double downgradeDivisorProduct = 1.0;

        for (IStackSizeUpgrade upgrade : upgrades) {
            if (upgrade == null) continue;
            if (upgrade.isDowngrade()) {
                double divisor = upgrade.getDivisor();
                if (!isValidPositiveFactor(divisor)) {
                    LOGGER.warn("Ignoring invalid stack downgrade divisor: {}", divisor);
                    continue;
                }
                downgradeDivisorProduct *= divisor;
            } else {
                double multiplier = upgrade.getMultiplier();
                if (!isValidPositiveFactor(multiplier)) {
                    LOGGER.warn("Ignoring invalid stack upgrade multiplier: {}", multiplier);
                    continue;
                }
                upgradeProduct *= multiplier;
            }
        }

        return resolveFinalMultiplier(upgradeProduct, downgradeDivisorProduct);
    }

    public static double calculateMultiplierExcluding(Map<Integer, IStackSizeUpgrade> upgrades, int excludedSlot) {
        return calculateMultiplierWithExtra(upgrades, excludedSlot, 1.0, 1.0);
    }

    public static double calculateMultiplierWithExtra(Map<Integer, IStackSizeUpgrade> upgrades, int excludedSlot,
        double extraUpgradeMultiplier, double extraDowngradeDivisor) {
        double upgradeProduct = 1.0;
        double downgradeDivisorProduct = 1.0;

        if (upgrades != null) {
            for (Map.Entry<Integer, IStackSizeUpgrade> entry : upgrades.entrySet()) {
                if (entry.getKey() == excludedSlot) continue;
                IStackSizeUpgrade upgrade = entry.getValue();
                if (upgrade == null) continue;

                if (upgrade.isDowngrade()) {
                    double divisor = upgrade.getDivisor();
                    if (!isValidPositiveFactor(divisor)) {
                        LOGGER.warn("Ignoring invalid stack downgrade divisor: {}", divisor);
                        continue;
                    }
                    downgradeDivisorProduct *= divisor;
                } else {
                    double multiplier = upgrade.getMultiplier();
                    if (!isValidPositiveFactor(multiplier)) {
                        LOGGER.warn("Ignoring invalid stack upgrade multiplier: {}", multiplier);
                        continue;
                    }
                    upgradeProduct *= multiplier;
                }
            }
        }

        if (extraUpgradeMultiplier != 1.0) {
            if (isValidPositiveFactor(extraUpgradeMultiplier)) {
                upgradeProduct *= extraUpgradeMultiplier;
            } else {
                LOGGER.warn("Ignoring invalid extra stack upgrade multiplier: {}", extraUpgradeMultiplier);
            }
        }

        if (extraDowngradeDivisor != 1.0) {
            if (isValidPositiveFactor(extraDowngradeDivisor)) {
                downgradeDivisorProduct *= extraDowngradeDivisor;
            } else {
                LOGGER.warn("Ignoring invalid extra stack downgrade divisor: {}", extraDowngradeDivisor);
            }
        }

        return resolveFinalMultiplier(upgradeProduct, downgradeDivisorProduct);
    }

    public static int calculateStackLimit(int baseStackSize, double multiplier) {
        if (baseStackSize <= 0) {
            return 0;
        }
        if (Double.isInfinite(multiplier) && multiplier > 0) {
            return Integer.MAX_VALUE;
        }
        if (!isValidPositiveFactor(multiplier)) {
            LOGGER.warn("Invalid stack multiplier {} in calculateStackLimit, falling back to 1.0", multiplier);
            return baseStackSize;
        }
        if (multiplier >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }

        double raw = snapNearInteger(baseStackSize * multiplier);
        if (!Double.isFinite(raw) || raw >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.max(1L, (long) Math.floor(raw));
    }

    public static int scaleCapacity(long baseCapacity, double multiplier, int minCapacity) {
        return scaleRatioCapacity(baseCapacity, 1L, multiplier, minCapacity);
    }

    public static int scaleRatioCapacity(long numerator, long denominator, double multiplier, int minCapacity) {
        int safeMin = Math.max(0, minCapacity);
        if (numerator <= 0 || denominator <= 0) {
            return safeMin;
        }
        if (Double.isInfinite(multiplier) && multiplier > 0) {
            return Integer.MAX_VALUE;
        }
        if (!isValidPositiveFactor(multiplier)) {
            LOGGER.warn("Invalid stack multiplier {} in scaleCapacity, falling back to 1.0", multiplier);
            long fallback = numerator / denominator;
            return (int) Math.min(Integer.MAX_VALUE, Math.max(safeMin, fallback));
        }
        if (multiplier >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }

        double scaled = snapNearInteger(((double) numerator * multiplier) / denominator);
        if (!Double.isFinite(scaled) || scaled >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.max(safeMin, (long) scaled);
    }

    public static String formatMultiplier(double value) {
        if (!Double.isFinite(value) || value >= Integer.MAX_VALUE) {
            return "\u221E";
        }
        double snapped = snapNearInteger(value);
        if (snapped >= Long.MIN_VALUE && snapped <= Long.MAX_VALUE && snapped == Math.rint(snapped)) {
            return String.valueOf((long) snapped);
        }
        return BigDecimal.valueOf(snapped)
            .stripTrailingZeros()
            .toPlainString();
    }

    private static double snapNearInteger(double value) {
        if (!Double.isFinite(value)) {
            return value;
        }
        double nearest = Math.rint(value);
        double tolerance = Math.abs(nearest) * INTEGER_SNAP_REL_TOLERANCE;
        if (Math.abs(value - nearest) <= tolerance) {
            return nearest;
        }
        return value;
    }

    private static double resolveFinalMultiplier(double upgradeProduct, double downgradeDivisorProduct) {
        if (!Double.isFinite(upgradeProduct)) {
            if (Double.isFinite(downgradeDivisorProduct)) {
                return Integer.MAX_VALUE;
            }
            LOGGER.warn("Both stack upgrade product and downgrade divisor overflowed, falling back to 1.0");
            return 1.0;
        }
        if (!Double.isFinite(downgradeDivisorProduct)) {
            return Double.MIN_VALUE;
        }

        double total = snapNearInteger(upgradeProduct / downgradeDivisorProduct);
        if (!Double.isFinite(total)) {
            if (total > 0) {
                return Integer.MAX_VALUE;
            }
            LOGGER.warn(
                "Computed non-finite stack multiplier ({} / {}), falling back to 1.0",
                upgradeProduct,
                downgradeDivisorProduct);
            return 1.0;
        }
        if (total >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        if (total == 0.0) {
            return Double.MIN_VALUE;
        }
        if (total < 0) {
            LOGGER.warn(
                "Computed negative stack multiplier ({} / {}), falling back to 1.0",
                upgradeProduct,
                downgradeDivisorProduct);
            return 1.0;
        }
        return total;
    }

    private static boolean isValidPositiveFactor(double value) {
        return Double.isFinite(value) && value > 0;
    }
}
