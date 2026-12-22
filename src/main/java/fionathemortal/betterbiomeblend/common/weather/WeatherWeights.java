package fionathemortal.betterbiomeblend.common.weather;

public record WeatherWeights(float rain, float snow) {
    public static final WeatherWeights NONE = new WeatherWeights(0.0f, 0.0f);

    public static int pack(float rain, float snow) {
        int r = Math.round(Math.max(0.0f, Math.min(1.0f, rain)) * 65535.0f);
        int s = Math.round(Math.max(0.0f, Math.min(1.0f, snow)) * 65535.0f);
        return (r << 16) | (s & 0xFFFF);
    }

    public static WeatherWeights unpack(int packed) {
        float r = ((packed >>> 16) & 0xFFFF) / 65535.0f;
        float s = (packed & 0xFFFF) / 65535.0f;
        return new WeatherWeights(r, s);
    }
}
