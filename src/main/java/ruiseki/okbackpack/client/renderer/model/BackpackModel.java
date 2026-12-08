package ruiseki.okbackpack.client.renderer.model;

import static ruiseki.okbackpack.common.init.TierRegistries.LEATHER;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import org.apache.logging.log4j.Level;

import com.gtnewhorizon.gtnhlib.client.model.BakedModelQuadContext;
import com.gtnewhorizon.gtnhlib.client.model.JSONVariant;
import com.gtnewhorizon.gtnhlib.client.model.baked.BakedModel;
import com.gtnewhorizon.gtnhlib.client.model.loading.ModelDeserializer.Position;
import com.gtnewhorizon.gtnhlib.client.model.loading.ModelDeserializer.Position.ModelDisplay;
import com.gtnewhorizon.gtnhlib.client.model.loading.ModelRegistry;
import com.gtnewhorizon.gtnhlib.client.model.loading.ResourceLoc;
import com.gtnewhorizon.gtnhlib.client.model.unbaked.JSONModel;
import com.gtnewhorizon.gtnhlib.client.renderer.cel.model.quad.ModelQuadView;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import ruiseki.okbackpack.OKBackpack;
import ruiseki.okbackpack.Reference;
import ruiseki.okbackpack.api.BackpackPart;
import ruiseki.okbackpack.api.tier.BackpackTier;
import ruiseki.okbackpack.api.tier.TierRegistry;
import ruiseki.okbackpack.api.IStorageWrapper;
import ruiseki.okbackpack.common.item.battery.BatteryUpgradeWrapper;
import ruiseki.okbackpack.common.item.battery.ItemBatteryUpgrade;
import ruiseki.okbackpack.common.block.BlockBackpack;
import ruiseki.okbackpack.common.block.TEBackpack;
import ruiseki.okbackpack.mixins.early.gtnhlib.JSONModelAccessor;
import ruiseki.okcore.datastructure.ThreadsafeCache;

public class BackpackModel implements BakedModel {

    private static final ResourceLoc.ModelLoc MODEL_BASE = new ResourceLoc.ModelLoc(
        Reference.MOD_ID,
        "block/part/backpack_base");
    private static final ResourceLoc.ModelLoc MODEL_FRONT = new ResourceLoc.ModelLoc(
        Reference.MOD_ID,
        "block/part/backpack_front_pouch");
    private static final ResourceLoc.ModelLoc MODEL_LEFT = new ResourceLoc.ModelLoc(
        Reference.MOD_ID,
        "block/part/backpack_left_pouch");
    private static final ResourceLoc.ModelLoc MODEL_RIGHT = new ResourceLoc.ModelLoc(
        Reference.MOD_ID,
        "block/part/backpack_right_pouch");

    private static final ResourceLoc.ModelLoc MODEL_BATTERY_BASE = new ResourceLoc.ModelLoc(
        Reference.MOD_ID, "block/part/battery/backpack_battery");
    private static final ResourceLoc.ModelLoc MODEL_CHARGE_25 = new ResourceLoc.ModelLoc(
        Reference.MOD_ID, "block/part/battery/backpack_battery_charge_25");
    private static final ResourceLoc.ModelLoc MODEL_CHARGE_50 = new ResourceLoc.ModelLoc(
        Reference.MOD_ID, "block/part/battery/backpack_battery_charge_50");
    private static final ResourceLoc.ModelLoc MODEL_CHARGE_75 = new ResourceLoc.ModelLoc(
        Reference.MOD_ID, "block/part/battery/backpack_battery_charge_75");
    private static final ResourceLoc.ModelLoc MODEL_CHARGE_100 = new ResourceLoc.ModelLoc(
        Reference.MOD_ID, "block/part/battery/backpack_battery_charge_100");

    private record CacheKey(ResourceLoc.ModelLoc modelLoc, String tierId) {}

    private static final ThreadsafeCache<CacheKey, JSONModel> JSON_CACHE = new ThreadsafeCache<>(
        128,
        key -> loadAndPrepareJSON((CacheKey) key),
        false);

    public BackpackModel() {}

