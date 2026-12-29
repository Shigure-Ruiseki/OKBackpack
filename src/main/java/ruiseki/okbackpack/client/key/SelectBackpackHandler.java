package ruiseki.okbackpack.client.key;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;

import ruiseki.okbackpack.client.gui.BackpackSelector;
import ruiseki.okcore.client.key.IKeyHandler;

public class SelectBackpackHandler implements IKeyHandler {

    @Override
    public void onKeyPressed(KeyBinding kb) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player != null) {
            BackpackSelector.open(player);
        }
    }
}
