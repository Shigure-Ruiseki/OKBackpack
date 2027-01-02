package ruiseki.okbackpack.common.block.property;

import static ruiseki.okbackpack.common.init.TierRegistries.LEATHER;

import java.lang.reflect.Type;

import net.minecraft.item.ItemStack;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.gtnewhorizon.gtnhlib.blockstate.core.BlockProperty;
import com.gtnewhorizon.gtnhlib.blockstate.core.BlockPropertyTrait;
import com.gtnewhorizon.gtnhlib.blockstate.core.InvalidPropertyTextException;

import ruiseki.okbackpack.api.tier.TierRegistry;
import ruiseki.okbackpack.common.block.BlockBackpack;

public interface TierProperty extends BlockProperty<String> {

    @Override
    default String getName() {
        return "tier";
    }

    @Override
    default Type getType() {
        return String.class;
    }

    @Override
    default boolean hasTrait(BlockPropertyTrait trait) {
        return trait == BlockPropertyTrait.SupportsWorld || trait == BlockPropertyTrait.SupportsStacks;
    }

    @Override
    default JsonElement serialize(String value) {
        return new JsonPrimitive(stringify(value));
    }

    @Override
    default String deserialize(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive()
            .isString() ? parse(element.getAsString()) : LEATHER;
    }

    @Override
    default String stringify(String value) {
        return value == null ? LEATHER : value.toLowerCase();
    }

    @Override
    default String parse(String text) throws InvalidPropertyTextException {
        if (text == null || text.isEmpty()) {
            throw new InvalidPropertyTextException("Empty tier id");
        }

        String id = text.toLowerCase();
        if (!TierRegistry.isRegistered(id)) {
            throw new InvalidPropertyTextException("Unknown backpack tier: " + text);
        }
        return id;
    }

    static TierProperty tier(String defaultValue, WorldGetter<String> getter, WorldSetter<String> setter) {
        return new TierProperty() {

            @Override
            public String getValue(ItemStack stack) {
                return stack.getItem() instanceof BlockBackpack.ItemBackpack backpack ? backpack.getTierId()
                    : defaultValue;
            }

            @Override
            public String getValue(IBlockAccess world, int x, int y, int z) {
                String value = getter.get(world, x, y, z);
                return value != null ? value : defaultValue;
            }

            @Override
            public void setValue(World world, int x, int y, int z, String value) {
                setter.accept(world, x, y, z, value);
            }
        };
    }

    @FunctionalInterface
    interface WorldGetter<T> {

        T get(IBlockAccess world, int x, int y, int z);
    }

    @FunctionalInterface
    interface WorldSetter<T> {

        void accept(World world, int x, int y, int z, T value);
    }
}
