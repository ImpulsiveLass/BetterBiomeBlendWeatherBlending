package fionathemortal.betterbiomeblend.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fionathemortal.betterbiomeblend.common.weather.WeatherBlendBridge;
import fionathemortal.betterbiomeblend.common.weather.WeatherWeights;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private int ticks;
    @Shadow
    @Final private float[] rainSizeX;
    @Shadow @Final
    private float[] rainSizeZ;

    @Shadow @Final private static ResourceLocation RAIN_LOCATION;
    @Shadow @Final private static ResourceLocation SNOW_LOCATION;

    @Unique
    private boolean bbb$inTickRain = false;

    @Shadow
    private static int getLightColor(BlockAndTintGetter level, BlockPos pos) {
        throw new AssertionError();
    }

    @Inject(
            method = "renderSnowAndRain",
            at = @At("HEAD"),
            cancellable = true
    )
    private void ufl$renderBlendedSnowAndRain(
            LightTexture lightTexture,
            float partialTick,
            double camX,
            double camY,
            double camZ,
            CallbackInfo ci
    ) {
        ClientLevel level = this.minecraft.level;
        if (level == null) {
            return;
        }
        if (level.effects().renderSnowAndRain(level, this.ticks, partialTick, lightTexture, camX, camY, camZ)) {
            ci.cancel();
            return;
        }

        float rainLevel = level.getRainLevel(partialTick);
        if (rainLevel <= 0.0F) {
            ci.cancel();
            return;
        }

        ci.cancel();

        lightTexture.turnOnLightLayer();
        int centerX = Mth.floor(camX);
        int centerY = Mth.floor(camY);
        int centerZ = Mth.floor(camZ);
        int radius = Minecraft.useFancyGraphics() ? 10 : 5;

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();

        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
        RenderSystem.setShader(GameRenderer::getParticleShader);

        int activeBatch = -1; // -1 = none, 0 = rain, 1 = snow
        float time = (float) this.ticks + partialTick;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int z = centerZ - radius; z <= centerZ + radius; ++z) {
            for (int x = centerX - radius; x <= centerX + radius; ++x) {
                WeatherWeights weights = WeatherBlendBridge.getWeights(level, x, z);
                if (weights.rain() <= 0.01F && weights.snow() <= 0.01F) {
                    continue;
                }

                int tableIdx = (z - centerZ + 16) * 32 + (x - centerX + 16);
                double halfSizeX = (double) this.rainSizeX[tableIdx] * 0.5D;
                double halfSizeZ = (double) this.rainSizeZ[tableIdx] * 0.5D;

                int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                int minY = Math.max(centerY - radius, surfaceY);
                int maxY = Math.max(centerY + radius, surfaceY);
                if (minY == maxY) {
                    continue;
                }

                int lightY = Math.max(surfaceY, centerY);
                pos.set(x, lightY, z);
                int blockLight = getLightColor(level, pos);

                RandomSource random = RandomSource.create(
                        (long) (x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761)
                );

                if (weights.rain() > 0.01F) {
                    if (activeBatch != 0) {
                        if (activeBatch >= 0) {
                            tesselator.end();
                        }
                        activeBatch = 0;
                        RenderSystem.setShaderTexture(0, RAIN_LOCATION);
                        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
                    }

                    int animTick = this.ticks + x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761 & 31;
                    float scrollV = -((float) animTick + partialTick) / 32.0F * (3.0F + random.nextFloat());
                    double dx = (double) x + 0.5D - camX;
                    double dz = (double) z + 0.5D - camZ;
                    float dist = (float) Math.sqrt(dx * dx + dz * dz) / (float) radius;
                    float alpha = (((1.0F - dist * dist) * 0.5F + 0.5F) * rainLevel) * weights.rain();

                    emitWeatherQuad(buffer, x, z, minY, maxY, camX, camY, camZ, halfSizeX, halfSizeZ, 0.0F, scrollV, alpha, blockLight);
                }

                if (weights.snow() > 0.01F) {
                    if (activeBatch != 1) {
                        if (activeBatch >= 0) {
                            tesselator.end();
                        }
                        activeBatch = 1;
                        RenderSystem.setShaderTexture(0, SNOW_LOCATION);
                        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
                    }

                    float scrollV = -((float) (this.ticks & 511) + partialTick) / 512.0F;
                    float jitterU = (float) (random.nextDouble() + (double) time * 0.01D * random.nextGaussian());
                    float jitterV = (float) (random.nextDouble() + (double) time * random.nextGaussian() * 0.001D);
                    double dx = (double) x + 0.5D - camX;
                    double dz = (double) z + 0.5D - camZ;
                    float dist = (float) Math.sqrt(dx * dx + dz * dz) / (float) radius;
                    float alpha = (((1.0F - dist * dist) * 0.3F + 0.5F) * rainLevel) * weights.snow();

                    int skyLight = (blockLight >> 16) & 0xFFFF;
                    int blkLight = blockLight & 0xFFFF;
                    int snowLight = getLightColorFromParts((blkLight * 3 + 240) / 4, (skyLight * 3 + 240) / 4);

                    emitWeatherQuad(buffer, x, z, minY, maxY, camX, camY, camZ, halfSizeX, halfSizeZ, jitterU, scrollV + jitterV, alpha, snowLight);
                }
            }
        }

        if (activeBatch >= 0) {
            tesselator.end();
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        lightTexture.turnOffLightLayer();
    }

    // In LevelRendererMixin
    @Inject(
            method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void bbb$stashRainSplashAlpha(
            ParticleOptions options,
            boolean force,
            double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed,
            CallbackInfo ci
    ) {
        if (!this.bbb$inTickRain || options != ParticleTypes.RAIN) {
            return;
        }
        ClientLevel level = this.minecraft.level;
        if (level == null) {
            ci.cancel();
            return;
        }
        float rainW = WeatherBlendBridge.getWeights(level, Mth.floor(x), Mth.floor(z)).rain();
        if (rainW <= 0.001F) {
            ci.cancel();
            return;
        }
        WeatherBlendBridge.pendingRainSplashWeight = rainW;
    }

    @Inject(
            method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V",
            at = @At("RETURN")
    )
    private void bbb$clearRainSplashAlpha(
            ParticleOptions options,
            boolean force,
            double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed,
            CallbackInfo ci
    ) {
        if (this.bbb$inTickRain && options == ParticleTypes.RAIN) {
            WeatherBlendBridge.pendingRainSplashWeight = -1.0F;
        }
    }



    @Inject(method = "tickRain", at = @At("HEAD"))
    private void bbb$enterTickRain(Camera camera, CallbackInfo ci) {
        this.bbb$inTickRain = true;
    }

    @Inject(method = "tickRain", at = @At("RETURN"))
    private void bbb$exitTickRain(Camera camera, CallbackInfo ci) {
        this.bbb$inTickRain = false;
    }

    @Redirect(
            method = "tickRain",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"
            )
    )
    private Biome.Precipitation bbb$blendTickRainPrecipitation(Biome biome, BlockPos pos) {
        ClientLevel level = this.minecraft.level;
        if (level != null) {
            WeatherWeights weights = WeatherBlendBridge.getWeights(level, pos.getX(), pos.getZ());
            if (weights.rain() > 0.001F) {
                return Biome.Precipitation.RAIN;
            }
            if (weights.snow() > 0.001F) {
                return Biome.Precipitation.NONE;
            }
        }
        return biome.getPrecipitationAt(pos);
    }

    /*@Inject(
            method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void bbb$gateRainSplashAddParticle(
            ParticleOptions options,
            boolean force,
            double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed,
            CallbackInfo ci
    ) {
        if (!this.bbb$inTickRain || options != ParticleTypes.RAIN) {
            return;
        }
        ClientLevel level = this.minecraft.level;
        if (level == null) {
            ci.cancel();
            return;
        }
        int bx = Mth.floor(x);
        int by = Mth.floor(y);
        int bz = Mth.floor(z);
        float rainW = WeatherBlendBridge.getWeights(level, bx, bz).rain();
        if (rainW <= 0.001F) {
            ci.cancel();
            return;
        }
        long hash = (bx * 341873128712L) ^ (bz * 132897987541L) ^ (by * 67867967L) ^ (this.ticks * 45238971L);
        hash ^= (hash >>> 33);
        hash *= 0xff51afd7ed558ccdL;
        float roll = ((hash >>> 40) & 0xFFFFFFL) / (float) (1 << 24);
        if (roll >= rainW) {
            ci.cancel();
        }
    }*/

    private static int getLightColorFromParts(int blockLight, int skyLight) {
        return (skyLight << 16) | (blockLight & 0xFFFF);
    }

    private static void emitWeatherQuad(
            BufferBuilder buffer,
            int x, int z,
            int minY, int maxY,
            double camX, double camY, double camZ,
            double halfSizeX, double halfSizeZ,
            float uOffset, float vOffset,
            float alpha,
            int packedLight
    ) {
        double x0 = (double) x - camX - halfSizeX + 0.5D;
        double x1 = (double) x - camX + halfSizeX + 0.5D;
        double z0 = (double) z - camZ - halfSizeZ + 0.5D;
        double z1 = (double) z - camZ + halfSizeZ + 0.5D;
        double y0 = (double) minY - camY;
        double y1 = (double) maxY - camY;

        buffer.vertex(x0, y1, z0).uv(0.0F + uOffset, (float) minY * 0.25F + vOffset).color(1.0F, 1.0F, 1.0F, alpha).uv2(packedLight).endVertex();
        buffer.vertex(x1, y1, z1).uv(1.0F + uOffset, (float) minY * 0.25F + vOffset).color(1.0F, 1.0F, 1.0F, alpha).uv2(packedLight).endVertex();
        buffer.vertex(x1, y0, z1).uv(1.0F + uOffset, (float) maxY * 0.25F + vOffset).color(1.0F, 1.0F, 1.0F, alpha).uv2(packedLight).endVertex();
        buffer.vertex(x0, y0, z0).uv(0.0F + uOffset, (float) maxY * 0.25F + vOffset).color(1.0F, 1.0F, 1.0F, alpha).uv2(packedLight).endVertex();
    }
}