    @Override
    public List<ModelQuadView> getQuads(BakedModelQuadContext context) {
        List<ModelQuadView> combinedQuads = new ArrayList<>();

        List<JSONVariant> variantsToRender = new ArrayList<>();

        ForgeDirection facing = ForgeDirection.SOUTH;
        BackpackTier tier = TierRegistry.getTier(LEATHER);
        if (context.getBlockState() != null) {
            facing = context.getBlockState()
                .getPropertyValue(BlockBackpack.DIRECTION_PROPERTY);
            // The block state carries the tier id, which is resolved here so the lookup happens after the tiers
            // have been registered.
            tier = TierRegistry.getTier(
                context.getBlockState()
                    .getPropertyValue(BlockBackpack.TIER_PROPERTY));
        }

        Map<BackpackPart, List<ResourceLoc.ModelLoc>> upgradePartModels = getUpgradePartModels(context);


        renderOrOverridePart(variantsToRender, BackpackPart.BASE, MODEL_BASE, facing, upgradePartModels);
        renderOrOverridePart(variantsToRender, BackpackPart.FRONT_POUCH, MODEL_FRONT, facing, upgradePartModels);
        renderOrOverridePart(variantsToRender, BackpackPart.LEFT_POUCH, MODEL_LEFT, facing, upgradePartModels);
        renderOrOverridePart(variantsToRender, BackpackPart.RIGHT_POUCH, MODEL_RIGHT, facing, upgradePartModels);

        for (JSONVariant variant : variantsToRender) {
            if (variant != null && variant.model() != null) {
                addPartQuads(combinedQuads, variant, context, tier);
            }
        }

        return combinedQuads;
    }

    private void renderOrOverridePart(List<JSONVariant> variantsToRender, BackpackPart part,
        ResourceLoc.ModelLoc defaultModel, ForgeDirection facing,
        Map<BackpackPart, List<ResourceLoc.ModelLoc>> upgradePartModels) {
        if (upgradePartModels.containsKey(part)) {
            List<ResourceLoc.ModelLoc> upgradeModels = upgradePartModels.get(part);
            for (ResourceLoc.ModelLoc modelLoc : upgradeModels) {
                variantsToRender.add(createVariantForPart(modelLoc, facing));
            }
        } else {
            variantsToRender.add(createVariantForPart(defaultModel, facing));
        }
    }

    private static JSONModel loadAndPrepareJSON(CacheKey key) {
        var baseJson = ModelRegistry.getJSONModel(key.modelLoc());
        if (baseJson == null) return null;

        JSONModelAccessor accessor = (JSONModelAccessor) baseJson;

        var modifiableTextures = new Object2ObjectOpenHashMap<>(baseJson.getTextures());
        modifiableTextures.put(
            "#clips",
            TierRegistry.getTier(key.tierId())
                .getClipTexturePath()
                .toString());

        return new JSONModel(
            accessor.getParentId(),
            accessor.isUseAO(),
            accessor.getRenderType(),
            accessor.getDisplay(),
            modifiableTextures,
            accessor.getElements());
    }

    private void addPartQuads(List<ModelQuadView> targetList, JSONVariant variant, BakedModelQuadContext ctx,
        BackpackTier tier) {
        try {
            JSONModel modelToBake = JSON_CACHE.get(new CacheKey(variant.model(), tier.getId()));
            if (modelToBake == null) return;

            BakedModel bakedPart = modelToBake.bake(variant);
            if (bakedPart == null) return;

            List<ModelQuadView> partQuads = bakedPart.getQuads(ctx);
            if (partQuads != null) {
                targetList.addAll(partQuads);
            }
        } catch (Exception e) {
            OKBackpack.okLog(Level.ERROR, "Failed to render: " + variant.model(), e);
        }
    }

