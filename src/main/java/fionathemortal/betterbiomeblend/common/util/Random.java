package fionathemortal.betterbiomeblend.common.util;

public class Random {
    public static int noise(int input, int seed) {
        int seededValue = (input ^ seed) + seed;
        int lcgResult = 214013 * seededValue + 2531011;
        int result = lcgResult >> 8;
        return result;
    }
}

