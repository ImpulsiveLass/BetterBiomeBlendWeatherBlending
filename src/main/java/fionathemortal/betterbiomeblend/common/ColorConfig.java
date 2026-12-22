package fionathemortal.betterbiomeblend.common;

import fionathemortal.betterbiomeblend.BetterBiomeBlendClient;
import fionathemortal.betterbiomeblend.common.cache.CacheConfig;

public final class ColorConfig {
    public static final ColorConfig[] blendConfigs = new ColorConfig[]{new ColorConfig(0, 4, 0, 0), new ColorConfig(1, 4, 0, 0), new ColorConfig(2, 3, 1, 0), new ColorConfig(3, 3, 1, 1), new ColorConfig(4, 3, 1, 0), new ColorConfig(5, 3, 1, 1), new ColorConfig(6, 2, 2, 2), new ColorConfig(7, 2, 2, 2), new ColorConfig(8, 2, 2, 0), new ColorConfig(9, 2, 2, 2), new ColorConfig(10, 2, 2, 2), new ColorConfig(11, 2, 2, 2), new ColorConfig(12, 2, 2, 0), new ColorConfig(13, 2, 2, 2), new ColorConfig(14, 2, 2, 2)};
    public final int blendRadius;
    public final int blendDim;
    public final int sampleSizeLog2;
    public final int sampleSize;
    public final int sliceSizeLog2;
    public final int sliceSize;
    public final int baseOffset;

    public ColorConfig(int blendRadius, int sliceSizeLog2, int sampleSizeLog2, int baseOffset) {
        this.blendRadius = blendRadius;
        this.blendDim = 2 * blendRadius + 1;
        this.sampleSizeLog2 = sampleSizeLog2;
        this.sampleSize = 1 << sampleSizeLog2;
        this.sliceSizeLog2 = sliceSizeLog2;
        this.sliceSize = 1 << sliceSizeLog2;
        this.baseOffset = baseOffset;
    }

    public static ColorConfig getCurrentConfig() {
        int blendRadius = BetterBiomeBlendClient.getBlendRadiusSetting();
        ColorConfig result = blendRadius >= 0 && blendRadius < blendConfigs.length ? blendConfigs[blendRadius] : blendConfigs[blendConfigs.length - 1];
        return result;
    }

    public CacheConfig getSourceConfig() {
        CacheConfig result = new CacheConfig(this.sliceSizeLog2, this.sampleSizeLog2, this.baseOffset, 2);
        return result;
    }

    public CacheConfig getResultConfig() {
        CacheConfig result = new CacheConfig(4, 0, 0, this.blendRadius + 2);
        return result;
    }

    public int floorBlockToSample(int block) {
        int result = block - this.baseOffset >> this.sampleSizeLog2;
        return result;
    }

    public int ceilBlockToSample(int block) {
        return this.floorBlockToSample(block + this.sampleSize - 1);
    }

    public int getBlockFromSample(int sample) {
        int result = (sample << this.sampleSizeLog2) + this.baseOffset;
        return result;
    }

    public int getSampleFromSlice(int slice) {
        int result = slice << this.sliceSizeLog2;
        return result;
    }

    public int getSliceFromSample(int sample) {
        int result = sample >> this.sliceSizeLog2;
        return result;
    }
}

