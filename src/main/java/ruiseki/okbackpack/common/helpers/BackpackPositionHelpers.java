package ruiseki.okbackpack.common.helpers;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.common.util.ForgeDirection;

import org.apache.logging.log4j.Level;

import ruiseki.okbackpack.OKBackpack;
import ruiseki.okbackpack.api.IStorageWrapper;
import ruiseki.okbackpack.common.block.BlockBackpack;

/**
 * Repairs placed backpacks that were saved with a wrong position.
 * <p>
 * With OKCore 26.12.01.0 to 26.12.08.1, placing a backpack reset the position of its tile entity to 0, 0, 0. A world
 * saved like that crashes when it is loaded, or the backpack is empty. The data is moved back to its backpack block.
 */
public final class BackpackPositionHelpers {

    private BackpackPositionHelpers() {}

    /**
     * Corrects the backpacks in a chunk's saved data before its tile entities are created.
     *
     * @param level the chunk's "Level" tag, which is changed in place
     * @param chunk the chunk being loaded, with its blocks already present
     */
    public static void repairPositions(NBTTagCompound level, Chunk chunk) {
        NBTTagList tiles = level.getTagList("TileEntities", 10);
        Set<ChunkPosition> occupied = new HashSet<>();
        List<NBTTagCompound> misplaced = new ArrayList<>();
        for (int i = 0; i < tiles.tagCount(); i++) {
            NBTTagCompound tile = tiles.getCompoundTagAt(i);
            if (!tile.hasKey(IStorageWrapper.BACKPACK_NBT, 10)) continue;
            ChunkPosition position = new ChunkPosition(
                tile.getInteger("x"),
                tile.getInteger("y"),
                tile.getInteger("z"));
            if (!isBackpackAt(chunk, position) || !occupied.add(position)) misplaced.add(tile);
        }
        if (misplaced.isEmpty()) return;

        List<ChunkPosition> vacant = findBackpackBlocks(chunk);
        vacant.removeAll(occupied);
        moveToVacantBlocks(misplaced, vacant, chunk, true);
        moveToVacantBlocks(misplaced, vacant, chunk, false);
        chunk.setChunkModified();

        for (int i = tiles.tagCount() - 1; i >= 0; i--) {
            NBTTagCompound tile = tiles.getCompoundTagAt(i);
            if (!containsInstance(misplaced, tile) || isInChunk(chunk, tile.getInteger("x"), tile.getInteger("z")))
                continue;
            tiles.removeTag(i);
            OKBackpack.okLog(
                Level.ERROR,
                "Removed a backpack from chunk " + chunk.xPosition
                    + ", "
                    + chunk.zPosition
                    + " because it was saved outside of it and there is no backpack block it could belong to: "
                    + tile);
        }
    }

    /** Several backpacks in a chunk can only be told apart by their tier, so blocks of the same tier go first. */
    private static void moveToVacantBlocks(List<NBTTagCompound> misplaced, List<ChunkPosition> vacant, Chunk chunk,
        boolean sameTier) {
        for (Iterator<NBTTagCompound> tiles = misplaced.iterator(); tiles.hasNext();) {
            NBTTagCompound tile = tiles.next();
            String tier = tile.getCompoundTag(IStorageWrapper.BACKPACK_NBT)
                .getString(IStorageWrapper.TIER_TAG);
            for (Iterator<ChunkPosition> blocks = vacant.iterator(); blocks.hasNext();) {
                ChunkPosition position = blocks.next();
                if (sameTier && !tier.equals(getBackpackAt(chunk, position).getTierId())) continue;
                tile.setInteger("x", position.chunkPosX);
                tile.setInteger("y", position.chunkPosY);
                tile.setInteger("z", position.chunkPosZ);
                // The facing was reset as well. Placed backpacks only ever face a horizontal direction.
                if (ForgeDirection.DOWN.name()
                    .equals(tile.getString("facing"))) tile.setString("facing", ForgeDirection.NORTH.name());
                OKBackpack.okLog(
                    Level.WARN,
                    "Repaired the position of the backpack at " + position.chunkPosX
                        + ", "
                        + position.chunkPosY
                        + ", "
                        + position.chunkPosZ);
                blocks.remove();
                tiles.remove();
                break;
            }
        }
    }

    private static List<ChunkPosition> findBackpackBlocks(Chunk chunk) {
        List<ChunkPosition> positions = new ArrayList<>();
        for (ExtendedBlockStorage section : chunk.getBlockStorageArray()) {
            if (section == null || section.isEmpty()) continue;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                if (section.getBlockByExtId(x, y, z) instanceof BlockBackpack) {
                    positions.add(
                        new ChunkPosition(
                            chunk.xPosition * 16 + x,
                            section.getYLocation() + y,
                            chunk.zPosition * 16 + z));
                }
            }
        }
        return positions;
    }

    private static boolean isInChunk(Chunk chunk, int x, int z) {
        return x >> 4 == chunk.xPosition && z >> 4 == chunk.zPosition;
    }

    private static boolean isBackpackAt(Chunk chunk, ChunkPosition position) {
        return getBackpackAt(chunk, position) != null;
    }

    private static BlockBackpack getBackpackAt(Chunk chunk, ChunkPosition position) {
        if (!isInChunk(chunk, position.chunkPosX, position.chunkPosZ) || position.chunkPosY < 0) return null;
        Block block = chunk.getBlock(position.chunkPosX & 15, position.chunkPosY, position.chunkPosZ & 15);
        return block instanceof BlockBackpack backpack ? backpack : null;
    }

    private static boolean containsInstance(List<NBTTagCompound> tags, NBTTagCompound tag) {
        for (NBTTagCompound candidate : tags) if (candidate == tag) return true;
        return false;
    }
}
