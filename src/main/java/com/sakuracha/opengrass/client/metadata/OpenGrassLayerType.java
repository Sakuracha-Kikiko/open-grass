package com.sakuracha.opengrass.client.metadata;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sakuracha.opengrass.OpenGrass;
import com.sakuracha.opengrass.client.OpenGrassData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import org.jetbrains.annotations.Nullable;

/**
 * Represents a layer type, which is a block that can be layered over another block (snow, moss, sculk, ...).
 *
 * <p>A layer type describes which block state is rendered as the layer, and which blocks count as that layer
 * when looking for neighbouring layers. Both are configurable through the layer type file:</p>
 * <ul>
 *     <li>{@code block}: the block the layer type is about, also used as the default match and for the render layer.
 *     It can be a block identifier ({@code minecraft:snow}) or a block state object in the 2.0.x format
 *     ({@code {"Name": "minecraft:glow_lichen", "Properties": {"down": "true"}}});</li>
 *     <li>{@code display}: the block state rendered as the layer, defaults to the state in {@code block};</li>
 *     <li>{@code match}: the blocks which count as this layer, either block identifiers, block states with
 *     properties (for example {@code minecraft:glow_lichen[down=true]}), {@code #tags}, or 2.0.x matcher objects
 *     ({@code {"block": "minecraft:glow_lichen", "properties": {"down": "true"}}}). A single value or a list is
 *     accepted; defaults to {@code block} only.</li>
 * </ul>
 *
 * <p>This accepts both the 1.5.x layer type format and the 2.0.x format used by LambdaBetterGrass, so resource
 * packs written for either version can be read.</p>
 *
 * @author LambdAurora, Sakuracha Kikiko
 */
public final class OpenGrassLayerType {
    private static final Map<String, RenderType> NAMED_RENDER_LAYERS = new HashMap<>();

    static {
        NAMED_RENDER_LAYERS.put("solid", RenderType.solid());
        NAMED_RENDER_LAYERS.put("cutout", RenderType.cutout());
        NAMED_RENDER_LAYERS.put("cutout_mipped", RenderType.cutoutMipped());
        NAMED_RENDER_LAYERS.put("translucent", RenderType.translucent());
        NAMED_RENDER_LAYERS.put("tripwire", RenderType.tripwire());
    }

    private final ResourceLocation id;
    private final Block block;
    private final BlockState displayState;
    private final Predicate<BlockState> matcher;
    private final String name;
    private final Set<RenderType> acceptedRenderLayers;
    private final @Nullable RenderType defaultRenderLayer;

    private OpenGrassLayerType(ResourceLocation id, Block block, BlockState displayState,
            Predicate<BlockState> matcher, Set<RenderType> acceptedRenderLayers, @Nullable RenderType defaultRenderLayer) {
        this.id = id;
        this.block = block;
        this.displayState = displayState;
        this.matcher = matcher;
        this.name = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
        this.acceptedRenderLayers = acceptedRenderLayers;
        this.defaultRenderLayer = defaultRenderLayer;
    }

    public ResourceLocation id() {
        return this.id;
    }

    public Block block() {
        return this.block;
    }

    /**
     * Returns the block state rendered as this layer.
     *
     * @return the display state
     */
    public BlockState displayState() {
        return this.displayState;
    }

    public String getName() {
        return this.name;
    }

    /**
     * Checks whether the given block state counts as this layer when looking for neighbouring layers.
     *
     * @param state the block state
     * @return {@code true} if the block state is part of this layer type
     */
    public boolean matches(BlockState state) {
        return this.matcher.test(state);
    }

    public @Nullable RenderType defaultRenderLayer() {
        return this.defaultRenderLayer;
    }

    /**
     * Returns the render type a block has to be rendered with so this layer can be rendered over it, or
     * {@code null} if the block is already rendered with a suitable render type.
     *
     * <p>The layer is emitted in the render type of the block it covers, so a block rendered as solid would
     * render the transparent parts of the layer texture as black.</p>
     *
     * @param currentRenderTypes the render types the covered block is currently rendered with
     * @return the render type to force, or {@code null} if none is needed
     */
    public @Nullable RenderType renderTypeFor(ChunkRenderTypeSet currentRenderTypes) {
        if (this.defaultRenderLayer == null || currentRenderTypes.contains(this.defaultRenderLayer)) {
            return null;
        }

        for (var renderType : this.acceptedRenderLayers) {
            if (currentRenderTypes.contains(renderType)) {
                return null;
            }
        }

        return this.defaultRenderLayer;
    }

