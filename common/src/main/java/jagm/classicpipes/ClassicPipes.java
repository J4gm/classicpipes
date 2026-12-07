package jagm.classicpipes;

import com.mojang.serialization.Codec;
import jagm.classicpipes.block.*;
import jagm.classicpipes.blockentity.*;
import jagm.classicpipes.inventory.menu.*;
import jagm.classicpipes.item.ModLabelItem;
import jagm.classicpipes.item.TagLabelItem;
import jagm.classicpipes.network.*;
import jagm.classicpipes.services.Services;
import jagm.classicpipes.util.FluidWithData;
import jagm.classicpipes.util.MiscUtil;
import jagm.classicpipes.util.RequestItemTrigger;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Contains constants and references to blocks, items, block entities, etc., which are accessed and registered by mod-loader specific entry-points. */
public class ClassicPipes {

    // CONSTANTS
    /** Unique identifier for the mod. */
    public static final String MOD_ID = "classicpipes";
    /** Human-readable name for the mod. */
    public static final String MOD_NAME = "Classic Pipes";
    /** Logger for debugging. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    // ID MAPS
    /** Map item IDs to item instances, to be passed to the mod loader for loader-specific registration. */
    public static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    /** Map block IDs to block instances, to be passed to the mod loader for loader-specific registration. */
    public static final Map<String, Block> BLOCKS = new LinkedHashMap<>();
    /** Map sound event IDs to sound event instances, to be passed to the mod loader for loader-specific registration. */
    public static final Map<String, SoundEvent> SOUNDS = new LinkedHashMap<>();