    private JSONVariant createVariantForPart(ResourceLoc.ModelLoc modelLoc, ForgeDirection facing) {
        int angleY = switch (facing) {
            case SOUTH -> 0;
            case EAST -> 270;
            case NORTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
        return new JSONVariant(modelLoc, 0, angleY, false);
    }

    @Override
    public ModelDisplay getDisplay(Position pos, BakedModelQuadContext context) {
        JSONModel model = ModelRegistry.getJSONModel(MODEL_BASE);

        if (model != null) {
            return model.bake(createVariantForPart(MODEL_BASE, ForgeDirection.SOUTH))
                .getDisplay(pos, context);
        }
        return ModelDisplay.DEFAULT;
    }

    @Override
    public IIcon getParticle(BakedModelQuadContext context) {
        JSONModel model = ModelRegistry.getJSONModel(MODEL_BASE);

        if (model != null) {
            IIcon partical = model.bake(createVariantForPart(MODEL_BASE, ForgeDirection.SOUTH))
                .getParticle(context);
            return partical;
        }
        return null;
    }

    private Map<BackpackPart, List<ResourceLoc.ModelLoc>> getUpgradePartModels(BakedModelQuadContext context) {
        ItemStack batteryStack = getBatteryUpgradeStack(context);
        if (batteryStack == null) return Map.of();

        int energyStored = BatteryUpgradeWrapper.getEnergyStoredStatic(batteryStack);
        int backpackSlots = getBackpackSlotCount(context);
        int maxEnergy = BatteryUpgradeWrapper.calculateMaxEnergy(backpackSlots, 1.0D);
        float chargeRatio = maxEnergy > 0 ? (float) energyStored / maxEnergy : 0.0F;

        ResourceLoc.ModelLoc chargeModel;
        if (chargeRatio >= 0.95F) chargeModel = MODEL_CHARGE_100;
        else if (chargeRatio >= 0.70F) chargeModel = MODEL_CHARGE_75;
        else if (chargeRatio >= 0.45F) chargeModel = MODEL_CHARGE_50;
        else if (chargeRatio >= 0.15F) chargeModel = MODEL_CHARGE_25;
        else chargeModel = null;

        List<ResourceLoc.ModelLoc> models = new ArrayList<>();
        models.add(MODEL_BATTERY_BASE);
        if (chargeModel != null) models.add(chargeModel);

        Map<BackpackPart, List<ResourceLoc.ModelLoc>> result = new EnumMap<>(BackpackPart.class);
        result.put(BackpackPart.FRONT_POUCH, models);
        return result;
    }

    private ItemStack getBatteryUpgradeStack(BakedModelQuadContext context) {
        if (context instanceof BakedModelQuadContext.World worldContext) {
            IBlockAccess world = worldContext.getWorld();
            if (world == null) return null;
            TileEntity tile = world.getTileEntity(worldContext.getX(), worldContext.getY(), worldContext.getZ());
            if (tile instanceof TEBackpack backpack) {
                var upgrades = backpack.getUpgradeHandler();
                for (int i = 0; i < upgrades.getSlots(); i++) {
                    ItemStack stack = upgrades.getStackInSlot(i);
                    if (stack != null && stack.getItem() instanceof ItemBatteryUpgrade) return stack;
                }
            }
        } else if (context instanceof BakedModelQuadContext.Item itemContext) {
            ItemStack backpackStack = itemContext.getItemStack();
            NBTTagCompound root = backpackStack == null ? null : backpackStack.getTagCompound();
            if (root == null || !root.hasKey(IStorageWrapper.BACKPACK_NBT, 10)) return null;

            NBTTagCompound backpackTag = root.getCompoundTag(IStorageWrapper.BACKPACK_NBT);
            if (!backpackTag.hasKey(IStorageWrapper.UPGRADE_INV, 10)) return null;

            NBTTagList items = backpackTag.getCompoundTag(IStorageWrapper.UPGRADE_INV).getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                ItemStack upgrade = ItemStack.loadItemStackFromNBT(items.getCompoundTagAt(i));
                if (upgrade != null && upgrade.getItem() instanceof ItemBatteryUpgrade) return upgrade;
            }
        }
        return null;
    }

    private int getBackpackSlotCount(BakedModelQuadContext context) {
        if (context instanceof BakedModelQuadContext.World worldContext) {
            IBlockAccess world = worldContext.getWorld();
            if (world != null) {
                TileEntity tile = world.getTileEntity(worldContext.getX(), worldContext.getY(), worldContext.getZ());
                if (tile instanceof TEBackpack backpack) {
                    return backpack.getWrapper().getSlots();
                }
            }
        } else if (context instanceof BakedModelQuadContext.Item itemContext) {
            ItemStack stack = itemContext.getItemStack();
            NBTTagCompound root = stack == null ? null : stack.getTagCompound();
            if (root != null && root.hasKey(IStorageWrapper.BACKPACK_NBT, 10)) {
                return root.getCompoundTag(IStorageWrapper.BACKPACK_NBT)
                    .getInteger(IStorageWrapper.BACKPACK_SLOTS);
            }
        }
        return 0;
    }
}
