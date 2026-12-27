package com.tensuraworld.map;

import com.tensuraworld.landmark.Landmarks;
import java.util.Arrays;

/** Height of the Tensura continent at any block column. Pure function of (x, z); results are cached per thread. */
public final class Terrain {
    private Terrain() {}

    /** Height of the beach line. The sea level is 63, so blocks at 63.6 and higher stay dry. */
    public static final double SHORE = 63.6;
    /** Highest terrain (the world is 704 blocks high: y -64 .. 639). */
    public static final double MAX_HEIGHT = 620.0;
    /** River beds lie at about this height. Aquifers only flood columns whose surface is below ~55, so keep it low. */
    private static final double RIVER_BED = 51.0;
    private static final int SEED = 1337;

    private static final class Cache {
        final long[] keys = new long[8192];
        final double[] values = new double[8192];

        Cache() {
            Arrays.fill(keys, Long.MIN_VALUE);
        }
    }

    private static final ThreadLocal<Cache> CACHE = ThreadLocal.withInitial(Cache::new);

    private static double smooth(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        if (t >= 1.0) {
            return 1.0;
        }
        return t * t * (3.0 - 2.0 * t);
    }

    /** Surface height including landmark plateaus (the first air block is above floor of this value). */
    public static double height(int x, int z) {
        Cache c = CACHE.get();
        long key = ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        int idx = (int) ((key * 0x9E3779B97F4A7C15L) >>> 51);
        if (c.keys[idx] == key) {
            return c.values[idx];
        }
        double v = Landmarks.adjust(x, z, rawHeight(x, z));
        c.keys[idx] = key;
        c.values[idx] = v;
        return v;
    }

    /** Signed distance to the coast in blocks (positive on land, negative at sea), with a little coast noise. */
    public static double coastDistance(double x, double z) {
        MapData m = MapData.get();
        return m.sdfBlocks(m.px(x), m.py(z)) + 70.0 * Noise.fbm(x / 600.0, z / 600.0, 3, SEED + 1);
    }

    /**
     * Region id at a block column (never 0 on land). The borders are pushed around by two layers of noise, a wide
     * one and a fine one, so that neighbouring kingdoms grow into each other in long fingers instead of a straight line.
     */
    public static int region(double x, double z) {
        MapData m = MapData.get();
        double wx = x + 430.0 * Noise.fbm(x / 1700.0, z / 1700.0, 3, SEED + 7)
                + 140.0 * Noise.fbm(x / 330.0, z / 330.0, 2, SEED + 17);
        double wz = z + 430.0 * Noise.fbm(x / 1700.0 + 31.7, z / 1700.0 - 12.3, 3, SEED + 8)
                + 140.0 * Noise.fbm(x / 330.0 + 9.1, z / 330.0 - 4.4, 2, SEED + 18);
        int r = m.regionAt(m.px(wx), m.py(wz));
        if (r == 0) {
            r = m.regionAt(m.px(x), m.py(z));
        }
        if (r == 0) {
            r = m.nearestLandRegion(m.px(x), m.py(z));
        }
        return r == 0 ? Regions.JURA : r;
    }

    /** Region of the pixel, or of the nearest land pixel when the pixel itself is sea (the first half pixel of the coast). */
    private static int landRegion(MapData m, double px, double py) {
        int r = m.regionAt(px, py);
        return r == 0 ? m.nearestLandRegion(px, py) : r;
    }

    /** 0..1: how much of a river runs through this column. */
    public static double riverStrength(double x, double z) {
        MapData m = MapData.get();
        double px = m.px(x);
        double py = m.py(z);
        return riverStrength(x, z, coastDistance(x, z), m.baseAt(px, py), landRegion(m, px, py));
    }

    private static double riverStrength(double x, double z, double sd, double base, int region) {
        if (sd < -75.0 || base > 60.0) {
            return 0.0;
        }
        // no rivers in the mountains, the desert and the dragon lands
        if (region == Regions.DWARGON || region == Regions.BARREN || region == Regions.DRAGONS) {
            return 0.0;
        }
        double rv = Math.abs(Noise.fbm(x / 2400.0, z / 2400.0, 2, SEED + 6));
        // the river gets wider and its banks flatter towards the coast, so it runs out into the sea like a delta
        double mouth = 1.0 - smooth(sd / 260.0);
        double width = 0.012 * (1.0 + 0.6 * mouth);
        double r = 1.0 - smooth((rv - 0.0015) / width);
        if (r <= 0.0) {
            return 0.0;
        }
        double fade = 1.0 - smooth((base - 30.0) / 30.0);
        if (sd < -40.0) {
            fade *= 1.0 - smooth((-sd - 40.0) / 35.0);   // far offshore the sea floor is deep anyway
        }
        return r * fade;
    }