    // BLOCKS
    /** Oak item pipe block. */
    public static final Block OAK_PIPE = createWoodenPipe("oak_pipe", MapColor.WOOD);
    /** Spruce item pipe block. */
    public static final Block SPRUCE_PIPE = createWoodenPipe("spruce_pipe", MapColor.PODZOL);
    /** Birch item pipe block. */
    public static final Block BIRCH_PIPE = createWoodenPipe("birch_pipe", MapColor.SAND);
    /** Jungle wood item pipe block. */
    public static final Block JUNGLE_PIPE = createWoodenPipe("jungle_pipe", MapColor.DIRT);
    /** Acacia item pipe block. */
    public static final Block ACACIA_PIPE = createWoodenPipe("acacia_pipe", MapColor.COLOR_ORANGE);
    /** Dark oak item pipe block. */
    public static final Block DARK_OAK_PIPE = createWoodenPipe("dark_oak_pipe", MapColor.COLOR_BROWN);
    /** Mangrove wood item pipe block. */
    public static final Block MANGROVE_PIPE = createWoodenPipe("mangrove_pipe", MapColor.COLOR_RED);
    /** Cherry wood item pipe block. */
    public static final Block CHERRY_PIPE = createWoodenPipe("cherry_pipe", MapColor.TERRACOTTA_WHITE);
    /** Pale oak item pipe block. */
    public static final Block PALE_OAK_PIPE = createWoodenPipe("pale_oak_pipe", MapColor.QUARTZ);
    /** Bamboo item pipe block. */
    public static final Block BAMBOO_PIPE = createWoodenPipe("bamboo_pipe", MapColor.COLOR_YELLOW);
    /** Crimson wood item pipe block. */
    public static final Block CRIMSON_PIPE = createWoodenPipe("crimson_pipe", MapColor.CRIMSON_STEM);
    /** Warped wood item pipe block. */
    public static final Block WARPED_PIPE = createWoodenPipe("warped_pipe", MapColor.WARPED_STEM);
    /** Copper item pipe block. */
    public static final Block COPPER_PIPE = createPipe("copper_pipe", props -> new CopperPipeBlock(props, false), SoundType.COPPER, MapColor.COLOR_ORANGE, 0.25F, translateDesc("copper_pipe"));
    /** Inverted copper item pipe block. */
    public static final Block INVERTED_COPPER_PIPE = createPipe("inverted_copper_pipe", props -> new CopperPipeBlock(props, true), SoundType.COPPER, MapColor.COLOR_ORANGE, 0.25F, translateDesc("copper_pipe"), translateDesc("inverted"));
    /** Advanced copper item pipe block. */
    public static final Block ADVANCED_COPPER_PIPE = createPipe("advanced_copper_pipe", props -> new AdvancedCopperPipeBlock(props, false), SoundType.COPPER, MapColor.COLOR_ORANGE, 0.25F, translateDesc("advanced_copper_pipe"));
    /** Inverted advanced copper item pipe block. */
    public static final Block INVERTED_ADVANCED_COPPER_PIPE = createPipe("inverted_advanced_copper_pipe", props -> new AdvancedCopperPipeBlock(props, true), SoundType.COPPER, MapColor.COLOR_ORANGE, 0.25F, translateDesc("advanced_copper_pipe"), translateDesc("inverted"));
    /** Iron item pipe block. */
    public static final Block IRON_PIPE = createPipe("iron_pipe", IronPipeBlock::new, SoundType.COPPER, MapColor.METAL, 0.25F, translateDesc("iron_pipe"));
    /** Lapis item pipe block. */
    public static final Block LAPIS_PIPE = createPipe("lapis_pipe", LapisPipeBlock::new, SoundType.COPPER_BULB, MapColor.LAPIS, 0.25F, translateDesc("lapis_pipe"));
    /** Gold item pipe block. */
    public static final Block GOLDEN_PIPE = createPipe("golden_pipe", GoldenPipeBlock::new, SoundType.COPPER, MapColor.GOLD,0.25F, translateDesc("golden_pipe"));
    /** Diamond item pipe block. */
    public static final Block DIAMOND_PIPE = createPipe("diamond_pipe", DiamondPipeBlock::new, SoundType.COPPER_BULB, MapColor.DIAMOND, 0.25F, translateDesc("diamond_pipe"));
    /** Flint item pipe block. */
    public static final Block FLINT_PIPE = createPipe("flint_pipe", FlintPipeBlock::new, SoundType.DECORATED_POT, MapColor.COLOR_GRAY, 0.25F, translateDesc("flint_pipe"));
    /** Brick item pipe block. */
    public static final Block BRICK_PIPE = createPipe("brick_pipe", BrickPipeBlock::new, SoundType.DECORATED_POT, MapColor.COLOR_RED, 0.25F, translateDesc("brick_pipe"));
    /** Nether brick item pipe block. */
    public static final Block NETHER_BRICK_PIPE = createPipe("nether_brick_pipe", NetherBrickPipeBlock::new, SoundType.DECORATED_POT, MapColor.COLOR_RED, 0.25F, translateDesc("nether_brick_pipe"));
    /** Obsidian item pipe block. */
    public static final Block OBSIDIAN_PIPE = createPipe("obsidian_pipe", ObsidianPipeBlock::new, SoundType.DECORATED_POT, MapColor.COLOR_BLACK, 0.25F, translateDesc("obsidian_pipe"));
    /** Bone item pipe block. */
    public static final Block BONE_PIPE = createPipe("bone_pipe", BonePipeBlock::new, SoundType.BONE_BLOCK, MapColor.SAND, 0.25F, translateDesc("bone_pipe"));
    /** Networked routing pipe block. */
    public static final Block ROUTING_PIPE = createPipe("routing_pipe", NetworkedPipeBlock::new, SoundType.COPPER, MapColor.COLOR_BLACK, 0.25F, translateDesc("routing_pipe.a"), translateDesc("routing_pipe.b"));
    /** Networked provider pipe block. */
    public static final Block PROVIDER_PIPE = createPipe("provider_pipe", ProviderPipeBlock::new, SoundType.COPPER, MapColor.COLOR_BLACK, 0.25F, translateDesc("provider_pipe"));
    /** Networked request pipe block. */
    public static final Block REQUEST_PIPE = createPipe("request_pipe", RequestPipeBlock::new, SoundType.COPPER, MapColor.COLOR_BLACK, 0.25F, translateDesc("request_pipe"));
    /** Networked stocking pipe block. */
    public static final Block STOCKING_PIPE = createPipe("stocking_pipe", StockingPipeBlock::new, SoundType.COPPER, MapColor.COLOR_BLACK, 0.25F, translateDesc("stocking_pipe"));
    /** Networked matching pipe block. */
    public static final Block MATCHING_PIPE = createPipe("matching_pipe", MatchingPipeBlock::new, SoundType.COPPER, MapColor.COLOR_BLACK, 0.25F, translateDesc("matching_pipe"));
    /** Networked storage pipe block. */
    public static final Block STORAGE_PIPE = createPipe("storage_pipe", StoragePipeBlock::new, SoundType.COPPER, MapColor.COLOR_BLACK, 0.25F, translateDesc("storage_pipe.a"), translateDesc("storage_pipe.b"));
    /** Networked recipe pipe block. */
    public static final Block RECIPE_PIPE = createPipe("recipe_pipe", RecipePipeBlock::new, SoundType.COPPER, MapColor.COLOR_BLACK, 0.25F, translateDesc("recipe_pipe.a"), translateDesc("recipe_pipe.b"));
    /** Oak fluid pipe block. */
    public static final Block OAK_FLUID_PIPE = createWoodenFluidPipe("oak_fluid_pipe", MapColor.WOOD);
    /** Spruce fluid pipe block. */
    public static final Block SPRUCE_FLUID_PIPE = createWoodenFluidPipe("spruce_fluid_pipe", MapColor.PODZOL);
    /** Birch fluid pipe block. */
    public static final Block BIRCH_FLUID_PIPE = createWoodenFluidPipe("birch_fluid_pipe", MapColor.SAND);
    /** Jungle wood fluid pipe block. */
    public static final Block JUNGLE_FLUID_PIPE = createWoodenFluidPipe("jungle_fluid_pipe", MapColor.DIRT);
    /** Acacia fluid pipe block. */
    public static final Block ACACIA_FLUID_PIPE = createWoodenFluidPipe("acacia_fluid_pipe", MapColor.COLOR_ORANGE);
    /** Dark oak fluid pipe block. */
    public static final Block DARK_OAK_FLUID_PIPE = createWoodenFluidPipe("dark_oak_fluid_pipe", MapColor.COLOR_BROWN);
    /** Mangrove wood fluid pipe block. */
    public static final Block MANGROVE_FLUID_PIPE = createWoodenFluidPipe("mangrove_fluid_pipe", MapColor.COLOR_RED);
    /** Cherry wood fluid pipe block. */
    public static final Block CHERRY_FLUID_PIPE = createWoodenFluidPipe("cherry_fluid_pipe", MapColor.TERRACOTTA_WHITE);
    /** Pale oak fluid pipe block. */
    public static final Block PALE_OAK_FLUID_PIPE = createWoodenFluidPipe("pale_oak_fluid_pipe", MapColor.QUARTZ);
    /** Bamboo fluid pipe block. */
    public static final Block BAMBOO_FLUID_PIPE = createWoodenFluidPipe("bamboo_fluid_pipe", MapColor.COLOR_YELLOW);
    /** Crimson wood fluid pipe block. */
    public static final Block CRIMSON_FLUID_PIPE = createWoodenFluidPipe("crimson_fluid_pipe", MapColor.CRIMSON_STEM);
    /** Warped wood fluid pipe block. */
    public static final Block WARPED_FLUID_PIPE = createWoodenFluidPipe("warped_fluid_pipe", MapColor.WARPED_STEM);
    /** Copper fluid pipe block. */
    public static final Block COPPER_FLUID_PIPE = createPipe("copper_fluid_pipe", props -> new CopperFluidPipeBlock(props, false), SoundType.COPPER, MapColor.COLOR_ORANGE, 0.25F, translateDesc("copper_fluid_pipe"));
    /** Inverted copper fluid pipe block. */
    public static final Block INVERTED_COPPER_FLUID_PIPE = createPipe("inverted_copper_fluid_pipe", props -> new CopperFluidPipeBlock(props, true), SoundType.COPPER, MapColor.COLOR_ORANGE, 0.25F, translateDesc("copper_fluid_pipe"), translateDesc("inverted"));
    /** Advanced copper fluid pipe block. */
    public static final Block ADVANCED_COPPER_FLUID_PIPE = createPipe("advanced_copper_fluid_pipe", props -> new AdvancedCopperFluidPipeBlock(props, false), SoundType.COPPER, MapColor.COLOR_ORANGE, 0.25F, translateDesc("advanced_copper_fluid_pipe"));
    /** Inverted advanced copper fluid pipe block. */
    public static final Block INVERTED_ADVANCED_COPPER_FLUID_PIPE = createPipe("inverted_advanced_copper_fluid_pipe", props -> new AdvancedCopperFluidPipeBlock(props, true), SoundType.COPPER, MapColor.COLOR_ORANGE, 0.25F, translateDesc("advanced_copper_fluid_pipe"), translateDesc("inverted"));
    /** Iron fluid pipe block. */
    public static final Block IRON_FLUID_PIPE = createPipe("iron_fluid_pipe", IronFluidPipeBlock::new, SoundType.COPPER, MapColor.METAL, 0.25F, translateDesc("iron_fluid_pipe"));
    /** Lapis fluid pipe block. */
    public static final Block LAPIS_FLUID_PIPE = createPipe("lapis_fluid_pipe", LapisFluidPipeBlock::new, SoundType.COPPER_BULB, MapColor.LAPIS, 0.25F, translateDesc("lapis_fluid_pipe"));
    /** Diamond fluid pipe block. */
    public static final Block DIAMOND_FLUID_PIPE = createPipe("diamond_fluid_pipe", DiamondFluidPipeBlock::new, SoundType.COPPER_BULB, MapColor.DIAMOND, 0.25F, translateDesc("diamond_fluid_pipe"));
    /** Brick fluid pipe block. */
    public static final Block BRICK_FLUID_PIPE = createPipe("brick_fluid_pipe", BrickFluidPipeBlock::new, SoundType.DECORATED_POT, MapColor.COLOR_RED, 0.25F, translateDesc("brick_fluid_pipe"));
    /** Nether brick fluid pipe block. */
    public static final Block NETHER_BRICK_FLUID_PIPE = createPipe("nether_brick_fluid_pipe", NetherBrickFluidPipeBlock::new, SoundType.DECORATED_POT, MapColor.COLOR_RED, 0.25F, translateDesc("nether_brick_fluid_pipe"));
    /** Obsidian fluid pipe block. */
    public static final Block OBSIDIAN_FLUID_PIPE = createPipe("obsidian_fluid_pipe", ObsidianFluidPipeBlock::new, SoundType.DECORATED_POT, MapColor.COLOR_BLACK, 0.25F, translateDesc("obsidian_fluid_pipe"));

