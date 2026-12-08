package dev.mcgogame;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class GoBowl extends BlockEntity {
    public static final int CAPACITY = 300;
    private byte[] contents = new byte[CAPACITY];
    private int size;

    public GoBowl(BlockPos pos, BlockState state) {
        super(McGo.BOWL, pos, state);
    }

    public int put(ItemStack stack, byte stone) {
        int inserted = Math.min(stack.getCount(), CAPACITY - size);
        for (int index = 0; index < inserted; index++) contents[size++] = stone;
        if (inserted > 0) {
            stack.shrink(inserted);
            sync();
        }
        return inserted;
    }

    public static double surface(int size) {
        return .125 + .21 * size / CAPACITY;
    }

    public int size() {
        return size;
    }

    public ItemStack peek(int preferredColor) {
        for (int i = size - 1; i >= 0; i--) {
            if (preferredColor == 0 || GoGame.color(contents[i]) == preferredColor) {
                return new ItemStack(McGo.stoneItem(contents[i]));
            }
        }
        return ItemStack.EMPTY;
    }

    public void removeOne(byte stone) {
        for (int i = size - 1; i >= 0; i--) {
            if (contents[i] == stone) {
                System.arraycopy(contents, i + 1, contents, i, --size - i);
                sync();
                return;
            }
        }
    }

    public byte stoneAt(int index) {
        return contents[index];
    }

    public int takeAll(net.minecraft.server.level.ServerPlayer player) {
        int taken = size;
        if (taken > 0) {
            GoBoard.giveStones(player, drain());
            sync();
        }
        return taken;
    }

    private int[] drain() {
        int[] counts = new int[GoGame.PALETTE_SIZE];
        for (int i = 0; i < size; i++) counts[contents[i]]++;
        size = 0;
        return counts;
    }

    private void sync() {
        setChanged();
        if (level != null) {
            var state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider lookup) {
        return saveWithoutMetadata(lookup);
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel world)) return;
        GoFurniture.dropStones(world, worldPosition, drain());
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("stones", java.util.Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(contents, size)));
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        byte[] stored = java.util.Base64.getDecoder().decode(input.getStringOr("stones", ""));
        size = 0;
        for (byte stone : stored) {
            if (size == CAPACITY) break;
            if (stone > 0 && stone < GoGame.PALETTE_SIZE) contents[size++] = stone;
        }
    }
}