    /** Terrain without landmark plateaus. Also used to find the ground level of landmarks. */
    public static double rawHeight(double x, double z) {
        MapData m = MapData.get();
        double px = m.px(x);
        double py = m.py(z);
        double sd = m.sdfBlocks(px, py) + 70.0 * Noise.fbm(x / 600.0, z / 600.0, 3, SEED + 1);

        if (sd < 0.0) {
            // sea: the floor drops below 54 within ~50 blocks so that the water really fills it
            double s = -sd;
            double hs = SHORE
                    - 11.0 * smooth(s / 60.0)
                    - 24.0 * smooth(s / 1600.0)
                    + 2.5 * Noise.fbm(x / 200.0, z / 200.0, 3, SEED + 5) * smooth(s / 300.0);
            if (s < 75.0 && hs > RIVER_BED) {
                double river = riverStrength(x, z, sd, 0.0, landRegion(m, px, py));
                if (river > 0.0) {
                    double bed = RIVER_BED + 1.5 * Noise.fbm(x / 90.0, z / 90.0, 2, SEED + 11);
                    hs += (bed - hs) * smooth(Math.min(1.0, river * 1.25));
                }
            }
            return hs;
        }

        double base = m.baseAt(px, py);
        double amp = m.ampAt(px, py);
        double ridgeMix = m.ridgeAt(px, py);
        double t = smooth(sd / 420.0);
        double beach = smooth(sd / 90.0);

        double big = Noise.fbm(x / 1100.0, z / 1100.0, 4, SEED + 2);
        double hill = Noise.fbm(x / 320.0, z / 320.0, 4, SEED + 9);
        double rid = 0.65 * Noise.ridged(x / 700.0, z / 700.0, 4, SEED + 3)
                + 0.35 * Noise.ridged(x / 330.0, z / 330.0, 3, SEED + 10);
        double soft = 0.45 * big + 1.3 * hill;
        double n = soft * (1.0 - ridgeMix) + rid * ridgeMix;
        double lift = Math.max(0.0, 0.5 * n + 0.5);
        double detail = Noise.fbm(x / 70.0, z / 70.0, 3, SEED + 4) * 2.5 * (0.3 + 0.7 * t);

        // some stretches of coast are steep (cliffs, headlands), others are gentle; both have hills behind them
        double cliff = smooth((Noise.fbm(x / 1500.0, z / 1500.0, 2, SEED + 21) + 0.1) / 0.7);
        double coastHill = (4.0 + 22.0 * cliff) * smooth((sd - 25.0) / 140.0) * (1.0 - smooth((sd - 350.0) / 450.0))
                * (0.45 + 0.55 * (0.5 + 0.5 * Noise.fbm(x / 140.0, z / 140.0, 3, SEED + 22)));
        // small bumps: without them a gentle slope shows up as wide one-block steps
        double rough = (2.4 * Noise.fbm(x / 36.0, z / 36.0, 2, SEED + 23)
                + 4.0 * Noise.fbm(x / 150.0, z / 150.0, 3, SEED + 24)) * smooth((sd - 12.0) / 70.0);

        double h = SHORE + 1.6 * beach + t * (base + amp * lift) + detail + coastHill + rough;
        // never dip under the beach line by accident (that would make dry pits); only rivers go lower
        h = Math.max(h, SHORE + 0.2);

        double river = riverStrength(x, z, sd, base, landRegion(m, px, py));
        if (river > 0.0) {
            double bed = RIVER_BED + 1.5 * Noise.fbm(x / 90.0, z / 90.0, 2, SEED + 11);
            if (h > bed) {
                // a wide flat river bed with soft banks
                h += (bed - h) * smooth(Math.min(1.0, river * 1.25));
            }
        }
        return Math.min(h, MAX_HEIGHT);
    }
}