    // BLOCK ENTITIES
    /** Basic item pipe entity for pipes with round-robin distribution and no special capabilities. */
    public static final BlockEntityType<RoundRobinPipeEntity> BASIC_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(RoundRobinPipeEntity::new, OAK_PIPE, SPRUCE_PIPE, BIRCH_PIPE, JUNGLE_PIPE, ACACIA_PIPE, DARK_OAK_PIPE, MANGROVE_PIPE, CHERRY_PIPE, PALE_OAK_PIPE, BAMBOO_PIPE, CRIMSON_PIPE, WARPED_PIPE, BRICK_PIPE, NETHER_BRICK_PIPE);
    /** Golden item pipe entity. */
    public static final BlockEntityType<GoldenPipeEntity> GOLDEN_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(GoldenPipeEntity::new, GOLDEN_PIPE);
    /** Copper item pipe entity. */
    public static final BlockEntityType<CopperPipeEntity> COPPER_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(CopperPipeEntity::new, COPPER_PIPE, INVERTED_COPPER_PIPE);
    /** Iron item pipe entity. */
    public static final BlockEntityType<IronPipeEntity> IRON_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(IronPipeEntity::new, IRON_PIPE);
    /** Diamond item pipe entity. */
    public static final BlockEntityType<DiamondPipeEntity> DIAMOND_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(DiamondPipeEntity::new, DIAMOND_PIPE);
    /** Flint item pipe entity. */
    public static final BlockEntityType<FlintPipeEntity> FLINT_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(FlintPipeEntity::new, FLINT_PIPE);
    /** Lapis item pipe entity. */
    public static final BlockEntityType<LapisPipeEntity> LAPIS_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(LapisPipeEntity::new, LAPIS_PIPE);
    /** Obsidian item pipe entity. */
    public static final BlockEntityType<ObsidianPipeEntity> OBSIDIAN_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(ObsidianPipeEntity::new, OBSIDIAN_PIPE);
    /** Bone item pipe entity. */
    public static final BlockEntityType<BonePipeEntity> BONE_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(BonePipeEntity::new, BONE_PIPE);
    /** Networked routing pipe entity. */
    public static final BlockEntityType<RoutingPipeEntity> ROUTING_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(RoutingPipeEntity::new, ROUTING_PIPE);
    /** Networked provider pipe entity. */
    public static final BlockEntityType<ProviderPipeEntity> PROVIDER_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(ProviderPipeEntity::new, PROVIDER_PIPE);
    /** Networked request pipe entity. */
    public static final BlockEntityType<RequestPipeEntity> REQUEST_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(RequestPipeEntity::new, REQUEST_PIPE);
    /** Networked stocking pipe entity. */
    public static final BlockEntityType<StockingPipeEntity> STOCKING_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(StockingPipeEntity::new, STOCKING_PIPE);
    /** Networked matching pipe entity. */
    public static final BlockEntityType<MatchingPipeEntity> MATCHING_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(MatchingPipeEntity::new, MATCHING_PIPE);
    /** Networked storage pipe entity. */
    public static final BlockEntityType<StoragePipeEntity> STORAGE_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(StoragePipeEntity::new, STORAGE_PIPE);
    /** Networked recipe pipe entity. */
    public static final BlockEntityType<RecipePipeEntity> RECIPE_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(RecipePipeEntity::new, RECIPE_PIPE);
    /** Basic fluid pipe entity. */
    public static final BlockEntityType<FluidPipeEntity> FLUID_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(FluidPipeEntity::new, OAK_FLUID_PIPE, SPRUCE_FLUID_PIPE, BIRCH_FLUID_PIPE, JUNGLE_FLUID_PIPE, ACACIA_FLUID_PIPE, DARK_OAK_FLUID_PIPE, MANGROVE_FLUID_PIPE, CHERRY_FLUID_PIPE, PALE_OAK_FLUID_PIPE, BAMBOO_FLUID_PIPE, CRIMSON_FLUID_PIPE, WARPED_FLUID_PIPE, BRICK_FLUID_PIPE, NETHER_BRICK_FLUID_PIPE);
    /** Copper fluid pipe entity. */
    public static final BlockEntityType<CopperFluidPipeEntity> COPPER_FLUID_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(CopperFluidPipeEntity::new, COPPER_FLUID_PIPE, INVERTED_COPPER_FLUID_PIPE);
    /** Iron fluid pipe entity. */
    public static final BlockEntityType<IronFluidPipeEntity> IRON_FLUID_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(IronFluidPipeEntity::new, IRON_FLUID_PIPE);
    /** Lapis fluid pipe entity. */
    public static final BlockEntityType<LapisFluidPipeEntity> LAPIS_FLUID_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(LapisFluidPipeEntity::new, LAPIS_FLUID_PIPE);
    /** Diamond fluid pipe entity. */
    public static final BlockEntityType<DiamondFluidPipeEntity> DIAMOND_FLUID_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(DiamondFluidPipeEntity::new, DIAMOND_FLUID_PIPE);
    /** Obsidian fluid pipe entity. */
    public static final BlockEntityType<ObsidianFluidPipeEntity> OBSIDIAN_FLUID_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(ObsidianFluidPipeEntity::new, OBSIDIAN_FLUID_PIPE);
    /** Advanced copper item pipe entity. */
    public static final BlockEntityType<AdvancedCopperPipeEntity> ADVANCED_COPPER_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(AdvancedCopperPipeEntity::new, ADVANCED_COPPER_PIPE, INVERTED_ADVANCED_COPPER_PIPE);
    /** Advanced copper fluid pipe entity. */
    public static final BlockEntityType<AdvancedCopperFluidPipeEntity> ADVANCED_COPPER_FLUID_PIPE_ENTITY = Services.LOADER_SERVICE.createBlockEntityType(AdvancedCopperFluidPipeEntity::new, ADVANCED_COPPER_FLUID_PIPE, INVERTED_ADVANCED_COPPER_FLUID_PIPE);

