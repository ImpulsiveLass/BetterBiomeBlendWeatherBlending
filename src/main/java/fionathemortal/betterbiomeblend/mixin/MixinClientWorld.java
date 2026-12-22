package fionathemortal.betterbiomeblend.mixin;

import fionathemortal.betterbiomeblend.BetterBiomeBlendClient;
import fionathemortal.betterbiomeblend.common.ColorConfig;
import fionathemortal.betterbiomeblend.common.ColorSource;
import fionathemortal.betterbiomeblend.common.cache.LocalCache;
import fionathemortal.betterbiomeblend.common.cache.LocalCacheList;
import fionathemortal.betterbiomeblend.common.cache.Slice;
import fionathemortal.betterbiomeblend.common.util.Util;
import fionathemortal.betterbiomeblend.common.weather.WeatherBlendCache;
import fionathemortal.betterbiomeblend.common.weather.WeatherBlendHolder;
import fionathemortal.betterbiomeblend.common.weather.WeatherWeights;
import it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.client.color.block.BlockTintCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={ClientLevel.class}, priority=500)
public abstract class MixinClientWorld implements WeatherBlendHolder {
    @Shadow
    private Object2ObjectArrayMap<ColorResolver, BlockTintCache> tintCaches;
    @Unique
    private LocalCacheList bbb$localCaches;
    @Unique
    private ThreadLocal<LocalCache> bbb$threadLocalCache;
    @Unique
    private ReentrantLock bbb$initLock;
    @Unique
    private volatile ColorSource bbb$colorSource;
    @Unique
    private volatile WeatherBlendCache bbb$weatherCache;

    @Inject(method={"<init>"}, at={@At(value="RETURN")})
    private void bbb$onInit(CallbackInfo ci) {
        this.bbb$initLock = new ReentrantLock();
        this.bbb$localCaches = new LocalCacheList();
        this.bbb$threadLocalCache = ThreadLocal.withInitial(this.bbb$localCaches::newLocalCache);
        this.bbb$weatherCache = new WeatherBlendCache();
    }

    @Inject(method={"clearTintCaches"}, at={@At(value="HEAD")})
    public void bbb$onClearTintCaches(CallbackInfo ci) {
        ColorSource colorSource = this.bbb$colorSource;
        if (colorSource != null) {
            colorSource.destroy();
        }
        this.bbb$colorSource = null;

        WeatherBlendCache weatherCache = this.bbb$weatherCache;
        if (weatherCache != null) {
            weatherCache.clear();
        }
    }

    @Inject(method={"onChunkLoaded"}, at={@At(value="HEAD")})
    public void bbb$onOnChunkLoaded(ChunkPos chunkPos, CallbackInfo ci) {
        ColorSource colorSource = this.bbb$colorSource;
        if (colorSource != null) {
            int chunkX = chunkPos.x;
            int chunkZ = chunkPos.z;
            colorSource.invalidateChunk(chunkX, chunkZ);
        }

        WeatherBlendCache weatherCache = this.bbb$weatherCache;
        if (weatherCache != null) {
            int radius = Math.max(0, Math.min(14, BetterBiomeBlendClient.getBlendRadiusSetting()));
            int chunkX = chunkPos.x;
            int chunkZ = chunkPos.z;
            weatherCache.invalidateChunk(chunkX, chunkZ, radius);
        }
    }

    @Unique
    private ColorSource bbb$getColorSource() {
        ColorSource result = this.bbb$colorSource;
        if (result == null) {
            this.bbb$initLock.lock();
            result = this.bbb$colorSource;
            if (result == null) {
                ColorConfig config = ColorConfig.getCurrentConfig();
                this.bbb$colorSource = result = new ColorSource(config, (ClientLevel)(Object)this, this.bbb$localCaches);
            }
            this.bbb$initLock.unlock();
        }
        return result;
    }

    @Override
    public WeatherWeights bbb$getWeatherWeights(int x, int z) {
        WeatherBlendCache weatherCache = this.bbb$weatherCache;
        if (weatherCache == null) {
            return WeatherWeights.NONE;
        }
        return weatherCache.getWeights((ClientLevel) (Object) this, x, z);
    }

    @Overwrite
    public int getBlockTint(BlockPos colorPos, ColorResolver colorResolver) {
        int colorType;
        int blockX = colorPos.getX();
        int blockY = colorPos.getY();
        int blockZ = colorPos.getZ();
        int chunkX = Util.blockToChunk(blockX);
        int chunkY = Util.blockToChunk(blockY);
        int chunkZ = Util.blockToChunk(blockZ);
        int localX = Util.getBlockInChunk(blockX);
        int localY = Util.getBlockInChunk(blockY);
        int localZ = Util.getBlockInChunk(blockZ);
        LocalCache localCache = this.bbb$threadLocalCache.get();
        Slice slice = localCache.getSlice(chunkX, chunkY, chunkZ, colorType = localCache.getColorType(colorResolver));
        if (slice == null) {
            ColorSource colorSource = this.bbb$getColorSource();
            slice = colorSource.getSlice(chunkX, chunkY, chunkZ, colorType);
            if (slice == null) {
                slice = colorSource.genSlice(chunkX, chunkY, chunkZ, colorType, colorResolver);
                if (Util.RUNTIME_FALSE) {
                    BlockTintCache blockTintCache = this.tintCaches.get(colorResolver);
                }
            }
            localCache.putSlice(colorSource, slice, colorType, colorResolver);
        }
        return slice.getColor(localX, localY, localZ);
    }
}

