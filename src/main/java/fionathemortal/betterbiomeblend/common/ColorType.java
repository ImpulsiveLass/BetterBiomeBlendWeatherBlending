package fionathemortal.betterbiomeblend.common;

import fionathemortal.betterbiomeblend.common.compat.CustomColorResolver;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.ColorResolver;

public final class ColorType {
    public static final int GRASS = 0;
    public static final int WATER = 1;
    public static final int FOLIAGE = 2;
    public static final int FIRST = 0;
    public static final int LAST = 2;

    public static int getColorTypeFromResolver(ColorResolver resolver) {
        int result = resolver == BiomeColors.GRASS_COLOR_RESOLVER ? 0 : (resolver == BiomeColors.WATER_COLOR_RESOLVER ? 1 : (resolver == BiomeColors.FOLIAGE_COLOR_RESOLVER ? 2 : CustomColorResolver.getColorType(resolver)));
        return result;
    }
}

