package fionathemortal.betterbiomeblend.common.cache;

import fionathemortal.betterbiomeblend.common.ColorConfig;
import fionathemortal.betterbiomeblend.common.cache.CacheConfig;
import fionathemortal.betterbiomeblend.common.cache.LocalCache;
import fionathemortal.betterbiomeblend.common.cache.LocalCacheList;
import fionathemortal.betterbiomeblend.common.cache.Slice;
import fionathemortal.betterbiomeblend.common.util.Array3i;
import fionathemortal.betterbiomeblend.common.util.Util;
import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Stack;
import java.util.concurrent.locks.ReentrantLock;

public final class SliceCache {
    public static final long INVALID_KEY = -1L;
    private static final int KEY_X_POS_BITS = 22;
    private static final int KEY_Z_POS_BITS = 22;
    private static final int KEY_Y_POS_BITS = 8;
    private static final int KEY_H_POS_BITS = 44;
    private static final int KEY_POS_BITS = 52;
    private static final int KEY_COLOR_TYPE_BITS = 12;
    private static final int INVALIDATION_TICK_COUNT_LOG2 = 12;
    private static final int INVALIDATION_TICK_MASK = Util.lowerBitMask32(12);
    public final ColorConfig colorConfig;
    public final CacheConfig cacheConfig;
    private final ReentrantLock lock = new ReentrantLock();
    private final Long2ObjectLinkedOpenHashMap<Slice> blockSliceHash;
    private final Long2ObjectLinkedOpenHashMap<Slice> solidSliceHash;
    private final Stack<Slice> freeBlockSlices = new Stack();
    private final Stack<Slice> freeSolidSlices = new Stack();
    private final Long2ObjectOpenHashMap<Slice> invalidationHash = new Long2ObjectOpenHashMap();
    private final long[] invalidationTicks = new long[4096];
    private final LocalCacheList localCaches;
    private volatile long genTick = 0L;
    private boolean destroyed = false;

    public SliceCache(ColorConfig colorConfig, CacheConfig cacheConfig, int blockSliceCount, int solidSliceCount, LocalCacheList localCaches) {
        this.colorConfig = colorConfig;
        this.cacheConfig = cacheConfig;
        this.localCaches = localCaches;
        this.blockSliceHash = new Long2ObjectLinkedOpenHashMap(blockSliceCount);
        this.solidSliceHash = new Long2ObjectLinkedOpenHashMap(solidSliceCount);
        this.allocSlices(this.freeBlockSlices, blockSliceCount, false);
        this.allocSlices(this.freeSolidSlices, solidSliceCount, true);
    }

    public boolean ownsSlice(Slice slice) {
        return slice.config == this.cacheConfig;
    }

    public static long getKey(int sliceX, int sliceY, int sliceZ, int colorType) {
        long xKey = Util.lowerBits(sliceX, 22);
        long zKey = Util.lowerBits(sliceZ, 22);
        long yKey = Util.lowerBits(sliceY, 8);
        long colorTypeKey = Util.lowerBits(colorType, 12);
        long keyPos = xKey | zKey << 22 | yKey << 44;
        long result = keyPos | colorTypeKey << 52;
        return result;
    }

    public static long getInvalidationKey(int sliceX, int sliceZ) {
        return SliceCache.getKey(sliceX, 0, sliceZ, 0);
    }

    public static long getInvalidationKey(long key) {
        long result = Util.lowerBits(key, 44);
        return result;
    }

    private static int getInvalidationTickIndex(long invalidationKey) {
        long hash = HashCommon.mix(invalidationKey);
        int result = (int)hash & INVALIDATION_TICK_MASK;
        return result;
    }

    public Slice getSlice(int sliceX, int sliceY, int sliceZ, int colorType, boolean make, boolean solid) {
        this.lock.lock();
        Slice result = this.lockedGetSlice(sliceX, sliceY, sliceZ, colorType);
        if (result == null && make) {
            long ticket = this.getGenTick();
            result = this.lockedNewSlice(sliceX, sliceY, sliceZ, colorType, solid);
            result = this.lockedPutSlice(result, ticket);
        }
        this.lock.unlock();
        return result;
    }

    public Slice newSlice(int sliceX, int sliceY, int sliceZ, int colorType, boolean solid) {
        this.lock.lock();
        Slice result = this.lockedNewSlice(sliceX, sliceY, sliceZ, colorType, solid);
        this.lock.unlock();
        return result;
    }

