package com.tensuraworld.landmark;

import com.tensuraworld.map.Terrain;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The list of important places (tensura_world_landmarks.txt, made by tools/gen_landmarks.py).
 * Each line: "type x z seed". The terrain around a landmark is levelled (plateau) or raised (mound),
 * the buildings themselves are made by {@link Builders} while the chunks are decorated.
 */
public final class Landmarks {
    private Landmarks() {}

    public static final class Site {
        public final String type;
        public final int x;
        public final int z;
        public final long seed;
        /** Half axes of a zone (type "dwarf_zone"), 0 for all other sites. */
        final int rx;
        final int rz;
        private volatile int ground = Integer.MIN_VALUE;
        private volatile double zoneBase = Double.NaN;
        private volatile double padTarget = Double.NaN;

        Site(String type, int x, int z, long seed, int rx, int rz) {
            this.type = type;
            this.x = x;
            this.z = z;
            this.seed = seed;
            this.rx = rx;
            this.rz = rz;
        }

        /** y of the top solid block in the middle of the site (before any levelling). */
        public int groundY() {
            int g = ground;
            if (g == Integer.MIN_VALUE) {
                synchronized (this) {
                    if (ground == Integer.MIN_VALUE) {
                        ground = (int) Math.floor(Terrain.rawHeight(x, z));
                    }
                    g = ground;
                }
            }
            return g;
        }
    }

    private static final Site[] SITES = load();

    public static Site[] sites() {
        return SITES;
    }

