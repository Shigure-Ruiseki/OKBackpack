package ruiseki.okbackpack.mixins;

import com.gtnewhorizon.gtnhmixins.builders.IMixins;
import com.gtnewhorizon.gtnhmixins.builders.MixinBuilder;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ruiseki.okbackpack.GeneralConfig;
import ruiseki.okbackpack.compat.Mods;

@RequiredArgsConstructor
public enum Mixins implements IMixins {

    SPIDER_CLIMB(new MixinBuilder("Spider climb mixin").addCommonMixins("minecraft.MixinEntityLivingBase")
        .setApplyIf(() -> GeneralConfig.enableTravelersUpgrades)
        .setPhase(Phase.EARLY)),

    GHAST_NEUTRAL(new MixinBuilder("Ghast neutral mixin").addCommonMixins("minecraft.MixinEntityGhast")
        .setApplyIf(() -> GeneralConfig.enableTravelersUpgrades)
        .setPhase(Phase.EARLY)),

    HOPPER(new MixinBuilder("Hopper extended backpack capacity compatibility")
        .addCommonMixins("minecraft.MixinTileEntityHopper")
        .setPhase(Phase.EARLY)),

    BACKPACK_POSITION(new MixinBuilder("Repair of backpacks saved with a wrong position")
        .addCommonMixins("minecraft.MixinAnvilChunkLoader")
        .setPhase(Phase.EARLY)),

    THAUMCRAFT(new MixinBuilder("Thaumcraft Mixin")
        .addCommonMixins("thaumcraft.MixinTileMagicWorkbench", "thaumcraft.MixinTileMagicWorkbenchCharger")
        .setPhase(Phase.LATE)
        .setApplyIf(() -> GeneralConfig.enableArcaneCraftingUpgrade)
        .addRequiredMod(Mods.Thaumcraft)),

    TINKERS_BOGO_SORTER(new MixinBuilder("TConstruct Bogo Sorter compatibility")
        .addCommonMixins("bogosorter.MixinSortHandler", "bogosorter.MixinBogoSortAPI")
        .setPhase(Phase.LATE)
        .addRequiredMod(Mods.TConstruct)
        .addRequiredMod(Mods.InventoryBogoSorter)),

    LOGISTICS_PIPES(new MixinBuilder("Logistics Pipes extended backpack capacity compatibility")
        .addCommonMixins(
            "logisticspipes.MixinInventoryUtil",
            "logisticspipes.MixinTransactorSimple",
            "logisticspipes.MixinInventoryIteratorSimple",
            "logisticspipes.MixinInventoryIteratorSided")
        .setPhase(Phase.LATE)
        .addRequiredMod(Mods.LogisticsPipes)),

    ENDERCORE(new MixinBuilder("EnderCore extended backpack capacity compatibility")
        .addCommonMixins("endercore.MixinItemUtil")
        .setPhase(Phase.LATE)
        .addRequiredMod(Mods.EnderCore)),

    COFHCORE(new MixinBuilder("CoFHCore extended backpack capacity compatibility")
        .addCommonMixins("cofh.MixinInventoryHelper")
        .setPhase(Phase.LATE)
        .addRequiredMod(Mods.CoFHCore)),

    GUI_BACKPACK_OPENER(new MixinBuilder("Backpack GUI opener")
        .addSidedMixins(
            Side.CLIENT,
            "minecraft.MixinGuiContainerBackpackOpener",
            "modularui2.MixinItemSlotBackpackOpener")
        .setPhase(Phase.EARLY)),

    INVENTORY_INTERACTION(new MixinBuilder("Backpack inventory interaction")
        .addCommonMixins("minecraft.MixinNetHandlerPlayServerBackpackInteraction")
        .addSidedMixins(
            Side.CLIENT,
            "modularui2.MixinItemSlotBackpackInteraction",
            "minecraft.MixinGuiContainerBackpackInteraction",
            "minecraft.MixinPlayerControllerMPBackpackInteraction")
        .setApplyIf(() -> GeneralConfig.enableBackpackInventoryInteraction)
        .setPhase(Phase.EARLY)),

    MUI2(new MixinBuilder("Mui2 Mixin").addClientMixins("modularui2.ItemSlotInvoker")
        .setPhase(Phase.EARLY)),

    GTNHLIB(new MixinBuilder("GTNHLib Mixin").addClientMixins("gtnhlib.JSONModelAccessor")
        .setPhase(Phase.EARLY));

    @Getter
    private final MixinBuilder builder;

    Mixins(Side side, String... mixins) {
        this.builder = new MixinBuilder().addSidedMixins(side, mixins)
            .setPhase(Phase.EARLY);
    }
}
