package ruiseki.okbackpack.proxy;

import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;

import ruiseki.okbackpack.OKBackpack;
import ruiseki.okbackpack.client.key.OpenBackpackHandler;
import ruiseki.okbackpack.client.key.SelectBackpackHandler;
import ruiseki.okbackpack.client.key.ToggleUpgradeHandler;
import ruiseki.okbackpack.event.ClientEventHandler;
import ruiseki.okbackpack.event.ItemRenderEvent;
import ruiseki.okbackpack.modcompat.bogosorter.BackpackBogoSorterClientCompat;
import ruiseki.okcore.client.key.IKeyRegistry;
import ruiseki.okcore.client.key.KeyRegistry;
import ruiseki.okcore.enums.Mods;
import ruiseki.okcore.init.ModBase;
import ruiseki.okcore.proxy.ClientProxyComponent;

public class ClientProxy extends ClientProxyComponent {

    public static KeyBinding keyOpenBackpack;
    public static KeyBinding keySelectBackpack;
    public static KeyBinding keyToggleUpgrade1;
    public static KeyBinding keyToggleUpgrade2;
    public static KeyBinding keyToggleUpgrade3;
    public static KeyBinding keyToggleUpgrade4;
    public static KeyBinding keyToggleUpgrade5;

    public ClientProxy() {
        super(new CommonProxy());
    }

    @Override
    public ModBase getMod() {
        return OKBackpack._instance;
    }

    @Override
    public void registerKeyBindings(IKeyRegistry keyRegistry) {
        super.registerKeyBindings(keyRegistry);

        keyOpenBackpack = KeyRegistry.newKeyBinding(getMod(), "open_backpack", Keyboard.KEY_B);
        keyRegistry.addKeyHandler(keyOpenBackpack, new OpenBackpackHandler());

        keySelectBackpack = KeyRegistry.newKeyBinding(getMod(), "select_backpack", Keyboard.KEY_NONE);
        keyRegistry.addKeyHandler(keySelectBackpack, new SelectBackpackHandler());

        keyToggleUpgrade1 = KeyRegistry.newKeyBinding(getMod(), "toggle_upgrade_1", Keyboard.KEY_NONE);
        keyRegistry.addKeyHandler(keyToggleUpgrade1, new ToggleUpgradeHandler(0));

        keyToggleUpgrade2 = KeyRegistry.newKeyBinding(getMod(), "toggle_upgrade_2", Keyboard.KEY_NONE);
        keyRegistry.addKeyHandler(keyToggleUpgrade2, new ToggleUpgradeHandler(1));

        keyToggleUpgrade3 = KeyRegistry.newKeyBinding(getMod(), "toggle_upgrade_3", Keyboard.KEY_NONE);
        keyRegistry.addKeyHandler(keyToggleUpgrade3, new ToggleUpgradeHandler(2));

        keyToggleUpgrade4 = KeyRegistry.newKeyBinding(getMod(), "toggle_upgrade_4", Keyboard.KEY_NONE);
        keyRegistry.addKeyHandler(keyToggleUpgrade4, new ToggleUpgradeHandler(3));

        keyToggleUpgrade5 = KeyRegistry.newKeyBinding(getMod(), "toggle_upgrade_5", Keyboard.KEY_NONE);
        keyRegistry.addKeyHandler(keyToggleUpgrade5, new ToggleUpgradeHandler(4));
    }

    @Override
    public void registerEventHooks() {
        super.registerEventHooks();
        MinecraftForge.EVENT_BUS.register(new ItemRenderEvent());
        if (Mods.BogoSorter.isModLoaded()) {
            MinecraftForge.EVENT_BUS.register(new BackpackBogoSorterClientCompat());
        }
        MinecraftForge.EVENT_BUS.register(ClientEventHandler.INSTANCE);
    }
}
