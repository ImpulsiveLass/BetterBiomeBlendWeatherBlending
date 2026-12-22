package fionathemortal.betterbiomeblend.common.weather;

import fionathemortal.betterbiomeblend.BetterBiomeBlendClient;
import fionathemortal.betterbiomeblend.common.ColorConfig;
import fionathemortal.betterbiomeblend.common.ColorGather;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;

public final class WeatherBlendCache {
    private static final int MAX_CHUNKS = 512;

    private static final class ChunkEntry {
        final int epoch;
        final int[] packed = new int[256];

        ChunkEntry(int epoch) {
            this.epoch = epoch;
        }
    }

    private final Long2ObjectLinkedOpenHashMap<ChunkEntry> chunks = new Long2ObjectLinkedOpenHashMap<>(MAX_CHUNKS, 0.75f);
    private int epoch = 1;
    private int cachedRadius = -1;

    public WeatherWeights getWeights(ClientLevel level, int blockX, int blockZ) {
        int radius = Math.max(0, Math.min(14, BetterBiomeBlendClient.getBlendRadiusSetting()));
        if (radius != this.cachedRadius) {
            this.cachedRadius = radius;
            this.epoch++;
            this.chunks.clear();
        }

        int chunkX = blockX >> 4;
        int chunkZ = blockZ >> 4;
        long key = ChunkPos.asLong(chunkX, chunkZ);

        ChunkEntry entry = this.chunks.getAndMoveToFirst(key);
        if (entry == null || entry.epoch != this.epoch) {
            entry = buildChunk(level, chunkX, chunkZ, radius, this.epoch);
            this.chunks.putAndMoveToFirst(key, entry);
            while (this.chunks.size() > MAX_CHUNKS) {
                this.chunks.removeLast();
            }
        }

        int localX = blockX & 15;
        int localZ = blockZ & 15;
        return WeatherWeights.unpack(entry.packed[(localZ << 4) | localX]);
    }

    public void invalidateChunk(int chunkX, int chunkZ, int radius) {
        int chunkPad = (radius + 15) >> 4;
        for (int dz = -chunkPad; dz <= chunkPad; dz++) {
            for (int dx = -chunkPad; dx <= chunkPad; dx++) {
                this.chunks.remove(ChunkPos.asLong(chunkX + dx, chunkZ + dz));
            }
        }
    }

    public void clear() {
        this.epoch++;
        this.chunks.clear();
    }

    private static ChunkEntry buildChunk(ClientLevel level, int chunkX, int chunkZ, int radius, int epoch) {
        ChunkEntry entry = new ChunkEntry(epoch);
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;

        if (radius == 0) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    pos.set(baseX + lx, 64, baseZ + lz);
                    Biome biome = level.getBiome(pos).value();
                    float rain = 0.0f;
                    float snow = 0.0f;
                    if (biome.hasPrecipitation()) {
                        if (biome.getBaseTemperature() < 0.15f) {
                            snow = 1.0f;
                        } else {
                            rain = 1.0f;
                        }
                    }
                    entry.packed[(lz << 4) | lx] = WeatherWeights.pack(rain, snow);
                }
            }
            return entry;
        }

        int pad = radius;
        int gridW = 16 + pad * 2;
        float[] rawRain = new float[gridW * gridW];
        float[] rawSnow = new float[gridW * gridW];

        ColorConfig cfg = ColorConfig.getCurrentConfig();
        int sampleLog2 = cfg.sampleSizeLog2;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int gz = 0; gz < gridW; gz++) {
            int worldZ = baseZ - pad + gz;
            int sampleZ = sampleLog2 > 0
                    ? ColorGather.getRandomSamplePosition(worldZ, sampleLog2, ColorGather.SAMPLE_SEED_Z)
                    : worldZ;
            for (int gx = 0; gx < gridW; gx++) {
                int worldX = baseX - pad + gx;
                int sampleX = sampleLog2 > 0
                        ? ColorGather.getRandomSamplePosition(worldX, sampleLog2, ColorGather.SAMPLE_SEED_X)
                        : worldX;
                pos.set(sampleX, 64, sampleZ);
                Biome biome = level.getBiome(pos).value();
                int idx = gz * gridW + gx;
                if (biome.hasPrecipitation()) {
                    if (biome.getBaseTemperature() < 0.15f) {
                        rawSnow[idx] = 1.0f;
                    } else {
                        rawRain[idx] = 1.0f;
                    }
                }
            }
        }

        // Horizontal box pass -> 16 x gridW (un-normalized sums)
        int kernel = radius * 2 + 1;
        float[] hRain = new float[16 * gridW];
        float[] hSnow = new float[16 * gridW];

        for (int gz = 0; gz < gridW; gz++) {
            int rowOffset = gz * gridW;
            float sumR = 0.0f;
            float sumS = 0.0f;
            for (int gx = 0; gx < kernel; gx++) {
                sumR += rawRain[rowOffset + gx];
                sumS += rawSnow[rowOffset + gx];
            }
            for (int lx = 0; lx < 16; lx++) {
                int outIdx = gz * 16 + lx;
                hRain[outIdx] = sumR;
                hSnow[outIdx] = sumS;
                if (lx + kernel < gridW) {
                    sumR += rawRain[rowOffset + lx + kernel] - rawRain[rowOffset + lx];
                    sumS += rawSnow[rowOffset + lx + kernel] - rawSnow[rowOffset + lx];
                }
            }
        }

        // Vertical box pass -> 16 x 16
        float invArea = 1.0f / (kernel * kernel);
        for (int lx = 0; lx < 16; lx++) {
            float sumR = 0.0f;
            float sumS = 0.0f;
            for (int gz = 0; gz < kernel; gz++) {
                int idx = gz * 16 + lx;
                sumR += hRain[idx];
                sumS += hSnow[idx];
            }
            for (int lz = 0; lz < 16; lz++) {
                int outIdx = (lz << 4) | lx;
                entry.packed[outIdx] = WeatherWeights.pack(sumR * invArea, sumS * invArea);
                if (lz + kernel < gridW) {
                    int addIdx = (lz + kernel) * 16 + lx;
                    int remIdx = lz * 16 + lx;
                    sumR += hRain[addIdx] - hRain[remIdx];
                    sumS += hSnow[addIdx] - hSnow[remIdx];
                }
            }
        }

        return entry;
    }
}