package fionathemortal.betterbiomeblend.common.cache;

import fionathemortal.betterbiomeblend.common.ColorSource;
import fionathemortal.betterbiomeblend.common.cache.Slice;
import fionathemortal.betterbiomeblend.common.cache.SliceCache;
import fionathemortal.betterbiomeblend.common.compat.CustomColorResolver;
import java.util.Arrays;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.ColorResolver;

public final class LocalCache {
    public static final Slice SENTINEL = new Slice(null, 0, 0, true);
    public final Thread owner;
    public ColorResolver lastColorResolver = null;
    public int lastColorType = 0;
    public Slice[] slices = new Slice[3];

    public LocalCache(Thread owner) {
        this.owner = owner;
        Arrays.fill(this.slices, SENTINEL);
    }

    public int getColorType(ColorResolver colorResolver) {
        int result;
        if (colorResolver == this.lastColorResolver) {
            result = this.lastColorType;
        } else if (colorResolver == BiomeColors.GRASS_COLOR_RESOLVER) {
            result = 0;
        } else if (colorResolver == BiomeColors.WATER_COLOR_RESOLVER) {
            result = 1;
        } else if (colorResolver == BiomeColors.FOLIAGE_COLOR_RESOLVER) {
            result = 2;
        } else {
            result = CustomColorResolver.getColorType(colorResolver);
            this.ensureColorTypeSupport(result);
        }
        return result;
    }

    public Slice getSlice(int sliceX, int sliceY, int sliceZ, int colorType) {
        Slice result = null;
        long key = SliceCache.getKey(sliceX, sliceY, sliceZ, colorType);
        Slice localSlice = this.slices[colorType];
        if (localSlice.key == key) {
            result = localSlice;
        }
        return result;
    }

    public void putSlice(ColorSource source, Slice slice, int colorType, ColorResolver colorResolver) {
        Slice prevSlice = this.slices[colorType];
        source.releaseSlice(prevSlice);
        this.ensureColorTypeSupport(colorType);
        this.slices[colorType] = slice;
        this.lastColorResolver = colorResolver;
        this.lastColorType = colorType;
    }

    private void ensureColorTypeSupport(int colorType) {
        if (colorType >= this.slices.length) {
            int oldLength = this.slices.length;
            this.slices = Arrays.copyOf(this.slices, colorType + 1);
            Arrays.fill(this.slices, oldLength, this.slices.length, SENTINEL);
        }
    }
}

