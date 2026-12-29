package ruiseki.okbackpack.client.key;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import com.cleanroommc.modularui.factory.GuiFactories;

import ruiseki.okbackpack.backpack.ItemBackpack;
import ruiseki.okbackpack.helpers.BaublesHelpers;
import ruiseki.okcore.client.key.IKeyHandler;
import ruiseki.okcore.helper.ItemHelpers;

public class OpenBackpackHandler implements IKeyHandler {

    @Override
    public void onKeyPressed(KeyBinding keyBinding) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (!openFromBaubles(player)) {
            openFromInventory(player);
        }
    }

    private boolean openFromBaubles(EntityPlayer player) {
        IInventory baubles = BaublesHelpers.getBaubles(player);
        int slot = findBackpackSlot(baubles);
        if (slot != -1) {
            GuiFactories.playerInventory()
                .openFromBaublesClient(slot);
            return true;
        }
        return false;
    }

    private void openFromInventory(EntityPlayer player) {
        IInventory inventory = player.inventory;
        int slot = findBackpackSlot(inventory);
        if (slot != -1) {
            GuiFactories.playerInventory()
                .openFromPlayerInventoryClient(slot);
        }
    }

    private int findBackpackSlot(IInventory inventory) {
        if (inventory == null) {
            return -1;
        }
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!ItemHelpers.isEmpty(stack) && stack.getItem() instanceof ItemBackpack) {
                return slot;
            }
        }
        return -1;
    }
}