    private static Site[] load() {
        List<Site> list = new ArrayList<>();
        try (InputStream in = Landmarks.class.getResourceAsStream("/tensura_world_landmarks.txt")) {
            if (in != null) {
                BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    String[] p = line.split("\\s+");
                    if (p.length >= 4) {
                        int rx = p.length >= 6 ? Integer.parseInt(p[4]) : 0;
                        int rz = p.length >= 6 ? Integer.parseInt(p[5]) : 0;
                        list.add(new Site(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Long.parseLong(p[3]), rx, rz));
                    }
                }
            }
        } catch (IOException | NumberFormatException e) {
            // a broken landmark file must never crash the world: just build no landmarks
            list.clear();
        }
        return list.toArray(new Site[0]);
    }

    /** Radius of the completely flat area (blocks). 0 = no plateau. */
    static int flatRadius(String type) {
        switch (type) {
            case "dwarf_village":
                return 42;
            case "elf_village":
                return 40;
            case "castle_west":
            case "castle_east":
            case "castle_dwarf":
                return 56;
            case "labyrinth_gate":
                return 60;      // the Tensura labyrinth tree is big
            case "dwarf_pad":
                return 46;      // one Tensura dwarf village
            default:
                return 0;
        }
    }

    /** Radius where the plateau has faded back into the natural terrain. */
    static int blendRadius(String type) {
        return flatRadius(type) + ("dwarf_pad".equals(type) || "labyrinth_gate".equals(type) ? 44 : 36);
    }

    /** Height of the mound (only Veldora's cave sits in a hill). */
    static double moundHeight(String type) {
        return "veldora".equals(type) ? 42.0 : 0.0;
    }

    private static final double MOUND_SIGMA = 40.0;

    /** Sites without trees: elves, towns and the gate stand in a meadow. */
    static boolean wantsClearing(String type) {
        switch (type) {
            case "elf_village":
            case "castle_west":
            case "castle_east":
            case "castle_dwarf":
                return true;
            default:
                return false;
        }
    }

    private static double smooth(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        if (t >= 1.0) {
            return 1.0;
        }
        return t * t * (3.0 - 2.0 * t);
    }

    /** 0 outside, 1 inside the ellipse falloff (1 at the core, fading to 0 at 1.2 x the radius). */
    private static double zoneWeight(Site z, int x, int z2) {
        double dx = (x - z.x) / (double) z.rx;
        double dz = (z2 - z.z) / (double) z.rz;
        double d = Math.sqrt(dx * dx + dz * dz);
        return 1.0 - smooth((d - 0.75) / 0.45);
    }

    /** Average natural height of the villages inside a zone: the level of the "city plateau". */
    private static double zoneBase(Site zone) {
        double b = zone.zoneBase;
        if (Double.isNaN(b)) {
            double sum = 0.0;
            int n = 0;
            for (Site st : SITES) {
                if ("dwarf_pad".equals(st.type) && zoneWeight(zone, st.x, st.z) > 0.5) {
                    sum += st.groundY();
                    n++;
                }
            }
            b = n > 0 ? sum / n : Terrain.rawHeight(zone.x, zone.z);
            zone.zoneBase = b;
        }
        return b;
    }

    /** Height at the middle of a village pad after the zone has been flattened (the pad is levelled to this). */
    private static double padTarget(Site pad) {
        double t = pad.padTarget;
        if (Double.isNaN(t)) {
            t = pad.groundY() + 0.5;
            for (Site z : SITES) {
                if ("dwarf_zone".equals(z.type)) {
                    double w = zoneWeight(z, pad.x, pad.z);
                    if (w > 0.0) {
                        double base = zoneBase(z);
                        double raw = pad.groundY() + 0.5;
                        t = raw - 0.8 * (raw - base) * w;
                    }
                }
            }
            pad.padTarget = t;
        }
        return t;
    }

    /** Applies the dwarf city plateaus, the village pads, the landmark plateaus and mounds to the natural terrain height h. */
    public static double adjust(int x, int z, double h) {
        for (Site st : SITES) {
            if ("dwarf_zone".equals(st.type)) {
                if (Math.abs(x - st.x) > st.rx * 1.25 || Math.abs(z - st.z) > st.rz * 1.25) {
                    continue;
                }
                double w = zoneWeight(st, x, z);
                if (w > 0.0) {
                    // the mountain flattens to a high plateau: only 20 % of the relief stays
                    h -= 0.8 * (h - zoneBase(st)) * w;
                }
            }
        }
        for (Site st : SITES) {
            int dx = x - st.x;
            int dz = z - st.z;
            long d2 = (long) dx * dx + (long) dz * dz;
            double mound = moundHeight(st.type);
            if (mound > 0.0) {
                if (d2 < 150L * 150L) {
                    double g = Math.exp(-d2 / (2.0 * MOUND_SIGMA * MOUND_SIGMA));
                    h += mound * g;
                }
                continue;
            }
            int flat = flatRadius(st.type);
            if (flat == 0) {
                continue;
            }
            int blend = blendRadius(st.type);
            if (d2 >= (long) blend * blend) {
                continue;
            }
            double d = Math.sqrt((double) d2);
            double w = 1.0 - smooth((d - flat) / (blend - flat));
            double target = "dwarf_pad".equals(st.type) ? padTarget(st) : st.groundY() + 0.5;
            h += (target - h) * w;
        }
        return h;
    }

    /** What a column wants as biome: 0 = nothing special, 1 = dwarf city zone, 2 = core of a dwarf village, 3 = forest around the labyrinth gate. */
    public static int zone(int x, int z) {
        int result = 0;
        for (Site st : SITES) {
            long dx = x - st.x;
            long dz = z - st.z;
            switch (st.type) {
                case "dwarf_zone":
                    if (Math.abs(dx) < st.rx * 1.1 && Math.abs(dz) < st.rz * 1.1 && zoneWeight(st, x, z) > 0.35 && result < 1) {
                        result = 1;
                    }
                    break;
                case "dwarf_pad":
                    if (dx * dx + dz * dz < 62L * 62L) {
                        result = 2;
                    }
                    break;
                case "labyrinth_gate":
                    if (dx * dx + dz * dz < 90L * 90L && result < 3) {
                        result = 3;
                    }
                    break;
                default:
                    break;
            }
        }
        return result;
    }

    /** True where a site wants a tree-free meadow (used by the biome source). */
    public static boolean clearing(int x, int z) {
        for (Site st : SITES) {
            if (!wantsClearing(st.type)) {
                continue;
            }
            int r = flatRadius(st.type) + 6;
            int dx = x - st.x;
            int dz = z - st.z;
            if ((long) dx * dx + (long) dz * dz < (long) r * r) {
                return true;
            }
        }
        return false;
    }
}