    public Slice putSlice(Slice slice, long ticket) {
        this.lock.lock();
        Slice result = this.lockedPutSlice(slice, ticket);
        this.lock.unlock();
        return result;
    }

    public void putSamples(Slice slice, long ticket, int[] samples, int samplesArrayDimX, int samplesArrayDimY, int samplesMinX, int samplesMinY, int samplesMinZ, int sliceMinX, int sliceMinY, int sliceMinZ, int dimX, int dimY, int dimZ) {
        this.lock.lock();
        if (!this.lockedIsStale(slice.getInvalidationKey(), ticket)) {
            Array3i.copy(samples, samplesArrayDimX, samplesArrayDimY, samplesMinX, samplesMinY, samplesMinZ, slice.blockColors, this.cacheConfig.sliceSize, this.cacheConfig.sliceSize, sliceMinX, sliceMinY, sliceMinZ, dimX, dimY, dimZ);
        }
        this.lock.unlock();
    }

    public void releaseSlice(Slice slice) {
        this.lock.lock();
        this.lockedReleaseSlice(slice);
        this.lock.unlock();
    }

    public void invalidateBlocks(int blockMinX, int blockMinZ, int blockMaxX, int blockMaxZ, boolean includePerimeter, boolean invalidateSlices) {
        int affectedBlockMinX = blockMinX;
        int affectedBlockMinZ = blockMinZ;
        int affectedBlockMaxX = blockMaxX;
        int affectedBlockMaxZ = blockMaxZ;
        if (includePerimeter) {
            affectedBlockMinX -= this.cacheConfig.perimeter;
            affectedBlockMinZ -= this.cacheConfig.perimeter;
            affectedBlockMaxX += this.cacheConfig.perimeter;
            affectedBlockMaxZ += this.cacheConfig.perimeter;
        }
        int sampleMinX = this.cacheConfig.floorBlockToSample(affectedBlockMinX);
        int sampleMinZ = this.cacheConfig.floorBlockToSample(affectedBlockMinZ);
        int sampleMaxX = this.cacheConfig.ceilBlockToSample(affectedBlockMaxX);
        int sampleMaxZ = this.cacheConfig.ceilBlockToSample(affectedBlockMaxZ);
        this.invalidateSlices(sampleMinX, sampleMinZ, sampleMaxX, sampleMaxZ, invalidateSlices);
    }

    public void invalidateChunk(int chunkX, int chunkZ, boolean includePerimeter, boolean invalidateSlices) {
        int blockMinX = Util.chunkToBlock(chunkX);
        int blockMinZ = Util.chunkToBlock(chunkZ);
        int blockMaxX = Util.chunkToBlock(chunkX + 1);
        int blockMaxZ = Util.chunkToBlock(chunkZ + 1);
        this.invalidateBlocks(blockMinX, blockMinZ, blockMaxX, blockMaxZ, includePerimeter, invalidateSlices);
    }

    public void destroy() {
        this.lock.lock();
        for (Slice slice : this.blockSliceHash.values()) {
            slice.linkRemove();
            slice.markAsInvalid();
            this.lockedReleaseSlice(slice);
        }
        for (Slice slice : this.solidSliceHash.values()) {
            slice.linkRemove();
            slice.markAsInvalid();
            this.lockedReleaseSlice(slice);
        }
        this.blockSliceHash.clear();
        this.solidSliceHash.clear();
        this.invalidationHash.clear();
        this.destroyed = true;
        this.lock.unlock();
    }

    public long getGenTick() {
        return this.genTick;
    }

    private boolean lockedIsStale(long invalidationKey, long ticket) {
        int index = SliceCache.getInvalidationTickIndex(invalidationKey);
        boolean result = this.invalidationTicks[index] > ticket;
        return result;
    }

    private void lockedInvalidateSlice(Slice slice) {
        this.lockedRemoveFromHash(slice);
        slice.markAsInvalid();
    }

    private void lockedInvalidateSlices(int sliceX, int sliceZ) {
        Slice first;
        long invalidationKey = SliceCache.getInvalidationKey(sliceX, sliceZ);
        Slice current = first = this.invalidationHash.get(invalidationKey);
        while (current != null) {
            Slice next = current.next;
            this.lockedInvalidateSlice(current);
            current = next;
        }
    }

    private void lockedInvalidateSamplesInSlice(Slice slice, int minX, int minZ, int maxX, int maxZ) {
        int minY = 0;
        int maxY = this.cacheConfig.sliceSize;
        if (!slice.isSolid()) {
            for (int z = minZ; z < maxZ; ++z) {
                for (int y = minY; y < maxY; ++y) {
                    for (int x = minX; x < maxX; ++x) {
                        slice.setColor(x, y, z, 0);
                    }
                }
            }
        } else {
            this.lockedInvalidateSlice(slice);
        }
    }

