package ruiseki.okbackpack.client.gui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import com.cleanroommc.modularui.factory.ClientGUI;
import com.cleanroommc.modularui.factory.GuiFactories;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;

import ruiseki.okbackpack.backpack.ItemBackpack;
import ruiseki.okbackpack.helpers.BaublesHelpers;
import ruiseki.okcore.helper.ItemHelpers;

public final class BackpackSelector {

    private static final int MAX_BACKPACKS = 12;

    private BackpackSelector() {}

    private record BackpackSlot(IInventory inventory, int index, boolean baubles) {

        ItemStack stack() {
            return inventory.getStackInSlot(index);
        }

        void open() {
            ItemStack current = stack();
            if (ItemHelpers.isEmpty(current) || !(current.getItem() instanceof ItemBackpack)) {
                return;
            }
            if (baubles) {
                GuiFactories.playerInventory()
                    .openFromBaublesClient(index);
            } else {
                GuiFactories.playerInventory()
                    .openFromPlayerInventoryClient(index);
            }
        }
    }

    public static void open(EntityPlayer player) {
        List<BackpackSlot> slots = new ArrayList<>();
        collect(slots, BaublesHelpers.getBaubles(player), true);
        collect(slots, player.inventory, false);
        if (slots.isEmpty()) {
            return;
        }
        if (slots.size() == 1) {
            slots.getFirst()
                .open();
            return;
        }

        RadialMenu menu = new RadialMenu();
        for (BackpackSlot slot : slots) {
            ItemStack stack = slot.stack();
            menu.addOption(stack, () -> {
                Minecraft.getMinecraft()
                    .displayGuiScreen(null);
                slot.open();
            });
        }

        ModularPanel panel = ModularPanel.defaultPanel("BackpackSelectUI");
        panel.fullScreenInvisible();
        panel.child(
            menu.relativeToScreen()
                .top(0)
                .bottom(0)
                .left(0)
                .right(0));
        ClientGUI.open(
            new ModularScreen("okbackpack", panel).pausesGame(false)
                .drawDarkBackground(false));
    }

    private static void collect(List<BackpackSlot> slots, IInventory inventory, boolean baubles) {
        if (inventory == null) {
            return;
        }
        for (int i = 0; slots.size() < MAX_BACKPACKS && i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!ItemHelpers.isEmpty(stack) && stack.getItem() instanceof ItemBackpack) {
                slots.add(new BackpackSlot(inventory, i, baubles));
            }
        }
    }
}
