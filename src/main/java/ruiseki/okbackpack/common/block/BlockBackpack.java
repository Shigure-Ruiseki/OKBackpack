package ruiseki.okbackpack.common.block;

import static ruiseki.okbackpack.common.init.TierRegistries.LEATHER;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.GuiFactories;
import com.cleanroommc.modularui.factory.PlayerInventoryGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.gtnewhorizon.gtnhlib.api.BlockModelInfo;
import com.gtnewhorizon.gtnhlib.api.IBlockModelProvider;
import com.gtnewhorizon.gtnhlib.blockstate.core.BlockPropertyTrait;
import com.gtnewhorizon.gtnhlib.blockstate.properties.DirectionBlockProperty;
import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry;
import com.gtnewhorizon.gtnhlib.client.model.BakedModelQuadContext;
import com.gtnewhorizon.gtnhlib.client.model.baked.BakedModel;
import com.gtnewhorizon.gtnhlib.client.model.color.IBlockColor;
import com.gtnewhorizons.angelica.api.IDynamicLightProducer;

import cofh.api.energy.IEnergyContainerItem;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ruiseki.okbackpack.Reference;
import ruiseki.okbackpack.api.ITintable;
import ruiseki.okbackpack.api.tier.BackpackTier;
import ruiseki.okbackpack.api.tier.TierRegistry;
import ruiseki.okbackpack.api.wrapper.IAdminProtectable;
import ruiseki.okbackpack.api.wrapper.IBatteryUpgrade;
import ruiseki.okbackpack.api.wrapper.IBookshelfUpgrade;
import ruiseki.okbackpack.api.wrapper.ILightUpgrade;
import ruiseki.okbackpack.api.wrapper.IRedstoneUpgrade;
import ruiseki.okbackpack.api.wrapper.ITankUpgrade;
import ruiseki.okbackpack.client.gui.container.BackpackModularScreen;
import ruiseki.okbackpack.client.gui.interaction.BackpackInventoryInteractionTooltipHelpers;
import ruiseki.okbackpack.client.renderer.BackpackContentHandler;
import ruiseki.okbackpack.client.renderer.JsonModelISBRH;
import ruiseki.okbackpack.client.renderer.RenderHelpers;
import ruiseki.okbackpack.client.renderer.model.BackpackModel;
import ruiseki.okbackpack.client.renderer.player.IArmorRender;
import ruiseki.okbackpack.client.renderer.player.IBaubleRender;
import ruiseki.okbackpack.client.renderer.player.PlayerRenderContext;
import ruiseki.okbackpack.common.block.property.TierProperty;
import ruiseki.okbackpack.common.entity.EntityBackpack;
import ruiseki.okbackpack.common.helpers.InventoryInteractionHelpers;
import ruiseki.okbackpack.compat.Mods;
import ruiseki.okcore.block.BlockTile;
import ruiseki.okcore.helper.ItemNBTHelpers;
import ruiseki.okcore.helper.LangHelpers;
import ruiseki.okcore.item.ItemBlockBauble;

public class BlockBackpack extends BlockTile implements IBlockModelProvider, BlockModelInfo, IBlockColor {

