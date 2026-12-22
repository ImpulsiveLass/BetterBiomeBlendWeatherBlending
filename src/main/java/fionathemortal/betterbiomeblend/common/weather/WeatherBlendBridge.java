package fionathemortal.betterbiomeblend.common.weather;

import net.minecraft.client.multiplayer.ClientLevel;

public final class WeatherBlendBridge {
    public static WeatherWeights getWeights(ClientLevel level, int x, int z) {
        if (!(level instanceof WeatherBlendHolder holder)) {
            return WeatherWeights.NONE;
        }
        return holder.bbb$getWeatherWeights(x, z);
    }

    public static float pendingRainSplashWeight = -1.0F;
}
