package ruiseki.okbackpack.mixins.early.minecraft;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ruiseki.okbackpack.common.helpers.BackpackPositionHelpers;

@Mixin(AnvilChunkLoader.class)
public abstract class MixinAnvilChunkLoader {

    /** Forge's loadEntities has no obfuscated name. */
    @Inject(method = "loadEntities", at = @At("HEAD"), remap = false)
    private void okbackpack$repairBackpackPositions(World world, NBTTagCompound level, Chunk chunk, CallbackInfo ci) {
        BackpackPositionHelpers.repairPositions(level, chunk);
    }
}
