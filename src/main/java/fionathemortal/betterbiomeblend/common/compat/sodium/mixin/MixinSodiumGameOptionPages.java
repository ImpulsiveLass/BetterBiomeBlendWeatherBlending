package fionathemortal.betterbiomeblend.common.compat.sodium.mixin;

import fionathemortal.betterbiomeblend.BetterBiomeBlendClient;
import me.jellysquid.mods.sodium.client.gui.SodiumGameOptionPages;
import me.jellysquid.mods.sodium.client.gui.options.Option;
import me.jellysquid.mods.sodium.client.gui.options.OptionFlag;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpact;
import me.jellysquid.mods.sodium.client.gui.options.OptionImpl;
import me.jellysquid.mods.sodium.client.gui.options.control.ControlValueFormatter;
import me.jellysquid.mods.sodium.client.gui.options.control.SliderControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.MinecraftOptionsStorage;
import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value={SodiumGameOptionPages.class}, remap=false)
public class MixinSodiumGameOptionPages {
    @Shadow
    @Final
    private static MinecraftOptionsStorage vanillaOpts;

    @ModifyArg(method={"quality"}, at=@At(value="INVOKE", target="Lme/jellysquid/mods/sodium/client/gui/options/OptionGroup$Builder;add(Lme/jellysquid/mods/sodium/client/gui/options/Option;)Lme/jellysquid/mods/sodium/client/gui/options/OptionGroup$Builder;"), remap=false)
    private static Option<?> bbb$replaceBiomeBlend(Option<?> option) {
        if (!MixinSodiumGameOptionPages.bbb$isVanillaBiomeBlend(option.getName())) {
            return option;
        }
        return OptionImpl.createBuilder(Integer.TYPE, (OptionStorage)vanillaOpts).setName(Component.translatable("bbb.biomeBlendRadius")).setTooltip(Component.translatable("bbb.biomeBlendRadius.tooltip")).setControl(control -> new SliderControl((Option)control, 0, 14, 1, ControlValueFormatter.biomeBlend())).setBinding((opts, value) -> BetterBiomeBlendClient.setBlendRadiusSetting((int)value), opts -> BetterBiomeBlendClient.getBlendRadiusSetting()).setImpact(OptionImpact.LOW).setFlags(new OptionFlag[]{OptionFlag.REQUIRES_RENDERER_RELOAD}).build();
    }

    @Unique
    private static boolean bbb$isVanillaBiomeBlend(Component name) {
        TranslatableContents contents;
        ComponentContents componentContents = name.getContents();
        return componentContents instanceof TranslatableContents && (contents = (TranslatableContents)componentContents).getKey().equals("options.biomeBlendRadius");
    }
}