    private void lockedInvalidateSamplesInSlices(int sliceX, int sliceZ, int sampleMinX, int sampleMinZ, int sampleMaxX, int sampleMaxZ) {
        Slice first;
        int sliceSampleMinX = this.cacheConfig.getSampleFromSlice(sliceX);
        int sliceSampleMinZ = this.cacheConfig.getSampleFromSlice(sliceZ);
        int sliceSampleMaxX = this.cacheConfig.getSampleFromSlice(sliceX + 1);
        int sliceSampleMaxZ = this.cacheConfig.getSampleFromSlice(sliceZ + 1);
        int minX = Math.max(sampleMinX, sliceSampleMinX);
        int minZ = Math.max(sampleMinZ, sliceSampleMinZ);
        int maxX = Math.min(sampleMaxX, sliceSampleMaxX);
        int maxZ = Math.min(sampleMaxZ, sliceSampleMaxZ);
        int inSliceMinX = minX - sliceSampleMinX;
        int inSliceMinZ = minZ - sliceSampleMinZ;
        int inSliceMaxX = maxX - sliceSampleMinX;
        int inSliceMaxZ = maxZ - sliceSampleMinZ;
        long invalidationKey = SliceCache.getInvalidationKey(sliceX, sliceZ);
        Slice current = first = this.invalidationHash.get(invalidationKey);
        while (current != null) {
            Slice next = current.next;
            this.lockedInvalidateSamplesInSlice(current, inSliceMinX, inSliceMinZ, inSliceMaxX, inSliceMaxZ);
            current = next;
        }
    }

    private void invalidateSlices(int sampleMinX, int sampleMinZ, int sampleMaxX, int sampleMaxZ, boolean invalidateSlices) {
        int sliceMinX = this.cacheConfig.floorSampleToSlice(sampleMinX);
        int sliceMinZ = this.cacheConfig.floorSampleToSlice(sampleMinZ);
        int sliceMaxX = this.cacheConfig.ceilSampleToSlice(sampleMaxX);
        int sliceMaxZ = this.cacheConfig.ceilSampleToSlice(sampleMaxZ);
        this.lock.lock();
        long tick = this.genTick + 1L;
        for (int sliceZ = sliceMinZ; sliceZ < sliceMaxZ; ++sliceZ) {
            for (int sliceX = sliceMinX; sliceX < sliceMaxX; ++sliceX) {
                long invalidationKey = SliceCache.getInvalidationKey(sliceX, sliceZ);
                this.invalidationTicks[SliceCache.getInvalidationTickIndex(invalidationKey)] = tick;
                if (invalidateSlices) {
                    this.lockedInvalidateSlices(sliceX, sliceZ);
                    continue;
                }
                this.lockedInvalidateSamplesInSlices(sliceX, sliceZ, sampleMinX, sampleMinZ, sampleMaxX, sampleMaxZ);
            }
        }
        this.genTick = tick;
        this.lock.unlock();
    }

    private Stack<Slice> getFreeList(boolean solid) {
        Stack<Slice> result = solid ? this.freeSolidSlices : this.freeBlockSlices;
        return result;
    }

    private Stack<Slice> getFreeList(Slice slice) {
        return this.getFreeList(slice.isSolid());
    }

    private Long2ObjectLinkedOpenHashMap<Slice> getHash(boolean solid) {
        Long2ObjectLinkedOpenHashMap<Slice> result = solid ? this.solidSliceHash : this.blockSliceHash;
        return result;
    }

    private Long2ObjectLinkedOpenHashMap<Slice> getHash(Slice slice) {
        return this.getHash(slice.isSolid());
    }

    private void allocSlices(Stack<Slice> freeList, int count, boolean solid) {
        freeList.setSize(count);
        for (int index = 0; index < count; ++index) {
            Slice slice = new Slice(this.cacheConfig, this.cacheConfig.sliceSize, this.cacheConfig.sliceSize, solid);
            freeList.set(index, slice);
        }
    }

    private void lockedReleaseSlice(Slice slice) {
        int refCount = slice.release();
        if (refCount == 0) {
            this.lockedAddToFreeList(slice);
        }
    }

