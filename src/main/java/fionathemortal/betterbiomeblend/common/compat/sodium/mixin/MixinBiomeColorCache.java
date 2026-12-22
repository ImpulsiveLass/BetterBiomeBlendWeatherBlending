package fionathemortal.betterbiomeblend.common.compat.sodium.mixin;

import fionathemortal.betterbiomeblend.common.compat.sodium.BiomeSliceGather;
import fionathemortal.betterbiomeblend.common.compat.sodium.SodiumColorCache;
import me.jellysquid.mods.sodium.client.world.biome.BiomeColorCache;
import me.jellysquid.mods.sodium.client.world.biome.BiomeSlice;
import me.jellysquid.mods.sodium.client.world.cloned.ChunkRenderContext;
import net.minecraft.world.level.ColorResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={BiomeColorCache.class})
public class MixinBiomeColorCache {
    @Shadow(remap=false)
    private BiomeSlice biomeData;
    @Unique
    private SodiumColorCache bbb$cache;

    @Inject(method={"<init>"}, at={@At(value="TAIL")}, remap=false)
    private void bbb$onInit(CallbackInfo ci) {
        this.bbb$cache = new SodiumColorCache((resolver, context) -> BiomeSliceGather.gatherColors(this.biomeData, resolver, context));
    }

    @Inject(method={"update"}, at={@At(value="TAIL")}, remap=false)
    private void bbb$onUpdate(ChunkRenderContext context, CallbackInfo ci) {
        this.bbb$cache.update(context.getOrigin().minBlockX(), context.getOrigin().minBlockY(), context.getOrigin().minBlockZ());
    }

    @Overwrite(remap=false)
    public int getColor(ColorResolver resolver, int blockX, int blockY, int blockZ) {
        return this.bbb$cache.getColor(resolver, blockX, blockY, blockZ);
    }
}

