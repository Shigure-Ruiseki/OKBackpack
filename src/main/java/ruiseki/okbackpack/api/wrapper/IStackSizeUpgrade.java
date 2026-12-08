package ruiseki.okbackpack.api.wrapper;

/**
 * Capability interface for upgrades that multiply or divide per-slot stack size limits.
 * Multiple active stack upgrades combine multiplicatively.
 * <p>
 * Implementations must be side-effect-free on query methods ({@link #getMultiplier()},
 * {@link #isDowngrade()}, {@link #getDivisor()}) and safe to call from both server and client
 * threads when reading immutable or NBT-backed upgrade attributes.
 */
public interface IStackSizeUpgrade extends ISlotModifiable {

    /**
     * Returns the stack size multiplier contributed by this upgrade.
     * For downgrades, this is the reciprocal fraction (for example, {@code 1.0 / 8.0}).
     * Must return a finite positive number; non-positive or non-finite values are ignored with a warning.
     */
    double getMultiplier();

    /**
     * Returns whether this upgrade reduces stack limits instead of increasing them.
     */
    default boolean isDowngrade() {
        return false;
    }

    /**
     * Returns the divisor contributed by a downgrade upgrade.
     * Implementations with exact integer divisors should override this to avoid floating-point drift.
     * Non-downgrade upgrades return {@code 1.0}; non-positive or non-finite values are ignored with a warning.
     */
    default double getDivisor() {
        if (!isDowngrade()) {
            return 1.0;
        }
        double multiplier = getMultiplier();
        return Double.isFinite(multiplier) && multiplier > 0 ? 1.0 / multiplier : 1.0;
    }

}
