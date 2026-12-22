package fionathemortal.betterbiomeblend.common.compat.sodium;

import fionathemortal.betterbiomeblend.common.ColorConfig;
import fionathemortal.betterbiomeblend.common.compat.sodium.SodiumColorGen;
import fionathemortal.betterbiomeblend.common.compat.sodium.SodiumConfig;
import fionathemortal.betterbiomeblend.common.util.Array3i;
import fionathemortal.betterbiomeblend.common.util.Util;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import net.minecraft.world.level.ColorResolver;

public final class SodiumColorCache {
    private static final int MARGIN = 2;
    private static final int SLICE_SIZE = 20;
    private final SodiumColorGen.Gatherer gatherer;
    private final Reference2ReferenceOpenHashMap<ColorResolver, int[]> cachedColors;
    private int baseX;
    private int baseY;
    private int baseZ;

    public SodiumColorCache(SodiumColorGen.Gatherer gatherer) {
        this.gatherer = gatherer;
        this.cachedColors = new Reference2ReferenceOpenHashMap(3);
    }

    public void update(int baseX, int baseY, int baseZ) {
        this.baseX = baseX;
        this.baseY = baseY;
        this.baseZ = baseZ;
        for (int[] colors : this.cachedColors.values()) {
            SodiumColorCache.invalidate(colors);
        }
    }

    public int getColor(ColorResolver resolver, int blockX, int blockY, int blockZ) {
        int minX = this.baseX - 2;
        int minY = this.baseY - 2;
        int minZ = this.baseZ - 2;
        int maxX = this.baseX + 16 + 2;
        int maxY = this.baseY + 16 + 2;
        int maxZ = this.baseZ + 16 + 2;
        int clampedX = Util.clamp(blockX, minX, maxX - 1);
        int clampedY = Util.clamp(blockY, minY, maxY - 1);
        int clampedZ = Util.clamp(blockZ, minZ, maxZ - 1);
        int relX = clampedX - minX;
        int relY = clampedY - minY;
        int relZ = clampedZ - minZ;
        int[] colors = this.cachedColors.get(resolver);
        if (colors == null) {
            colors = new int[8000];
            this.cachedColors.put(resolver, colors);
        }
        if (!SodiumColorCache.isValid(colors)) {
            ColorConfig config = SodiumConfig.getCurrentConfig();
            SodiumColorGen.genColors(this.gatherer, resolver, config, minX, minY, minZ, 20, 20, 20, colors, 0, 0, 0, 20, 20);
        }
        int index = Array3i.getArrayIndex(20, 20, relX, relY, relZ);
        int result = colors[index];
        return result;
    }

    private static boolean isValid(int[] colors) {
        boolean result = colors[0] != 0;
        return result;
    }

    private static void invalidate(int[] colors) {
        colors[0] = 0;
    }
}

