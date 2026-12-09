package dev.mcgogame;

import java.util.Arrays;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class GoBoardMakerMenu extends AbstractContainerMenu {
    public static final int CRAFT = 10;
    public static final int SIZE_BUTTON = 20;
    public static final int MATERIAL = 0, INK = 1, WATER = 2, SPIRIT = 3;
    public static final int NINE = 0, THIRTEEN = 1, NINETEEN = 2, GOMOKU = 3, SPIRIT_BOARD = 4;
    public static final int WALL = 4;
    private static final int[] WIDTHS = {1, 2, 3, 5, 1};
    private static final String[] SIZES = {"", "_big", "_giant", "_grand", "_wall"};

    private final SimpleContainer ingredients = new SimpleContainer(4);
    private final DataSlot design = DataSlot.standalone();
    private final DataSlot size = DataSlot.standalone();
    private final ContainerLevelAccess access;

    public GoBoardMakerMenu(int id, Inventory inventory) { this(id, inventory, ContainerLevelAccess.NULL); }

    GoBoardMakerMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(McGo.BOARD_MAKER_MENU, id);
        this.access = access;
        design.set(NINETEEN);
        addDataSlot(design);
        addDataSlot(size);
        for (int input = 0; input < 4; input++) {
            int index = input;
            addSlot(new Slot(ingredients, index, 26 + 59 * index, 101) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return switch (index) {
                        case MATERIAL -> material(stack) != null;
                        case INK -> stack.is(Items.INK_SAC);
                        case WATER -> stack.is(Items.WATER_BUCKET);
                        case SPIRIT -> spirit(stack) != null;
                        default -> false;
                    };
                }
            });
        }
        addStandardInventorySlots(inventory, 36, 158);
    }

    public int design() { return design.get(); }
    public int size() { return size.get(); }
    public int materialCost() { return 2 * WIDTHS[size()] * WIDTHS[size()]; }
    public int inkCost() { return WIDTHS[size()]; }

    public boolean sizeAllowed(int option) {
        if (option < 0 || option >= WIDTHS.length) return false;
        return switch (design()) {
            case NINETEEN -> true;
            case NINE, THIRTEEN -> option <= 1;
            default -> option == 0;
        };
    }

    public ItemStack preview() {
        String material = material(ingredients.getItem(MATERIAL));
        if (material == null || !sizeAllowed(size())) return ItemStack.EMPTY;
        String id = switch (design()) {
            case NINE -> material + "_9" + SIZES[size()] + "_go_board";
            case THIRTEEN -> material + "_13" + SIZES[size()] + "_go_board";
            case NINETEEN -> material + SIZES[size()] + "_go_board";
            case GOMOKU -> material.equals("oak") ? "gomoku_board" : null;
            case SPIRIT_BOARD -> {
                GoSpiritKind spirit = spirit(ingredients.getItem(SPIRIT));
                yield material.equals("oak") && spirit != null ? spirit.id() + "_spirit_board" : null;
            }
            default -> null;
        };
        return id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(McGo.id(id)));
    }

    public boolean canCraft() {
        return !preview().isEmpty() && ingredients.getItem(MATERIAL).getCount() >= materialCost()
            && ingredients.getItem(INK).is(Items.INK_SAC) && ingredients.getItem(INK).getCount() >= inkCost()
            && ingredients.getItem(WATER).is(Items.WATER_BUCKET);
    }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (!(player instanceof ServerPlayer) || player.isSpectator() || !stillValid(player)) return false;
        if (action >= NINE && action <= SPIRIT_BOARD) {
            design.set(action);
            if (!sizeAllowed(size())) size.set(0);
        } else if (sizeAllowed(action - SIZE_BUTTON)) {
            size.set(action - SIZE_BUTTON);
        } else if (action == CRAFT && canCraft()) {
            ItemStack output = preview();
            ingredients.removeItem(MATERIAL, materialCost());
            ingredients.removeItem(INK, inkCost());
            ingredients.removeItem(WATER, 1);
            if (design() == SPIRIT_BOARD) ingredients.removeItem(SPIRIT, 1);
            player.getInventory().placeItemBackInInventory(new ItemStack(Items.BUCKET));
            player.getInventory().placeItemBackInInventory(output);
            access.execute((world, pos) -> GoFurniture.sound(world, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT));
        } else return false;
        broadcastChanges();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < 4 ? !moveItemStackTo(stack, 4, slots.size(), true) : !moveItemStackTo(stack, 0, 4, false))
            return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override
    public boolean stillValid(Player player) { return stillValid(access, player, McGo.BOARD_MAKER); }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) clearContainer(player, ingredients);
    }

    private static String material(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("minecraft")) return null;
        String path = id.getPath();
        if (path.endsWith("_planks")) {
            String wood = path.substring(0, path.length() - "_planks".length());
            return Arrays.asList(McGo.WOODS).contains(wood) ? wood : null;
        }
        return switch (path) {
            case "iron_block" -> "iron";
            case "gold_block" -> "gold";
            case "diamond_block" -> "diamond";
            default -> null;
        };
    }

    private static GoSpiritKind spirit(ItemStack stack) {
        if (stack.is(Items.AMETHYST_SHARD)) return GoSpiritKind.SAI;
        if (stack.is(Items.PRISMARINE_SHARD)) return GoSpiritKind.CHU_YING;
        if (stack.is(Items.LAPIS_LAZULI)) return GoSpiritKind.KE_JIE;
        return null;
    }
}