    // ITEMS
    /** Pipe slicer item. */
    public static final Item PIPE_SLICER = createItem("pipe_slicer", Item::new, 1, false, translateDesc("pipe_slicer"));
    /** Tag label item. */
    public static final Item TAG_LABEL = createItem("tag_label", TagLabelItem::new, 64, false);
    /** Mod label item. */
    public static final Item MOD_LABEL = createItem("mod_label", ModLabelItem::new, 64, false);

    // DATA COMPONENTS
    /** Data component for tag and mod labels. */
    public static final DataComponentType<String> LABEL_COMPONENT = DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build();
    /** Resource key for tag and mod label components. */
    public static final ResourceKey<DataComponentType<?>> LABEL_COMPONENT_KEY = MiscUtil.makeKey(BuiltInRegistries.DATA_COMPONENT_TYPE.key(), "label");
    /** Data component for fluid metadata. */
    public static final DataComponentType<FluidWithData> FLUID_DATA_COMPONENT = DataComponentType.<FluidWithData>builder().persistent(FluidWithData.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(FluidWithData.CODEC)).build();
    /** Resource key for fluid metadata components. */
    public static final ResourceKey<DataComponentType<?>> FLUID_DATA_COMPONENT_KEY = MiscUtil.makeKey(BuiltInRegistries.DATA_COMPONENT_TYPE.key(), "fluid_data");

