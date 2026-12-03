package com.sakuracha.opengrass.client.model;

import com.sakuracha.opengrass.Config;
import com.sakuracha.opengrass.client.OpenGrassData;
import com.sakuracha.opengrass.client.metadata.OpenGrassCompiledLayerMetadata;
import com.sakuracha.opengrass.client.util.LayeredBlockUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

/**
 * Renders an extra layer over a block, such as snow over a grass block.
 *
 * @author LambdAurora, Sakuracha Kikiko
 */
public final class OpenGrassLayerBakedModel extends BakedModelWrapper<BakedModel> {

    private final List<OpenGrassCompiledLayerMetadata> metadatas;
    public OpenGrassLayerBakedModel(BakedModel originalModel, List<OpenGrassCompiledLayerMetadata> metadatas) {
        super(originalModel);
        this.metadatas = List.copyOf(metadatas);
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        if (state != null && this.hasVisibleLayer(state, data)) {
            var context = data.get(OpenGrassData.BLOCK_CONTEXT);
            if (context != null) {
                var offset = state.getOffset(context.level(), context.pos());
                if (offset.x != 0.0D || offset.y != 0.0D || offset.z != 0.0D) {
                    return TriState.FALSE;
                }
            }
            return TriState.TRUE;
        }
        return super.useAmbientOcclusion(state, data, renderType);
    }

    private boolean hasVisibleLayer(BlockState state, ModelData data) {
        if (this.metadatas.isEmpty() || !Config.betterSnow()) {
            return false;
        }
        var context = data.get(OpenGrassData.BLOCK_CONTEXT);
        if (context == null) {
            return false;
        }
        for (var metadata : this.metadatas) {
            if (LayeredBlockUtils.getNearbyLayeredBlocks(
                    context.level(), context.pos(), metadata.layerType(), state.getBlock(), false) > 1) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        // The layer models need the world and position to figure out whether a layer should be drawn,
        // and this wrapper can be the outermost one for layer states (such as fences or carpets).
        return super.getModelData(level, pos, state, data).derive()
                .with(OpenGrassData.BLOCK_CONTEXT, new OpenGrassData.BlockContext(level, pos))
                .build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
            ModelData data, @Nullable RenderType renderType) {
        var base = super.getQuads(state, side, rand, data, renderType);
        if (state == null || !Config.betterSnow()) {
            return base;
        }

        var context = data.get(OpenGrassData.BLOCK_CONTEXT);
        if (context == null) {
            return base;
        }

        var level = context.level();
        var pos = context.pos();
        var modelOffset = state.getOffset(level, pos);

        for (var metadata : this.metadatas) {
            if (LayeredBlockUtils.getNearbyLayeredBlocks(level, pos, metadata.layerType(), state.getBlock(), false) <= 1) {
                continue;
            }

            var layerModel = metadata.layerModel();
            var alternateModel = metadata.alternateModel();
            boolean layer = layerModel != null && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);

            if (!layer && alternateModel == null) {
                continue;
            }

            var result = new ArrayList<BakedQuad>();
            if (layer && side != null) {
                // The layer is the model of a block state of the game, so it has to be queried with its own state.
                // A null render type is passed on purpose: the layer is emitted in the render types of the block it
                // covers, while models such as multipart ones filter their quads on the render type they support.
                var layerState = metadata.layerType().displayState();
                var culled = layerModel.getQuads(layerState, side, rand, ModelData.EMPTY, null);
                result.addAll(OpenGrassQuadUtil.prepareLayerQuads(culled, modelOffset, false));

                // Horizontal layer faces (the snow cap, for example) are usually unculled, so they only show
                // up in the null-direction pass. Vanilla computes ambient occlusion for that pass without a
                // direction and can shade such a face almost black. Emit the top face in the UP pass instead,
                // where the AO samples use the correct direction.
                if (culled.isEmpty() && side == Direction.UP && level.getBlockState(pos.above()).isAir()) {
                    var horizontals = new ArrayList<BakedQuad>();
                    for (var quad : layerModel.getQuads(layerState, null, rand, ModelData.EMPTY, null)) {
                        if (isHorizontalQuad(quad)) {
                            horizontals.add(quad);
                        }
                    }
                    if (!horizontals.isEmpty()) {
                        var topY = Float.NEGATIVE_INFINITY;
                        for (var quad : horizontals) {
                            topY = Math.max(topY, quadY(quad));
                        }
                        var top = new ArrayList<BakedQuad>();
                        for (var quad : horizontals) {
                            if (Math.abs(quadY(quad) - topY) < 1.0E-4F) {
                                top.add(withDirection(quad, Direction.UP));
                            }
                        }
                        var shifted = modelOffset.x != 0.0D || modelOffset.y != 0.0D || modelOffset.z != 0.0D;
                        List<BakedQuad> prepared;
                        if (shifted && state.is(Blocks.SHORT_GRASS)) {
                            var split = new ArrayList<BakedQuad>();
                            for (var quad : top) {
                                split.addAll(splitTop(quad, 4));
                            }
                            prepared = OpenGrassQuadUtil.prepareLayerQuads(split, modelOffset, true);
                        } else {
                            prepared = OpenGrassQuadUtil.prepareLayerQuads(top, modelOffset, shifted);
                        }
                        result.addAll(prepared);
                    }
                }
            } else if (layer) {
                // The host block's occlusion shape must not cull a layer face when the neighbour has no
                // layer of its own to cover the boundary: next to a fence (or another non-full block)
                // the host face is culled, and without this rescue the layer would leave a hole through
                // which the grey host side is visible. The unculled pass is never face-culled.
                var layerState = metadata.layerType().displayState();
                var all = new ArrayList<BakedQuad>();
                var nullQuads = layerModel.getQuads(layerState, null, rand, ModelData.EMPTY, null);
                for (var quad : nullQuads) {
                    // Horizontal faces are emitted in the UP pass so that their ambient occlusion gets a
                    // direction. Keep only the unculled vertical faces here (glow lichen, for example).
                    if (!isHorizontalQuad(quad)) {
                        all.add(quad);
                    }
                }
                for (var direction : Direction.values()) {
                    if (!direction.getAxis().isHorizontal()) {
                        continue;
                    }
                    var neighbourPos = pos.relative(direction);
                    var neighbourHasLayer = metadata.layerType().matches(level.getBlockState(neighbourPos))
                            || metadata.layerType().matches(level.getBlockState(neighbourPos.above()));
                    if (!neighbourHasLayer
                            && !Block.shouldRenderFace(state, level, pos, direction, neighbourPos)) {
                        all.addAll(layerModel.getQuads(layerState, direction, rand, ModelData.EMPTY, null));
                    }
                }
                result.addAll(OpenGrassQuadUtil.prepareLayerQuads(all, modelOffset, false));
            }

            if (alternateModel != null) {
                // The same reasoning as above applies to the alternate model: its end faces are culled by the
                // host state's occlusion shape, but there is no neighbour model covering them.
                if (side == null) {
                    var all = new ArrayList<BakedQuad>();
                    all.addAll(alternateModel.getQuads(state, null, rand, data, renderType));
                    for (var direction : Direction.values()) {
                        all.addAll(alternateModel.getQuads(state, direction, rand, data, renderType));
                    }
                    result.addAll(all);
                }
                return result;
            }

            result.addAll(OpenGrassQuadUtil.translate(base, metadata.offset()));
            return result;
        }

        return base;
    }