    public static final DirectionBlockProperty DIRECTION_PROPERTY = new DirectionBlockProperty() {

        @Override
        public String getName() {
            return "facing";
        }

        @Override
        public boolean hasTrait(BlockPropertyTrait trait) {
            return trait == BlockPropertyTrait.SupportsWorld;
        }

        @Override
        public ForgeDirection getValue(IBlockAccess world, int x, int y, int z) {
            TileEntity te = world.getTileEntity(x, y, z);
            return te instanceof TEBackpack tile ? tile.getFacing() : ForgeDirection.NORTH;
        }

        @Override
        public void setValue(World world, int x, int y, int z, ForgeDirection value) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof TEBackpack tile) {
                tile.setFacing(value);
            }
        }
    };

    public static final TierProperty TIER_PROPERTY = TierProperty.tier(LEATHER, (world, x, y, z) -> {
        Block block = world.getBlock(x, y, z);
        return block instanceof BlockBackpack backpack ? backpack.getTierId() : LEATHER;
    }, (world, x, y, z, value) -> {});

    private final String tierId;

    public BlockBackpack(String tierId) {
        super(Material.cloth, TEBackpack.class);
        this.tierId = tierId;
        BlockPropertyRegistry.registerBlockItemProperty(this, DIRECTION_PROPERTY, ForgeDirection.NORTH);
        BlockPropertyRegistry.registerBlockItemProperty(this, TIER_PROPERTY);
        setStepSound(soundTypeCloth);
        setHardness(1f);
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    /**
     * Returns the id of the tier of this block.
     * <p>
     * The id is stored instead of the tier object because the blocks are created before the tiers are
     * registered, so an early lookup would hand every block the fallback tier.
     *
     * @return the tier id, never {@code null}
     */
    public String getTierId() {
        return tierId;
    }

    /**
     * Returns the tier of this block, resolved at the time of the call.
     *
     * @return the tier, or the fallback tier when the id is not registered
     */
    public BackpackTier getTier() {
        return TierRegistry.getTier(tierId);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister iconRegister) {
        blockIcon = iconRegister.registerIcon(Reference.PREFIX_MOD + "backpack_cloth");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean addDestroyEffects(World world, int x, int y, int z, int metadata, EffectRenderer effectRenderer) {
        IIcon icon = blockIcon;
        if (icon == null) return super.addDestroyEffects(world, x, y, z, metadata, effectRenderer);

        for (int particleX = 0; particleX < 4; particleX++) {
            for (int particleY = 0; particleY < 4; particleY++) {
                for (int particleZ = 0; particleZ < 4; particleZ++) {
                    double offsetX = (particleX + 0.5D) / 4D;
                    double offsetY = (particleY + 0.5D) / 4D;
                    double offsetZ = (particleZ + 0.5D) / 4D;

                    EntityDiggingFX particle = new EntityDiggingFX(
                        world,
                        x + offsetX,
                        y + offsetY,
                        z + offsetZ,
                        offsetX - 0.5D,
                        offsetY - 0.5D,
                        offsetZ - 0.5D,
                        this,
                        metadata);

                    particle.setParticleIcon(icon);
                    effectRenderer.addEffect(particle.applyColourMultiplier(x, y, z));
                }
            }
        }

        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean addHitEffects(World world, MovingObjectPosition target, EffectRenderer effectRenderer) {
        IIcon icon = blockIcon;
        if (icon == null) return super.addHitEffects(world, target, effectRenderer);

        int x = target.blockX;
        int y = target.blockY;
        int z = target.blockZ;
        int metadata = world.getBlockMetadata(x, y, z);

        ForgeDirection side = ForgeDirection.getOrientation(target.sideHit);
        double offsetX = world.rand.nextDouble() * 0.6D + 0.2D;
        double offsetY = world.rand.nextDouble() * 0.6D + 0.2D;
        double offsetZ = world.rand.nextDouble() * 0.6D + 0.2D;

        if (side == ForgeDirection.DOWN) offsetY = 0.1D;
        if (side == ForgeDirection.UP) offsetY = 0.9D;
        if (side == ForgeDirection.NORTH) offsetZ = 0.1D;
        if (side == ForgeDirection.SOUTH) offsetZ = 0.9D;
        if (side == ForgeDirection.WEST) offsetX = 0.1D;
        if (side == ForgeDirection.EAST) offsetX = 0.9D;

        EntityDiggingFX particle = new EntityDiggingFX(
            world,
            x + offsetX,
            y + offsetY,
            z + offsetZ,
            0.0D,
            0.0D,
            0.0D,
            this,
            metadata);

        particle.setParticleIcon(icon);
        particle.multiplyVelocity(0.2F)
            .multipleParticleScaleBy(0.6F);
        effectRenderer.addEffect(particle.applyColourMultiplier(x, y, z));

        return true;
    }

    @Override
    public float getPlayerRelativeBlockHardness(EntityPlayer player, World world, int x, int y, int z) {
        if (hasAdminProtection(world, x, y, z) && !player.capabilities.isCreativeMode) {
            return -1.0f;
        }
        return super.getPlayerRelativeBlockHardness(player, world, x, y, z);
    }

    private boolean hasAdminProtection(World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TEBackpack backpack) {
            for (var entry : backpack.getWrapper()
                .gatherCapabilityUpgrades(IAdminProtectable.class)
                .values()) {
                if (entry.isAdmin()) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public float getExplosionResistance(Entity exploder, World world, int x, int y, int z, double explosionX,
        double explosionY, double explosionZ) {
        if (hasAdminProtection(world, x, y, z)) {
            return Float.MAX_VALUE;
        }
        return super.getExplosionResistance(exploder, world, x, y, z, explosionX, explosionY, explosionZ);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase player, ItemStack itemIn) {
        super.onBlockPlacedBy(world, x, y, z, player, itemIn);
        int heading = MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        ForgeDirection facing = getDirectionForHeading(heading);
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TEBackpack backpack) {
            backpack.loadFromItemStack(itemIn);
            backpack.setFacing(facing);
            if (!world.isRemote) {
                backpack.getWrapper()
                    .forceStopAllJukeboxes(world, x + 0.5f, y + 0.5f, z + 0.5f);
            }
            if (getLightValue(world, x, y, z) > 0) {
                world.func_147451_t(x, y, z);
            }
            if (!world.isRemote && isProvidingWeakPower(world, x, y, z, 0) > 0) {
                world.notifyBlocksOfNeighborChange(x, y, z, this);
            }
        }
    }

    private ForgeDirection getDirectionForHeading(int heading) {
        return switch (heading) {
            case 1 -> ForgeDirection.EAST;
            case 2 -> ForgeDirection.NORTH;
            case 3 -> ForgeDirection.WEST;
            default -> ForgeDirection.SOUTH;
        };
    }

    @Override
    public int colorMultiplier(@Nullable IBlockAccess world, int x, int y, int z, int tintIndex) {
        if (world == null) return -1;

        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TEBackpack backpack)) return -1;

        return switch (tintIndex) {
            case 0 -> backpack.getMainColor();
            case 1 -> backpack.getAccentColor();
            default -> -1;
        };
    }

    @Override
    public int colorMultiplier(@Nullable ItemStack stack, int tintIndex) {
        if (stack == null) return -1;

        NBTTagCompound compound = ItemNBTHelpers.getCompound(stack, BackpackWrapper.BACKPACK_NBT, true);
        return switch (tintIndex) {
            case 0 -> compound != null ? compound.getInteger(ITintable.MAIN_COLOR) : 0xFFCC613A;
            case 1 -> compound != null ? compound.getInteger(ITintable.ACCENT_COLOR) : 0xFF622E1A;
            default -> -1;
        };
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        BackpackTier resolvedTier = getTier();
        TEBackpack backpack = new TEBackpack(resolvedTier);
        backpack.setWrapper(new BackpackWrapper(resolvedTier));
        return backpack;
    }

    @Override
    public boolean shouldDropInventory(World world, int x, int y, int z) {
        // The contents travel inside the dropped backpack item, so the tile inventory must never be spilled
        // into the world on top of that.
        return false;
    }

    @Override
    public boolean isDropBlockItem(IBlockAccess world, int x, int y, int z, int fortune) {
        return false;
    }

    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        if (world.isRemote) {
            return super.removedByPlayer(world, player, x, y, z, willHarvest);
        }

        ItemStack drop = createBackpackDrop(world, x, y, z, world.getBlockMetadata(x, y, z));
        boolean removed = super.removedByPlayer(world, player, x, y, z, willHarvest);

        if (removed && drop != null) {
            dropBlockAsItem(world, x, y, z, drop);
        }

        return removed;
    }

    @Override
    public void onBlockExploded(World world, int x, int y, int z, Explosion explosion) {
        if (hasAdminProtection(world, x, y, z)) {
            return;
        }

        if (!world.isRemote) {
            ItemStack drop = createBackpackDrop(world, x, y, z, world.getBlockMetadata(x, y, z));
            if (drop != null) {
                dropBlockAsItem(world, x, y, z, drop);
            }
        }

        super.onBlockExploded(world, x, y, z, explosion);
    }

    private ItemStack createBackpackDrop(World world, int x, int y, int z, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!(te instanceof TEBackpack backpack)) return null;

        BackpackWrapper wrapper = backpack.getWrapper();
        if (wrapper == null) return null;

        Item item = getItemDropped(meta, world.rand, 0);
        if (item == null) return null;

        return createBackpackDrop(new ItemStack(item, 1, damageDropped(meta)), wrapper);
    }

    private static ItemStack createBackpackDrop(ItemStack drop, BackpackWrapper wrapper) {
        NBTTagCompound root = drop.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
        }

        root.setTag(BackpackWrapper.BACKPACK_NBT, wrapper.serializeNBT());
        drop.setTagCompound(root);
        if (wrapper.hasCustomInventoryName()) {
            drop.setStackDisplayName(wrapper.getInventoryName());
        }
        return drop;
    }

    @Override
    public boolean onBlockActivated(World worldIn, int x, int y, int z, EntityPlayer player, int side, float subX,
        float subY, float subZ) {
        TileEntity te = worldIn.getTileEntity(x, y, z);
        if (te instanceof TEBackpack backpack) {
            return backpack.onBlockActivated(worldIn, player, ForgeDirection.getOrientation(side), subX, subY, subZ);
        }
        return super.onBlockActivated(worldIn, x, y, z, player, side, subX, subY, subZ);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TEBackpack backpack) {
            return backpack.getWrapper()
                .gatherCapabilityUpgrades(ILightUpgrade.class)
                .values()
                .stream()
                .mapToInt(ILightUpgrade::getLightLevel)
                .max()
                .orElseGet(() -> super.getLightValue(world, x, y, z));
        }
        return super.getLightValue(world, x, y, z);
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TEBackpack backpack) {
            return backpack.getWrapper()
                .gatherCapabilityUpgrades(IRedstoneUpgrade.class)
                .values()
                .stream()
                .mapToInt(IRedstoneUpgrade::getRedstonePower)
                .max()
                .orElse(0);
        }
        return 0;
    }

    @Override
    public float getEnchantPowerBonus(World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof TEBackpack backpack) {
            return (float) backpack.getWrapper()
                .gatherCapabilityUpgrades(IBookshelfUpgrade.class)
                .values()
                .stream()
                .mapToDouble(IBookshelfUpgrade::getEnchantPowerBonus)
                .sum();
        }
        return 0.0f;
    }

    @Override
    public BakedModel getModel(BakedModelQuadContext context) {
        return new BackpackModel();
    }

    @Override
    public boolean nhlib$isModeled() {
        return true;
    }

    @Override
    public void nhlib$setModeled(boolean modeled) {

    }

    @Optional.Interface(iface = "com.gtnewhorizons.angelica.api.IDynamicLightProducer", modid = "angelica")
    public static class ItemBackpack extends ItemBlockBauble implements IGuiHolder<PlayerInventoryGuiData>,
        IBaubleRender, IArmorRender, IEnergyContainerItem, IDynamicLightProducer {

        private String tierId = LEATHER;

        public ItemBackpack(Block block) {
            super(block);
            if (block instanceof BlockBackpack backpack) {
                this.tierId = backpack.getTierId();
            }
        }

        public String getTierId() {
            return tierId;
        }

        public BackpackTier getTier() {
            return TierRegistry.getTier(tierId);
        }

        private @Nullable IBatteryUpgrade getBatteryUpgrade(ItemStack stack) {
            var wrapper = createWrapper(stack);
            if (wrapper == null) return null;
            var batteries = wrapper.gatherCapabilityUpgrades(IBatteryUpgrade.class);
            if (batteries.isEmpty()) return null;
            return batteries.values()
                .iterator()
                .next();
        }

        private @Nullable BackpackWrapper createWrapper(ItemStack stack) {
            if (stack == null || !stack.hasTagCompound()) return null;
            if (!stack.getTagCompound()
                .hasKey(BackpackWrapper.BACKPACK_NBT)) return null;
            BackpackWrapper wrapper = new BackpackWrapper(stack, this);
            wrapper.readFromItem();
            return wrapper;
        }

        private @Nullable ITankUpgrade getTankForFill(BackpackWrapper wrapper, Fluid fluid) {
            ITankUpgrade emptyTank = null;
            for (ITankUpgrade tank : wrapper.gatherCapabilityUpgrades(ITankUpgrade.class)
                .values()) {
                FluidStack contents = tank.getContents();
                if (contents != null && contents.getFluid() == fluid) {
                    if (contents.amount < tank.getTankCapacity()) {
                        return tank;
                    }
                } else if (contents == null && emptyTank == null) {
                    emptyTank = tank;
                }
            }
            return emptyTank;
        }

        private boolean tryFillBackpackFromHandler(BackpackWrapper wrapper, IFluidHandler handler,
            ForgeDirection direction, boolean doTransfer) {
            FluidStack available = handler.drain(direction, Integer.MAX_VALUE, false);
            if (available == null || available.amount <= 0) return false;

            ITankUpgrade tank = getTankForFill(wrapper, available.getFluid());
            if (tank == null) return false;

            int accepted = tank.fill(available, false);
            if (accepted <= 0) return false;

            FluidStack drained = handler.drain(direction, accepted, false);
            if (drained == null || drained.amount <= 0) return false;

            int actualAccepted = tank.fill(drained, false);
            if (actualAccepted <= 0) return false;
            if (!doTransfer) return true;

            FluidStack actualDrained = handler.drain(direction, actualAccepted, true);
            return actualDrained != null && actualDrained.amount > 0 && tank.fill(actualDrained, true) > 0;
        }

        private boolean tryDrainBackpackIntoHandler(BackpackWrapper wrapper, IFluidHandler handler,
            ForgeDirection direction, boolean doTransfer) {
            for (ITankUpgrade tank : wrapper.gatherCapabilityUpgrades(ITankUpgrade.class)
                .values()) {
                FluidStack available = tank.drain(Integer.MAX_VALUE, false);
                if (available == null || available.amount <= 0) continue;

                int accepted = handler.fill(direction, available, false);
                if (accepted <= 0) continue;

                FluidStack toTransfer = tank.drain(accepted, false);
                if (toTransfer == null || toTransfer.amount <= 0) continue;

                int actualAccepted = handler.fill(direction, toTransfer, false);
                if (actualAccepted <= 0) continue;
                if (!doTransfer) return true;

                FluidStack actualDrained = tank.drain(actualAccepted, true);
                if (actualDrained == null || actualDrained.amount <= 0) continue;

                int filled = handler.fill(direction, actualDrained, true);
                if (filled <= 0) {
                    tank.fill(actualDrained, true);
                    continue;
                }

                if (filled < actualDrained.amount) {
                    tank.fill(new FluidStack(actualDrained, actualDrained.amount - filled), true);
                }
                return true;
            }
            return false;
        }

        private boolean tryInteractWithFluidHandler(ItemStack stack, EntityPlayer player, World world, int x, int y,
            int z, int side, boolean doTransfer) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof IFluidHandler handler)) return false;

            BackpackWrapper wrapper = createWrapper(stack);
            if (wrapper == null || !wrapper.canPlayerAccess(player.getUniqueID())) return false;
            if (wrapper.gatherCapabilityUpgrades(ITankUpgrade.class)
                .isEmpty()) return false;

            ForgeDirection direction = ForgeDirection.getOrientation(side);
            boolean transferred = tryFillBackpackFromHandler(wrapper, handler, direction, doTransfer)
                || tryDrainBackpackIntoHandler(wrapper, handler, direction, doTransfer);
            if (!transferred || !doTransfer) return transferred;

            wrapper.writeToItem();
            if (player instanceof EntityPlayerMP playerMP) {
                playerMP.updateHeldItem();
                playerMP.inventoryContainer.detectAndSendChanges();
            }
            return true;
        }

        @Override
        public int receiveEnergy(ItemStack container, int maxReceive, boolean simulate) {
            BackpackWrapper wrapper = createWrapper(container);
            if (wrapper == null) return 0;
            var batteries = wrapper.gatherCapabilityUpgrades(IBatteryUpgrade.class);
            if (batteries.isEmpty()) return 0;
            IBatteryUpgrade battery = batteries.values()
                .iterator()
                .next();
            int received = battery.receiveEnergy(maxReceive, simulate);
            if (!simulate && received > 0) {
                wrapper.writeToItem();
            }
            return received;
        }

        @Override
        public int extractEnergy(ItemStack container, int maxExtract, boolean simulate) {
            BackpackWrapper wrapper = createWrapper(container);
            if (wrapper == null) return 0;
            var batteries = wrapper.gatherCapabilityUpgrades(IBatteryUpgrade.class);
            if (batteries.isEmpty()) return 0;
            IBatteryUpgrade battery = batteries.values()
                .iterator()
                .next();
            int extracted = battery.extractEnergy(maxExtract, simulate);
            if (!simulate && extracted > 0) {
                wrapper.writeToItem();
            }
            return extracted;
        }

        @Override
        public int getEnergyStored(ItemStack container) {
            IBatteryUpgrade battery = getBatteryUpgrade(container);
            return battery != null ? battery.getEnergyStored() : 0;
        }

        @Override
        public int getMaxEnergyStored(ItemStack container) {
            IBatteryUpgrade battery = getBatteryUpgrade(container);
            return battery != null ? battery.getMaxEnergyStored() : 0;
        }

        @Override
        public String getItemStackDisplayName(ItemStack stack) {
            if (stack.hasTagCompound() && stack.getTagCompound()
                .hasKey("display", 10)) {
                return stack.getTagCompound()
                    .getCompoundTag("display")
                    .getString("Name");
            }
            return super.getItemStackDisplayName(stack);
        }

        @Override
        @Optional.Method(modid = "angelica")
        public int getLuminance(ItemStack container) {
            BackpackWrapper wrapper = createWrapper(container);
            if (wrapper == null) return 0;

            var lights = wrapper.gatherCapabilityUpgrades(ILightUpgrade.class);
            if (lights.isEmpty()) return 0;

            int maxLight = 0;

            for (ILightUpgrade light : lights.values()) {
                if (light != null) {
                    maxLight = Math.max(maxLight, light.getLightLevel());
                }
            }

            return maxLight;
        }

        @Override
        public String[] getBaubleTypes(ItemStack itemstack) {
            return new String[] { "body" };
        }

        @Override
        public boolean isValidArmor(ItemStack stack, int armorType, Entity entity) {
            return armorType == 1;
        }

        @Override
        public boolean hasCustomEntity(ItemStack stack) {
            return true;
        }

        @Override
        public Entity createEntity(World world, Entity location, ItemStack stack) {
            BackpackWrapper wrapper = new BackpackWrapper(stack, this);
            if (!world.isRemote) {
                wrapper.writeAdditionalInfo(world, (float) location.posX, (float) location.posY, (float) location.posZ);
            }
            return new EntityBackpack(world, location, stack, wrapper);
        }

        @Override
        public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean isHeld) {
            super.onUpdate(stack, world, entity, slot, isHeld);
            if (!world.isRemote && stack != null) {
                if (!stack.hasTagCompound()) {
                    stack.setTagCompound(new NBTTagCompound());
                }

                if (!stack.getTagCompound()
                    .hasKey(BackpackWrapper.BACKPACK_NBT)) {
                    BackpackWrapper wrapper = new BackpackWrapper(stack, this);
                    wrapper.writeToItem();
                }
            }
        }

        @Override
        public void onCreated(ItemStack stack, World world, EntityPlayer player) {
            super.onCreated(stack, world, player);
            if (!world.isRemote && stack != null) {
                if (!stack.hasTagCompound()) {
                    stack.setTagCompound(new NBTTagCompound());
                }

                if (!stack.getTagCompound()
                    .hasKey(BackpackWrapper.BACKPACK_NBT)) {
                    BackpackWrapper wrapper = new BackpackWrapper(stack, this);
                    wrapper.writeToItem();
                }
            }
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hitX, float hitY, float hitZ) {
            if (stack == null) return false;

            if (player.isSneaking()) {
                if (stack.getTagCompound() == null) {
                    new BackpackWrapper(stack, this).writeToItem();
                }

                if (InventoryInteractionHelpers
                    .tryInventoryInteraction(stack, player, world, x, y, z, ForgeDirection.getOrientation(side))) {
                    return true;
                }
                // If the target is a placed backpack, don't attempt block placement —
                // fall through so onBlockActivated can open its GUI instead.
                if (world.getBlock(x, y, z) instanceof BlockBackpack) {
                    return false;
                }
                return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
            } else return tryInteractWithFluidHandler(stack, player, world, x, y, z, side, !world.isRemote);
        }

        @Override
        public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
            if (!world.isRemote && stack != null && stack.getTagCompound() != null) {
                BackpackWrapper cap = new BackpackWrapper(stack, this);
                if (cap.canPlayerAccess(player.getUniqueID())) {
                    GuiFactories.playerInventory()
                        .openFromMainHand(player);
                }
            }
            return stack;
        }

        @Override
        public ModularPanel buildUI(PlayerInventoryGuiData data, PanelSyncManager syncManager, UISettings settings) {
            ItemStack stack = data.getUsedItemStack();
            BackpackWrapper cap = new BackpackWrapper(stack, this);
            return new BackpackGuiHolder.ItemStackGuiHolder(cap).buildUI(data, syncManager, settings);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public ModularScreen createScreen(PlayerInventoryGuiData data, ModularPanel mainPanel) {
            return new BackpackModularScreen(mainPanel);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, EntityPlayer player, List<String> list, boolean flag) {
            // UUID - only show with F3+H and if uuid is stored in NBT
            if (flag) {
                NBTTagCompound tag = stack.getTagCompound();
                if (tag != null && tag.hasKey(BackpackWrapper.BACKPACK_NBT)) {
                    NBTTagCompound bpTag = tag.getCompoundTag(BackpackWrapper.BACKPACK_NBT);
                    if (bpTag.hasKey(BackpackWrapper.UUID_TAG, 8)) {
                        String uuid = bpTag.getString(BackpackWrapper.UUID_TAG);
                        list.add("\u00a78" + LangHelpers.localize("tooltip.backpack.contents.uuid", uuid));
                    }
                }
            }

            if (!GuiScreen.isShiftKeyDown()) {
                // "Press <Left Shift> to View Contents"
                String shiftKey = "\u00a7b" + LangHelpers.localize("tooltip.backpack.contents.shift")
                    + "\u00a7r\u00a77";
                list.add("\u00a77" + LangHelpers.localize("tooltip.backpack.contents.press_for_contents", shiftKey));
                if (Mods.CodeChickenCore.isModLoaded()) {
                    BackpackContentHandler.reset();
                }
            } else {
                BackpackWrapper wrapper = new BackpackWrapper(stack, this);
                list.addAll(BackpackInventoryInteractionTooltipHelpers.buildExpandedTooltipLines(stack, wrapper));
            }
            super.addInformation(stack, player, list, flag);
        }

        @Override
        public void collectContext(ItemStack stack, EntityPlayer player, PlayerRenderContext context) {
            context.setRenderCape(false);
        }

        @Override
        public void render(ItemStack stack, EntityPlayer player, RenderPlayerEvent event,
            RenderHelpers.RenderType type) {
            if (stack == null || type != RenderHelpers.RenderType.BODY) return;
            GL11.glPushMatrix();
            GL11.glTranslatef(0f, 0.3f, 0.3f);
            JsonModelISBRH.INSTANCE.renderToEntity(stack);
            GL11.glPopMatrix();
        }
    }
}
