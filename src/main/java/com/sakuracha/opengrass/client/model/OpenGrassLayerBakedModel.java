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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

/**
 * Renders an extra layer over a block, such as snow over a grass block.
 *
 * @author LambdAurora, Sakuracha Kikiko
 */
public final class OpenGrassLayerBakedModel extends BakedModelWrapper<BakedModel> {
    /** Temporary test switch: restore the per-side layer query that lets the host occlusion cull side faces. */

    private final List<OpenGrassCompiledLayerMetadata> metadatas;

    public OpenGrassLayerBakedModel(BakedModel originalModel, List<OpenGrassCompiledLayerMetadata> metadatas) {
        super(originalModel);
        this.metadatas = List.copyOf(metadatas);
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
                result.addAll(OpenGrassQuadUtil.prepareLayerQuads(
                        layerModel.getQuads(metadata.layerType().displayState(), side, rand, ModelData.EMPTY, null),
                        state.getOffset(level, pos)));
            } else if (layer) {
                // The host block's occlusion shape must not cull a layer face when the neighbour has no
                // layer of its own to cover the boundary: next to a fence (or another non-full block)
                // the host face is culled, and without this rescue the layer would leave a hole through
                // which the grey host side is visible. The unculled pass is never face-culled.
                var layerState = metadata.layerType().displayState();
                var all = new ArrayList<BakedQuad>();
                all.addAll(layerModel.getQuads(layerState, null, rand, ModelData.EMPTY, null));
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
                result.addAll(OpenGrassQuadUtil.prepareLayerQuads(all, state.getOffset(level, pos)));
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
}
