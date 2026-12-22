package fionathemortal.betterbiomeblend.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SnowAndFreezeFeature.class)
public abstract class SnowAndFreezeFeatureMixin {

    @WrapOperation(
            method = "place",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"
            )
    )
    private boolean bbb$requireColdBiomeTempForGenSnow(
            Biome biome,
            LevelReader level,
            BlockPos pos,
            Operation<Boolean> original
    ) {
        float baseTemp = ((BiomeAccessor) (Object) biome).bbb$invokeGetBaseTemperature();
        if (baseTemp >= 0.15F) {
            return false;
        }
        return original.call(biome, level, pos);
    }
}