    void lockedReleaseLocalSlices(LocalCache localCache) {
        Slice[] slices = localCache.slices;
        for (int colorType = 0; colorType < slices.length; ++colorType) {
            Slice slice = slices[colorType];
            if (this.ownsSlice(slice)) {
                this.lockedReleaseSlice(slice);
            }
            slices[colorType] = LocalCache.SENTINEL;
        }
    }

    private void lockedAddToFreeList(Slice slice) {
        Stack<Slice> freeList = this.getFreeList(slice);
        freeList.add(slice);
    }

    private void lockedAddToInvalidationHash(Slice slice) {
        long invalidationKey = slice.getInvalidationKey();
        Slice parent = this.invalidationHash.get(invalidationKey);
        if (parent != null) {
            parent.linkInsert(slice);
        } else {
            this.invalidationHash.put(invalidationKey, slice);
        }
    }

    private void lockedAddToHash(Slice slice) {
        Long2ObjectLinkedOpenHashMap<Slice> hash = this.getHash(slice);
        hash.putAndMoveToFirst(slice.key, slice);
        slice.acquire();
        this.lockedAddToInvalidationHash(slice);
    }

    private void lockedRemoveFromInvalidationHash(Slice slice) {
        if (slice.prev == null) {
            this.invalidationHash.remove(slice.getInvalidationKey());
            if (slice.next != null) {
                Slice nextSlice = slice.next;
                this.invalidationHash.put(nextSlice.getInvalidationKey(), slice.next);
            }
        }
        slice.linkRemove();
    }

    private void lockedRemoveFromHash(Slice slice) {
        Long2ObjectLinkedOpenHashMap<Slice> hash = this.getHash(slice);
        hash.remove(slice.key);
        this.lockedRemoveFromInvalidationHash(slice);
        this.lockedReleaseSlice(slice);
    }

    private Slice lockedGetSlice(long key) {
        Slice result = this.blockSliceHash.getAndMoveToFirst(key);
        if (result == null) {
            result = this.solidSliceHash.getAndMoveToFirst(key);
        }
        if (result != null) {
            result.acquire();
        }
        return result;
    }

    private Slice lockedGetSlice(int sliceX, int sliceY, int sliceZ, int colorType) {
        long key = SliceCache.getKey(sliceX, sliceY, sliceZ, colorType);
        Slice result = this.lockedGetSlice(key);
        return result;
    }

    private Slice lockedPutSlice(Slice slice, long ticket) {
        Slice result;
        boolean isStale;
        slice.ticket = ticket;
        Slice storedSlice = this.lockedGetSlice(slice.key);
        boolean bl = isStale = this.destroyed || this.lockedIsStale(slice.getInvalidationKey(), ticket);
        if (!(isStale || storedSlice != null && storedSlice.ticket >= slice.ticket)) {
            if (storedSlice != null) {
                this.lockedInvalidateSlice(storedSlice);
                this.lockedReleaseSlice(storedSlice);
            }
            this.lockedAddToHash(slice);
            result = slice;
        } else if (storedSlice != null) {
            slice.markAsInvalid();
            this.lockedReleaseSlice(slice);
            result = storedSlice;
        } else {
            slice.markAsInvalid();
            result = slice;
        }
        return result;
    }

    private Slice lockedEvictLRUSlice(Long2ObjectLinkedOpenHashMap<Slice> hash) {
        Slice result = null;
        int hashSize = hash.size();
        for (int index = 0; index < hashSize; ++index) {
            Slice slice = hash.removeLast();
            if (slice.getReferenceCount() == 1) {
                result = slice;
                break;
            }
            hash.putAndMoveToFirst(slice.key, slice);
        }
        if (result != null) {
            result.release();
            this.lockedRemoveFromInvalidationHash(result);
        }
        return result;
    }

    private Slice lockedNewSlice(int sliceX, int sliceY, int sliceZ, int colorType, boolean solid) {
        Slice result;
        long key = SliceCache.getKey(sliceX, sliceY, sliceZ, colorType);
        Stack<Slice> freeList = this.getFreeList(solid);
        Long2ObjectLinkedOpenHashMap<Slice> hash = this.getHash(solid);
        if (!freeList.empty()) {
            result = freeList.pop();
        } else {
            result = this.lockedEvictLRUSlice(hash);
            if (result == null && this.localCaches != null && !this.destroyed) {
                this.localCaches.lockedReleaseDeadThreadSlices(this);
                result = !freeList.empty() ? freeList.pop() : this.lockedEvictLRUSlice(hash);
            }
        }
        result.markAsInvalid();
        result.init(key);
        result.acquire();
        return result;
    }
}

