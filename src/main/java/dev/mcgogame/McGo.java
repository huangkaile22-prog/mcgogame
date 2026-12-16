package dev.mcgogame;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class McGo implements ModInitializer {
    static final String[] WOODS = {
        "oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove",
        "cherry", "pale_oak", "bamboo", "crimson", "warped"
    };
    private static final String[] MATERIALS = {"wood", "stone", "diamond", "iron", "gold"};
    private static final Item[] LEGACY_STONES = new Item[11];
    private static final Item[] STONES = new Item[GoGame.PALETTE_SIZE];
    public static Block CUSHION;
    public static BlockEntityType<GoRobot> ROBOT;
    public static Item GUIDE_STICK;
    public static Item FOLDING_FAN;
    public static BlockEntityType<GoGomoku> GOMOKU;
    public static Block GOMOKU_BOARD;
    public static DataComponentType<net.minecraft.util.Unit> FAN_ACTIVE;
    public static Item MATCH_DIRECTOR;
    public static Block NIGIRI_BLOCK;
    static BlockEntityType<GoNigiri> NIGIRI;
    static BlockEntityType<GoSpiritBoard> SPIRIT_BOARD;
    public static EntityType<GoSpirit> SPIRIT;
    public static DataComponentType<UUID> DIRECTOR_SELECTION;
    public static Block DISPLAY_BLOCK;
    public static BlockEntityType<GoDisplay> DISPLAY;
    public static DataComponentType<net.minecraft.core.GlobalPos> DISPLAY_SOURCE;
    public static Item CLEANER;
    public static BlockEntityType<GoBoard> BOARD;
    public static BlockEntityType<GoBowl> BOWL;
    public static Item VIEWER;
    public static Item RECORDER;
    public static Item RECORD;
    public static Item KIFU_RECORDER;
    public static Item KIFU_PAPER;
    public static DataComponentType<GoKifu> KIFU;
    public static MenuType<GoRecorderMenu> RECORDER_MENU;
    public static MenuType<GoBoardMakerMenu> BOARD_MAKER_MENU;
    public static Block BOARD_MAKER;
    public static EntityType<GoSeat> SEAT;
    public static EntityType<GoElder> ELDER;
    public static EntityType<GoElder> LEGACY_ELDER;
    private static final Item[] HEADBANDS = new Item[9];

    public static Item headband(int rank) { return HEADBANDS[rank - 1]; }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("mcgogame", path);
    }

    @Override
    public void onInitialize() {
        List<Block> boards = new ArrayList<>();
        List<Block> bowls = new ArrayList<>();
        for (String wood : WOODS) {
            registerBoards(boards, wood);
            String bowl = wood + "_go_bowl";
            bowls.add(register(bowl, new GoFurniture.Stored(woodProperties(bowl), GoFurniture.Kind.BOWL)));
        }
        for (String metal : List.of("diamond", "gold", "iron")) registerBoards(boards, metal);
        BOARD = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("board"),
            FabricBlockEntityTypeBuilder.create(GoBoard::new).addBlocks(boards).build());
        BOWL = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("bowl"),
            FabricBlockEntityTypeBuilder.create(GoBowl::new).addBlocks(bowls).build());
        SEAT = Registry.register(BuiltInRegistries.ENTITY_TYPE, id("seat"),
            EntityType.Builder.<GoSeat>of(GoSeat::new, MobCategory.MISC)
                .sized(0.1f, 0.1f).clientTrackingRange(6).updateInterval(2)
                .build(ResourceKey.create(Registries.ENTITY_TYPE, id("seat"))));
        for (int material = 0; material < MATERIALS.length; material++) {
            for (int color = GoGame.BLACK; color <= GoGame.WHITE; color++) {
                String name = (color == GoGame.BLACK ? "black_" : "white_") + MATERIALS[material] + "_stone";
                int id = material * 2 + color;
                String single = name + "_single_convex";
                String dual = name + "_double_convex";
                Item singleStone = registerItem(single, new Item(itemProperties(single).stacksTo(64)));
                STONES[id] = STONES[10 + id] = singleStone;
                STONES[20 + id] = registerItem(dual, new Item(itemProperties(dual).stacksTo(64)));
                LEGACY_STONES[id] = registerItem(name, new GoLegacyStone(itemProperties(name).stacksTo(64), singleStone));
            }
        }
        String maker = "go_board_maker";
        BOARD_MAKER = register(maker, new GoBoardMakerBlock(woodProperties(maker).strength(2.5f)));
        BOARD_MAKER_MENU = Registry.register(BuiltInRegistries.MENU, id("board_maker"),
            new MenuType<>(GoBoardMakerMenu::new, net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
        String counter = "go_counter";
        Block station = register(counter, new GoFurniture(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK, id(counter))).strength(2), GoFurniture.Kind.COUNTER));
        VIEWER = registerItem("go_viewer", new Item(itemProperties("go_viewer").stacksTo(1)));
        KIFU = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("kifu"),
            DataComponentType.<GoKifu>builder().persistent(GoKifu.CODEC).networkSynchronized(GoKifu.STREAM_CODEC).build());
        RECORDER_MENU = Registry.register(BuiltInRegistries.MENU, id("recorder"),
            new ExtendedMenuType<>(GoRecorderMenu::new, ByteBufCodecs.VAR_INT));
        RECORDER = registerItem("go_recorder", new GoKifuItem(itemProperties("go_recorder").stacksTo(1), true, false));
        RECORD = registerItem("go_record", new GoKifuItem(itemProperties("go_record").stacksTo(1), false, false));
        KIFU_RECORDER = registerItem("go_kifu_recorder", new GoKifuItem(itemProperties("go_kifu_recorder").stacksTo(1), true, true));
        KIFU_PAPER = registerItem("go_kifu_paper", new GoKifuItem(itemProperties("go_kifu_paper").stacksTo(1), false, true));
        CUSHION = register("go_cushion", new GoFurniture(woodProperties("go_cushion"), GoFurniture.Kind.CUSHION));
        CLEANER = registerItem("go_cleaner", new Item(itemProperties("go_cleaner").stacksTo(1)));
        String display = "go_display";
        DISPLAY_BLOCK = register(display, new GoDisplayBlock(woodProperties(display)));
        DISPLAY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("display"),
            FabricBlockEntityTypeBuilder.create(GoDisplay::new, DISPLAY_BLOCK).build());
        DISPLAY_SOURCE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("display_source"),
            DataComponentType.<net.minecraft.core.GlobalPos>builder().persistent(net.minecraft.core.GlobalPos.CODEC)
                .networkSynchronized(net.minecraft.core.GlobalPos.STREAM_CODEC).build());
        Item linker = registerItem("go_display_linker", new GoDisplayLinker(itemProperties("go_display_linker").stacksTo(1)));
        ELDER = registerGoPlayer("go_player");
        LEGACY_ELDER = registerGoPlayer("go_elder");
        GoVillagePlayers.register();
        // The old item remains readable in existing worlds and now summons a first-dan player.
        registerPlayerItem("go_elder", 1);
        List<Item> players = new ArrayList<>();
        for (int rank = 1; rank <= 9; rank++) players.add(registerPlayerItem("go_player_" + rank, rank));
        String bellName = "go_turn_bell";
        Block bell = register(bellName, new GoTurnBell(woodProperties(bellName).strength(1.5f)));
        String nigiri = "go_nigiri";
        NIGIRI_BLOCK = register(nigiri, new GoNigiriBlock(woodProperties(nigiri).strength(1.5f)));
        NIGIRI = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("nigiri"),
            FabricBlockEntityTypeBuilder.create(GoNigiri::new, NIGIRI_BLOCK).build());
        List<Block> spiritBoards = new ArrayList<>();
        for (GoSpiritKind kind : GoSpiritKind.values()) {
            String name = kind.id() + "_spirit_board";
            spiritBoards.add(register(name, new GoSpiritBoardBlock(woodProperties(name)
                .lightLevel(state -> state.getValue(GoSpiritBoardBlock.ACTIVE) ? 8 : 0), kind)));
        }
        SPIRIT_BOARD = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("spirit_board"),
            FabricBlockEntityTypeBuilder.create(GoSpiritBoard::new).addBlocks(spiritBoards).build());
        SPIRIT = Registry.register(BuiltInRegistries.ENTITY_TYPE, id("go_spirit"),
            EntityType.Builder.<GoSpirit>of(GoSpirit::new, MobCategory.MISC).sized(.85f, 1.9f)
                .clientTrackingRange(10).updateInterval(2).build(ResourceKey.create(Registries.ENTITY_TYPE, id("go_spirit"))));
        String robotName = "go_robot";
        Block robot = register(robotName, new GoRobotBlock(woodProperties(robotName).strength(3)));
        ROBOT = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("robot"),
            FabricBlockEntityTypeBuilder.create(GoRobot::new, robot).build());
        GUIDE_STICK = registerItem("go_guide_stick", new GoGuideStick(itemProperties("go_guide_stick").stacksTo(1)));
        FAN_ACTIVE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("fan_active"),
            DataComponentType.<net.minecraft.util.Unit>builder().persistent(net.minecraft.util.Unit.CODEC)
                .networkSynchronized(net.minecraft.network.codec.StreamCodec.unit(net.minecraft.util.Unit.INSTANCE)).build());
        FOLDING_FAN = registerItem("go_folding_fan",
            new GoFan(itemProperties("go_folding_fan").stacksTo(1)));
        Item skyFan = registerItem("go_sky_fan", new GoFan(itemProperties("go_sky_fan").stacksTo(1)));
        Item cosmicFan = registerItem("go_cosmic_fan", new GoFan(itemProperties("go_cosmic_fan").stacksTo(1)));
        GOMOKU_BOARD = register("gomoku_board", new GoGomokuBlock(woodProperties("gomoku_board")));
        GOMOKU = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("gomoku"),
            FabricBlockEntityTypeBuilder.create(GoGomoku::new, GOMOKU_BOARD).build());
        DIRECTOR_SELECTION = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("director_selection"),
            DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build());
        MATCH_DIRECTOR = registerItem("go_match_director",
            new GoMatchDirector(itemProperties("go_match_director").stacksTo(1)));
        List<Item> bands = new ArrayList<>();
        for (int rank = 1; rank <= 9; rank++) {
            String band = "go_headband_" + rank;
            var asset = ResourceKey.create(net.minecraft.world.item.equipment.EquipmentAssets.ROOT_ID, id(band));
            var wearable = net.minecraft.world.item.equipment.Equippable
                .builder(net.minecraft.world.entity.EquipmentSlot.HEAD).setAsset(asset).build();
            HEADBANDS[rank - 1] = registerItem(band, new Item(itemProperties(band).stacksTo(1)
                .component(net.minecraft.core.component.DataComponents.EQUIPPABLE, wearable)));
            bands.add(HEADBANDS[rank - 1]);
        }
        tab("boards", boards.stream().map(Block::asItem).toList());
        tab("stones", java.util.Arrays.asList(STONES).subList(11, STONES.length));
        tab("bowls", bowls.stream().map(Block::asItem).toList());
        tab("tools", List.of(CUSHION.asItem(), CLEANER, station.asItem(), bell.asItem(), NIGIRI_BLOCK.asItem(), VIEWER, RECORDER, RECORD,
            KIFU_RECORDER, KIFU_PAPER, DISPLAY_BLOCK.asItem(), linker, robot.asItem(), GUIDE_STICK, MATCH_DIRECTOR, BOARD_MAKER.asItem()));
        tab("fans", List.of(FOLDING_FAN, skyFan, cosmicFan));
        tab("gomoku", List.of(GOMOKU_BOARD.asItem()));
        tab("players", players);
        tab("spirits", spiritBoards.stream().map(Block::asItem).toList());
        tab("headbands", bands);
        PayloadTypeRegistry.clientboundPlay().register(GoRobotControl.Menu.TYPE, GoRobotControl.Menu.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(GoRobotControl.TYPE, GoRobotControl.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(GoRobotControl.TYPE,
            (control, context) -> control.apply(context.player()));
        PayloadTypeRegistry.clientboundPlay().register(GoElderDialogue.TYPE, GoElderDialogue.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(GoElderDialogue.Choice.TYPE, GoElderDialogue.Choice.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(GoElderDialogue.Choice.TYPE,
            (choice, context) -> choice.apply(context.player()));
        PayloadTypeRegistry.clientboundPlay().register(GoPickup.TYPE, GoPickup.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GoStonePlacement.TYPE, GoStonePlacement.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GoSpiritHint.TYPE, GoSpiritHint.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GoReading.TYPE, GoReading.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GoReading.Update.TYPE, GoReading.Update.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GoKifuView.TYPE, GoKifuView.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(GoBowlTake.TYPE, GoBowlTake.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(GoScoreAnnounce.TYPE, GoScoreAnnounce.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(GoScoreAnnounce.TYPE,
            (request, context) -> request.publish(context.player()));
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(GoBowlTake.TYPE, (request, context) -> {
            var player = context.player();
            var level = player.level();
            var pos = request.pos();
            if (player.isSpectator() || !player.isWithinBlockInteractionRange(pos, 0)
                || !player.mayInteract(level, pos) || !(level.getBlockEntity(pos) instanceof GoBowl bowl)) return;
            int taken = bowl.takeAll(player);
            GoFurniture.message(player, taken == 0 ? "bowl_empty" : "bowl_take_all", taken);
        });

    }

    private static EntityType<GoElder> registerGoPlayer(String name) {
        var type = Registry.register(BuiltInRegistries.ENTITY_TYPE, id(name),
            EntityType.Builder.<GoElder>of(GoElder::new, MobCategory.MISC).sized(.6f, 1.95f)
                .clientTrackingRange(10).build(ResourceKey.create(Registries.ENTITY_TYPE, id(name))));
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(type,
            net.minecraft.world.entity.npc.villager.Villager.createAttributes()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, 3.0));
        return type;
    }

    private static Item registerPlayerItem(String name, int rank) {
        return registerItem(name, new Item(itemProperties(name).stacksTo(16)) {
            @Override
            public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
                if (context.getLevel() instanceof net.minecraft.server.level.ServerLevel world) {
                    var pos = context.getClickedPos().relative(context.getClickedFace());
                    var npc = ELDER.spawn(world, entity -> entity.setRank(rank), pos,
                        net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE, true, false);
                    if (npc == null) return net.minecraft.world.InteractionResult.FAIL;
                    context.getItemInHand().consume(1, context.getPlayer());
                }
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
        });
    }

    private static void registerBoards(List<Block> boards, String material) {
        String[] names = {"_go_board", "_big_go_board", "_giant_go_board", "_grand_go_board", "_wall_go_board"};
        GoFurniture.Kind[] kinds = {GoFurniture.Kind.BOARD, GoFurniture.Kind.BIG_BOARD, GoFurniture.Kind.GIANT_BOARD,
            GoFurniture.Kind.GRAND_BOARD, GoFurniture.Kind.WALL_BOARD};
        boolean metal = material.equals("diamond") || material.equals("gold") || material.equals("iron");
        for (int i = 0; i < names.length; i++) {
            String id = material + names[i];
            var properties = woodProperties(id);
            if (metal) properties.strength(3).sound(net.minecraft.world.level.block.SoundType.METAL);
            var block = kinds[i] == GoFurniture.Kind.GRAND_BOARD
                ? new GoFurniture.Grand(properties) : new GoFurniture.Stored(properties, kinds[i]);
            boards.add(register(id, block));
        }
        for (int roads : new int[]{9, 13}) {
            for (int i = 0; i < 2; i++) {
                String id = material + "_" + roads + names[i];
                var properties = woodProperties(id);
                if (metal) properties.strength(3).sound(net.minecraft.world.level.block.SoundType.METAL);
                boards.add(register(id, new GoFurniture.Stored(properties, kinds[i], roads)));
            }
        }
    }

    private static void tab(String name, List<Item> items) {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id(name), FabricCreativeModeTab.builder()
            .title(Component.translatable("itemGroup.mcgogame." + name))
            .icon(() -> new ItemStack(items.getFirst()))
            .displayItems((params, output) -> items.forEach(output::accept)).build());
    }

    private static BlockBehaviour.Properties woodProperties(String name) {
        return BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id(name)))
            .strength(1.2f).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()
            .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK);
    }

    private static Item.Properties itemProperties(String name) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id(name)));
    }

    private static Block register(String name, Block block) {
        Registry.register(BuiltInRegistries.BLOCK, id(name), block);
        registerItem(name, new BlockItem(block, itemProperties(name).useBlockDescriptionPrefix()));
        return block;
    }

    private static Item registerItem(String name, Item item) {
        Registry.register(BuiltInRegistries.ITEM, id(name), item);
        return item;
    }

    public static byte stone(ItemStack stack) {
        for (byte id = 1; id < STONES.length; id++) {
            if (stack.is(STONES[id]) || (id < LEGACY_STONES.length && stack.is(LEGACY_STONES[id]))) return id;
        }
        return 0;
    }

    public static Item stoneItem(byte id) {
        return STONES[id];
    }
}