    @SuppressWarnings("deprecation") // ItemBlockRenderTypes is the only API available before models are baked.
    public static void load(ResourceLocation resourceId, JsonObject json) {
        var path = resourceId.getPath();
        if (path.endsWith(".json")) {
            path = path.substring(0, path.length() - 5);
        }

        var id = ResourceLocation.fromNamespaceAndPath(resourceId.getNamespace(), path);

        if (!json.has("block")) {
            OpenGrass.LOGGER.warn("Invalid layer type {}, missing block entry.", id);
            return;
        }

        var blockState = parseBlockState(id, json.get("block"), "block");
        if (blockState == null) {
            return;
        }

        var block = blockState.getBlock();
        if (block == Blocks.AIR) {
            OpenGrass.LOGGER.debug("Ignoring layer type {} as its block is air.", id);
            return;
        }

        var displayState = parseDisplayState(id, blockState, json);
        var matcher = parseMatcher(id, block, json);

        var accepted = new HashSet<RenderType>();
        RenderType defaultRenderLayer = null;

        if (json.has("render_layer")) {
            var renderLayer = json.getAsJsonObject("render_layer");

            if (renderLayer.has("accepted")) {
                for (var element : renderLayer.getAsJsonArray("accepted")) {
                    var type = NAMED_RENDER_LAYERS.get(element.getAsString());
                    if (type != null) {
                        accepted.add(type);
                    } else {
                        OpenGrass.LOGGER.warn("Failed to find accepted render layer {} for layer type {}.", element.getAsString(), id);
                    }
                }
            }

            if (renderLayer.has("default")) {
                defaultRenderLayer = NAMED_RENDER_LAYERS.get(renderLayer.get("default").getAsString());
                if (defaultRenderLayer == null) {
                    OpenGrass.LOGGER.warn("Failed to find default render layer {} for layer type {}.", renderLayer.get("default").getAsString(), id);
                }
            }
        } else {
            // 2.0.x layer types have no render_layer entry because upstream renders every layer in its own
            // render type. This port emits layer quads into the host block's render type instead, so infer
            // the hint from the display state: a transparent layer still needs an alpha-tested host.
            var inferred = ItemBlockRenderTypes.getChunkRenderType(displayState);
            if (isLayerRenderType(inferred)) {
                defaultRenderLayer = inferred;
                accepted.add(RenderType.cutout());
                accepted.add(RenderType.cutoutMipped());
                accepted.add(RenderType.translucent());
                accepted.add(RenderType.tripwire());
            }
        }

        OpenGrassData.layerTypes().add(new OpenGrassLayerType(id, block, displayState, matcher, accepted, defaultRenderLayer));
    }

    private static boolean isLayerRenderType(RenderType type) {
        return type == RenderType.cutout() || type == RenderType.cutoutMipped()
                || type == RenderType.translucent() || type == RenderType.tripwire();
    }

    private static BlockState parseDisplayState(ResourceLocation id, BlockState fallback, JsonObject json) {
        if (!json.has("display")) {
            return fallback;
        }

        var displayState = parseBlockState(id, json.get("display"), "display");
        if (displayState != null) {
            return displayState;
        }

        OpenGrass.LOGGER.warn("Falling back to {} for the display state of layer type {}.", fallback, id);
        return fallback;
    }