    // ADVANCEMENT TRIGGERS
    /** Trigger that fires when an item is requested from a network. */
    public static final RequestItemTrigger REQUEST_ITEM_TRIGGER = new RequestItemTrigger();

    // TAGS
    /** Tag for fluids that move quickly through pipes. */
    public static final TagKey<Fluid> THIN_FLUIDS = TagKey.create(Registries.FLUID, MiscUtil.identifier("thin"));
    /** Tag for fluids that move slowly through pipes. */
    public static final TagKey<Fluid> THICK_FLUIDS = TagKey.create(Registries.FLUID, MiscUtil.identifier("thick"));

    // SOUND EVENTS
    /** Sound that plays when a pipe ejects an item. */
    public static final SoundEvent PIPE_EJECT_SOUND = createSoundEvent("pipe_eject");
    /** Sound that plays when a player adjusts the direction of a pipe. */
    public static final SoundEvent PIPE_ADJUST_SOUND = createSoundEvent("pipe_adjust");
    /** Sound that plays when an obsidian pipe deletes an item. */
    public static final SoundEvent OBSIDIAN_PIPE_DESTROY_ITEM = createSoundEvent("obsidian_pipe_destroy_item");
    /** Sound that plays while an obsidian fluid pipe is deleting fluid. */
    public static final SoundEvent OBSIDIAN_FLUID_PIPE_GURGLE = createSoundEvent("obsidian_fluid_pipe_gurgle");

