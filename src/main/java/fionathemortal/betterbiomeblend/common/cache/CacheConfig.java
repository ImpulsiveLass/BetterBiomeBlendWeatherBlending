package fionathemortal.betterbiomeblend.common.cache;

public final class CacheConfig {
    public final int sampleSizeLog2;
    public final int sampleSize;
    public final int sliceSizeLog2;
    public final int sliceSize;
    public final int offset;
    public final int perimeter;

    public CacheConfig(int sliceSizeLog2, int sampleSizeLog2, int baseOffset, int perimeter) {
        this.sampleSizeLog2 = sampleSizeLog2;
        this.sampleSize = 1 << sampleSizeLog2;
        this.sliceSizeLog2 = sliceSizeLog2;
        this.sliceSize = 1 << sliceSizeLog2;
        this.offset = baseOffset;
        this.perimeter = perimeter;
    }

    public int floorBlockToSample(int block) {
        return block - this.offset >> this.sampleSizeLog2;
    }

    public int ceilBlockToSample(int block) {
        return this.floorBlockToSample(block + this.sampleSize - 1);
    }

    public int floorSampleToSlice(int sample) {
        int result = sample >> this.sliceSizeLog2;
        return result;
    }

    public int ceilSampleToSlice(int sample) {
        return this.floorSampleToSlice(sample + this.sliceSize - 1);
    }

    public int floorBlockToSlice(int block) {
        int sample = this.floorBlockToSample(block);
        int result = this.floorSampleToSlice(sample);
        return result;
    }

    public int ceilBlockToSlice(int block) {
        int sample = this.ceilBlockToSample(block);
        int result = this.ceilSampleToSlice(sample);
        return result;
    }

    public int getSampleFromSlice(int slice) {
        int result = slice << this.sliceSizeLog2;
        return result;
    }
}

