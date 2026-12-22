package fionathemortal.betterbiomeblend.mixin;

import fionathemortal.betterbiomeblend.common.weather.WeatherBlendBridge;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.WaterDropParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WaterDropParticle.class)
public abstract class WaterDropParticleMixin extends Particle {
    @Unique
    private boolean bbb$blendedSplash = false;

    protected WaterDropParticleMixin(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void bbb$applyBlendedSplashAlpha(
            ClientLevel level,
            double x, double y, double z,
            CallbackInfo ci
    ) {
        float w = WeatherBlendBridge.pendingRainSplashWeight;
        if (w >= 0.0F) {
            WeatherBlendBridge.pendingRainSplashWeight = -1.0F;
            if (w < 0.999F) {
                this.alpha *= w;
                this.bbb$blendedSplash = true;
            }
        }
    }

    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void bbb$useTranslucentRenderType(CallbackInfoReturnable<ParticleRenderType> cir) {
        if (this.bbb$blendedSplash) {
            cir.setReturnValue(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT);
        }
    }
}