    // CREATIVE TABS
    /** Creative tab for Classic Pipes. */
    public static final CreativeModeTab PIPES_TAB = CreativeModeTab.builder(CreativeModeTab.Row.BOTTOM, 0).title(Component.translatable("itemGroup." + MOD_ID + ".pipes")).icon(() -> new ItemStack(COPPER_PIPE)).build();
    /** Resource key for Classic Pipes creative tab. */
    public static final ResourceKey<CreativeModeTab> PIPES_TAB_KEY = MiscUtil.makeKey(BuiltInRegistries.CREATIVE_MODE_TAB.key(), "pipes");

    // MENUS
    /** Diamond item pipe menu. */
    public static final MenuType<DiamondPipeMenu> DIAMOND_PIPE_MENU = Services.LOADER_SERVICE.createMenuType(DiamondPipeMenu::new, ClientBoundBoolPayload.STREAM_CODEC);
    /** Networked routing pipe menu. */
    public static final MenuType<RoutingPipeMenu> ROUTING_PIPE_MENU = Services.LOADER_SERVICE.createMenuType(RoutingPipeMenu::new, ClientBoundTwoBoolsPayload.STREAM_CODEC);
    /** Networked provider pipe menu. */
    public static final MenuType<ProviderPipeMenu> PROVIDER_PIPE_MENU = Services.LOADER_SERVICE.createMenuType(ProviderPipeMenu::new, ClientBoundTwoBoolsPayload.STREAM_CODEC);
    /** Networked request pipe and pipe slicer menu. */
    public static final MenuType<RequestMenu> REQUEST_MENU = Services.LOADER_SERVICE.createMenuType(RequestMenu::new, ClientBoundItemListPayload.STREAM_CODEC);
    /** Networked stocking pipe menu. */
    public static final MenuType<StockingPipeMenu> STOCKING_PIPE_MENU = Services.LOADER_SERVICE.createMenuType(StockingPipeMenu::new, ClientBoundTwoBoolsPayload.STREAM_CODEC);
    /** Networked matching pipe menu. */
    public static final MenuType<MatchingPipeMenu> MATCHING_PIPE_MENU = Services.LOADER_SERVICE.createMenuType(MatchingPipeMenu::new, ClientBoundBoolPayload.STREAM_CODEC);
    /** Networked storage pipe menu. */
    public static final MenuType<StoragePipeMenu> STORAGE_PIPE_MENU = Services.LOADER_SERVICE.createMenuType(StoragePipeMenu::new, ClientBoundThreeBoolsPayload.STREAM_CODEC);
    /** Networked recipe pipe menu. */
    public static final MenuType<RecipePipeMenu> RECIPE_PIPE_MENU = Services.LOADER_SERVICE.createMenuType(RecipePipeMenu::new, ClientBoundRecipePipePayload.STREAM_CODEC);
    /** Diamond fluid pipe menu. */
    public static final MenuType<DiamondFluidPipeMenu> DIAMOND_FLUID_PIPE_MENU = Services.LOADER_SERVICE.createSimpleMenuType(DiamondFluidPipeMenu::new);
    /** Advanced copper item pipe menu. */
    public static final MenuType<AdvancedCopperPipeMenu> ADVANCED_COPPER_PIPE_MENU = Services.LOADER_SERVICE.createMenuType(AdvancedCopperPipeMenu::new, ClientBoundBoolPayload.STREAM_CODEC);
    /** Advanced copper fluid pipe menu. */
    public static final MenuType<AdvancedCopperFluidPipeMenu> ADVANCED_COPPER_FLUID_PIPE_MENU = Services.LOADER_SERVICE.createSimpleMenuType(AdvancedCopperFluidPipeMenu::new);

