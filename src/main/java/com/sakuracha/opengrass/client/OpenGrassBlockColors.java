package com.sakuracha.opengrass.client;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * Shades the fake snow cap that Open Grass adds below short grass.
 *
 * <p>The cap is split into a small grid by {@code OpenGrassLayerBakedModel}; each cell carries a tint index
 * greater than zero. The vanilla and Sodium terrain renderers do not read vertex colours from a
 * {@code BakedQuad}, but they do apply a block colour when the tint index is set, so this is the only
 * channel that works consistently on both renderers.</p>
 */
public final class OpenGrassBlockColors {
    private OpenGrassBlockColors() {}

    public static void register(RegisterColorHandlersEvent.Block event) {
        event.register(OpenGrassBlockColors::getColor, Blocks.SHORT_GRASS);
    }

    private static int getColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int tintIndex) {
        if (tintIndex <= 0) {
            if (level == null || pos == null) {
                return -1;
            }
            return BiomeColors.getAverageGrassColor(level, pos);
        }

        if (level == null || pos == null) {
            return 0xFFFFFF;
        }

        int index = tintIndex - 1;
        int x = index & 3;
        int z = index >> 2;
        int dx = x < 2 ? -1 : 1;
        int dz = z < 2 ? -1 : 1;
        int occluders = 0;
        // The cap replaces the top face of the host block, so its neighbours live in the
        // host's own layer. A 10% step keeps the cell shading close to the soft vanilla
        // ambient occlusion of a real snow layer instead of producing a hard dark patch.
        BlockPos side = pos.offset(dx, 0, 0);
        BlockPos front = pos.offset(0, 0, dz);
        BlockPos corner = pos.offset(dx, 0, dz);
        if (level.getBlockState(side).isSolidRender(level, side)) {
            occluders++;
        }
        if (level.getBlockState(front).isSolidRender(level, front)) {
            occluders++;
        }
        if (level.getBlockState(corner).isSolidRender(level, corner)) {
            occluders++;
        }

        float brightness = 1.0F - 0.1F * occluders;
        int value = Math.round(255.0F * brightness);

        return value << 16 | value << 8 | value;
    }
}
