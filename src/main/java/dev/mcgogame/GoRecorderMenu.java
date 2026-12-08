package dev.mcgogame;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class GoRecorderMenu extends AbstractContainerMenu {
    public static final int WRITE = 0;
    private final SimpleContainer paper = new SimpleContainer(1);
    private final InteractionHand hand;
    private final ItemStack recorder;
    private final boolean hasRecord;
    private final boolean replayable;

    public GoRecorderMenu(int id, Inventory inventory, int flags) {
        this(id, inventory, null, ItemStack.EMPTY, (flags & 1) != 0, (flags & 2) != 0);
    }

    public GoRecorderMenu(int id, Inventory inventory, InteractionHand hand, ItemStack recorder, boolean replayable) {
        this(id, inventory, hand, recorder, recorder.has(McGo.KIFU), replayable);
    }

    private GoRecorderMenu(int id, Inventory inventory, InteractionHand hand, ItemStack recorder, boolean hasRecord, boolean replayable) {
        super(McGo.RECORDER_MENU, id);
        this.hand = hand;
        this.recorder = recorder;
        this.hasRecord = hasRecord;
        this.replayable = replayable;
        addSlot(new Slot(paper, 0, 18, 49) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(replayable ? McGo.KIFU_PAPER : McGo.RECORD) && !stack.has(McGo.KIFU);
            }
        });
        addStandardInventorySlots(inventory, 8, 94);
    }

    public boolean canWrite() {
        return hasRecord && getSlot(0).mayPlace(paper.getItem(0));
    }

    public boolean replayable() { return replayable; }

    public boolean hasRecord() { return hasRecord; }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (action != WRITE || !stillValid(player) || !canWrite() || hand == null) return false;
        GoKifu captured = recorder.get(McGo.KIFU);
        if (captured == null) return false;
        paper.getItem(0).set(McGo.KIFU, captured);
        if (player.level() instanceof net.minecraft.server.level.ServerLevel world) {
            GoKifuMap.attach(world, paper.getItem(0), captured);
        }
        getSlot(0).setChanged();
        broadcastChanges();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == 0 ? !moveItemStackTo(stack, 1, slots.size(), true)
                       : !moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return hand == null || player.getItemInHand(hand) == recorder;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) clearContainer(player, paper);
    }
}