    private static @Nullable BlockState parseBlockState(ResourceLocation id, JsonElement element, String field) {
        var value = stateString(id, element, field);
        if (value == null) {
            OpenGrass.LOGGER.warn("Invalid {} state in layer type {}.", field, id);
            return null;
        }

        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), value, false).blockState();
        } catch (CommandSyntaxException e) {
            OpenGrass.LOGGER.warn("Cannot parse the {} state '{}' of layer type {}: {}", field, value, id, e.getMessage());
            return null;
        }
    }

    /**
     * Turns a layer type state entry into a string accepted by {@link BlockStateParser}.
     *
     * <p>Both the 1.5.x string form ({@code minecraft:oak_fence[waterlogged=false]}) and the 2.0.x object form
     * ({@code {"Name": "minecraft:glow_lichen", "Properties": {"down": "true"}}}) are accepted. The lower-case
     * variants are accepted as well, mostly to be forgiving about hand-written files.</p>
     */
    private static @Nullable String stateString(ResourceLocation id, JsonElement element, String field) {
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }

        if (!element.isJsonObject()) {
            OpenGrass.LOGGER.warn("Invalid {} entry in layer type {}, expected a string or an object.", field, id);
            return null;
        }

        var object = element.getAsJsonObject();
        var name = getString(object, "Name", "name");
        if (name == null) {
            OpenGrass.LOGGER.warn("Invalid {} object in layer type {}, missing Name.", field, id);
            return null;
        }

        return appendProperties(id, name, object, "Properties", "properties", field);
    }

    /**
     * Converts a 2.0.x matcher entry to the string form already understood by {@link #parseMatcher}.
     * A matcher object only checks the properties it lists, which is exactly the subset matching done below.
     */
    private static @Nullable String matcherString(ResourceLocation id, JsonElement element) {
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }

        if (!element.isJsonObject()) {
            OpenGrass.LOGGER.warn("Invalid match entry in layer type {}, expected a string or an object.", id);
            return null;
        }

        var object = element.getAsJsonObject();
        var block = getString(object, "block", "Block");
        if (block == null) {
            OpenGrass.LOGGER.warn("Invalid match object in layer type {}, missing block.", id);
            return null;
        }

        return appendProperties(id, block, object, "properties", "Properties", "match");
    }

    private static @Nullable String appendProperties(ResourceLocation id, String block, JsonObject object,
            String primary, String fallback, String field) {
        var element = object.get(primary);
        if (element == null) {
            element = object.get(fallback);
        }

        if (element == null) {
            return block;
        }

        if (!element.isJsonObject()) {
            OpenGrass.LOGGER.warn("Invalid {} properties in layer type {}, expected an object.", field, id);
            return null;
        }

        var properties = element.getAsJsonObject();
        if (properties.isEmpty()) {
            return block;
        }

        var parts = new ArrayList<String>();
        for (var entry : properties.entrySet()) {
            if (!entry.getValue().isJsonPrimitive()) {
                OpenGrass.LOGGER.warn("Invalid {} property '{}' in layer type {}, expected a primitive value.",
                        field, entry.getKey(), id);
                return null;
            }

            parts.add(entry.getKey() + "=" + entry.getValue().getAsString());
        }

        return block + "[" + String.join(",", parts) + "]";
    }

    private static @Nullable String getString(JsonObject object, String primary, String fallback) {
        var element = object.get(primary);
        if (element == null) {
            element = object.get(fallback);
        }

        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static Predicate<BlockState> parseMatcher(ResourceLocation id, Block block, JsonObject json) {
        if (!json.has("match")) {
            return state -> state.getBlock() == block;
        }

        var values = new ArrayList<String>();
        var element = json.get("match");
        if (element.isJsonArray()) {
            for (var entry : element.getAsJsonArray()) {
                var value = matcherString(id, entry);
                if (value != null) {
                    values.add(value);
                }
            }
        } else {
            var value = matcherString(id, element);
            if (value != null) {
                values.add(value);
            }
        }

        var matchers = new ArrayList<Predicate<BlockState>>();
        for (var value : values) {
            if (value.startsWith("#")) {
                var tagId = ResourceLocation.tryParse(value.substring(1));
                if (tagId == null) {
                    OpenGrass.LOGGER.warn("Invalid tag '{}' in the match list of layer type {}.", value, id);
                    continue;
                }

                var tag = TagKey.create(Registries.BLOCK, tagId);
                matchers.add(state -> state.is(tag));
            } else {
                var propertiesStart = value.indexOf('[');
                var blockValue = propertiesStart >= 0 ? value.substring(0, propertiesStart) : value;
                var otherId = ResourceLocation.tryParse(blockValue);
                var other = otherId != null ? BuiltInRegistries.BLOCK.getOptional(otherId).orElse(null) : null;
                if (other == null || other == Blocks.AIR) {
                    OpenGrass.LOGGER.warn("Unknown block '{}' in the match list of layer type {}.", value, id);
                    continue;
                }

                if (propertiesStart < 0) {
                    matchers.add(state -> state.getBlock() == other);
                    continue;
                }

                var propertyMatchers = new ArrayList<Predicate<BlockState>>();
                var propertiesEnd = value.endsWith("]") ? value.length() - 1 : value.length();
                boolean valid = true;
                for (var propertyEntry : value.substring(propertiesStart + 1, propertiesEnd).split(",")) {
                    var parts = propertyEntry.split("=", 2);
                    if (parts.length != 2) {
                        OpenGrass.LOGGER.warn("Invalid property '{}' in the match list of layer type {}.", propertyEntry, id);
                        valid = false;
                        break;
                    }

                    var property = other.getStateDefinition().getProperty(parts[0]);
                    if (property == null || property.getValue(parts[1]).isEmpty()) {
                        OpenGrass.LOGGER.warn("Unknown property '{}' in the match list of layer type {}.", propertyEntry, id);
                        valid = false;
                        break;
                    }

                    propertyMatchers.add(state -> state.getBlock() == other && hasProperty(state, property, parts[1]));
                }

                if (!valid) {
                    continue;
                }

                var entryMatchers = List.copyOf(propertyMatchers);
                matchers.add(state -> {
                    for (var predicate : entryMatchers) {
                        if (!predicate.test(state)) {
                            return false;
                        }
                    }

                    return true;
                });
            }
        }

        if (matchers.isEmpty()) {
            return state -> state.getBlock() == block;
        }

        var predicates = List.copyOf(matchers);
        return state -> {
            for (var predicate : predicates) {
                if (predicate.test(state)) {
                    return true;
                }
            }

            return false;
        };
    }

    private static <T extends Comparable<T>> boolean hasProperty(BlockState state, Property<T> property, String value) {
        var parsed = property.getValue(value);
        return parsed.isPresent() && parsed.get().equals(state.getValue(property));
    }

    public static @Nullable OpenGrassLayerType fromName(String name) {
        for (var type : OpenGrassData.layerTypes()) {
            if (type.name.equals(name)) {
                return type;
            }
        }

        return null;
    }
}