    private static boolean isHorizontalQuad(BakedQuad quad) {
        var vertices = quad.getVertices();
        var y = Float.intBitsToFloat(vertices[1]);
        for (var vertex = 1; vertex < 4; vertex++) {
            if (Math.abs(Float.intBitsToFloat(vertices[vertex * 8 + 1]) - y) > 1.0E-4F) {
                return false;
            }
        }
        return true;
    }

    private static BakedQuad withDirection(BakedQuad quad, Direction direction) {
        return new BakedQuad(quad.getVertices(), quad.getTintIndex(), direction, quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    private static float quadY(BakedQuad quad) {
        return Float.intBitsToFloat(quad.getVertices()[1]);
    }

    private static List<BakedQuad> splitTop(BakedQuad quad, int size) {
        var vertices = quad.getVertices();
        var xs = new float[4];
        var zs = new float[4];
        var us = new float[4];
        var vs = new float[4];
        float minX = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        float minU = Float.POSITIVE_INFINITY;
        float maxU = Float.NEGATIVE_INFINITY;
        float minV = Float.POSITIVE_INFINITY;
        float maxV = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; i++) {
            xs[i] = Float.intBitsToFloat(vertices[i * 8]);
            zs[i] = Float.intBitsToFloat(vertices[i * 8 + 2]);
            us[i] = Float.intBitsToFloat(vertices[i * 8 + 4]);
            vs[i] = Float.intBitsToFloat(vertices[i * 8 + 5]);
            minX = Math.min(minX, xs[i]);
            maxX = Math.max(maxX, xs[i]);
            minZ = Math.min(minZ, zs[i]);
            maxZ = Math.max(maxZ, zs[i]);
            minU = Math.min(minU, us[i]);
            maxU = Math.max(maxU, us[i]);
            minV = Math.min(minV, vs[i]);
            maxV = Math.max(maxV, vs[i]);
        }
        float spanX = maxX - minX;
        float spanZ = maxZ - minZ;
        if (spanX < 1.0E-5F || spanZ < 1.0E-5F) {
            return List.of(quad);
        }
        var result = new ArrayList<BakedQuad>(size * size);
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                int[] split = new int[32];
                for (int k = 0; k < 4; k++) {
                    float sx = (xs[k] - minX) / spanX;
                    float sz = (zs[k] - minZ) / spanZ;
                    split[k * 8] = Float.floatToRawIntBits(minX + (i + sx) / size * spanX);
                    split[k * 8 + 1] = vertices[k * 8 + 1];
                    split[k * 8 + 2] = Float.floatToRawIntBits(minZ + (j + sz) / size * spanZ);
                    split[k * 8 + 3] = vertices[k * 8 + 3];
                    split[k * 8 + 4] = Float.floatToRawIntBits(minU + (i + sx) / size * (maxU - minU));
                    split[k * 8 + 5] = Float.floatToRawIntBits(minV + (j + sz) / size * (maxV - minV));
                    split[k * 8 + 6] = vertices[k * 8 + 6];
                    split[k * 8 + 7] = vertices[k * 8 + 7];
                }
                result.add(new BakedQuad(split, 1 + j * size + i, Direction.UP, quad.getSprite(), quad.isShade(), false));
            }
        }
        return result;
    }
}