    // STATISTICS
    /** Statistic tracking how many items a player has requested from a network. */
    public static final Identifier ITEMS_REQUESTED_STAT = MiscUtil.identifier("items_requested");

    private static Item createItem(String name, Function<Item.Properties, Item> factory, int stackSize, boolean fashionable, Component... lore) {
        // Initialise properties. ID must be set in the properties since 1.21.
        Item.Properties props = new Item.Properties().setId(MiscUtil.makeKey(Registries.ITEM, name));
        // Add stack size property.
        if (stackSize < 64) {
            props.stacksTo(stackSize);
        }
        // Add lore property if present.
        if (lore.length > 0) {
            props.component(DataComponents.LORE, new ItemLore(List.of(), Arrays.asList(lore)));
        }
        // Make item equippable on the player's head. Does not add right click functionality to place item on head, like the vanilla pumpkin.
        if (fashionable) {
            props.equippableUnswappable(EquipmentSlot.HEAD);
        }
        // Construct item.
        Item item = factory.apply(props);
        // Add to ID map to be passed to mod loader for registration.
        ITEMS.put(name, item);
        return item;
    }

    private static Block createBlock(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties props, Component... lore) {
        // Add ID to props and construct the block. ID must be set in the properties since 1.21.
        Block block = factory.apply(props.setId(MiscUtil.makeKey(Registries.BLOCK, name)));
        // Add to ID map to be passed to mod loader for registration.
        BLOCKS.put(name, block);
        // Create a block item corresponding to this block. All blocks in Classic Pipes currently are pipes, so all can be worn on the player's head.
        createItem(name, itemProps -> new BlockItem(block, itemProps), 64, true, lore);
        return block;
    }

    private static Block createPipe(String name, Function<BlockBehaviour.Properties, Block> factory, SoundType sound, MapColor mapColor, float hardness, Component... lore) {
        return createBlock(name, factory, BlockBehaviour.Properties.of().sound(sound).mapColor(mapColor).destroyTime(hardness).noOcclusion(), lore);
    }

    private static Block createWoodenPipe(String name, MapColor mapColor) {
        return createPipe(name, WoodenPipeBlock::new, SoundType.SCAFFOLDING, mapColor, 0.0F, translateDesc("wooden_pipe"));
    }

    private static Block createWoodenFluidPipe(String name, MapColor mapColor) {
        return createPipe(name, WoodenFluidPipeBlock::new, SoundType.SCAFFOLDING, mapColor, 0.0F, translateDesc("wooden_fluid_pipe"));
    }

    private static SoundEvent createSoundEvent(String name) {
        SoundEvent soundEvent = SoundEvent.createVariableRangeEvent(MiscUtil.identifier(name));
        // Add to ID map to be passed to mod loader for registration.
        SOUNDS.put(name, soundEvent);
        return soundEvent;
    }

    private static Component translateDesc(String desc) {
        return Component.translatable("item." + MOD_ID + "." + desc + ".desc").withStyle(ChatFormatting.GRAY);
    }

    /** Add custom statistics to the game. */
    public static void createStats() {
        Stats.CUSTOM.get(ITEMS_REQUESTED_STAT, StatFormatter.DEFAULT);
    }

}
