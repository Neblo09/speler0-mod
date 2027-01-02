package nl.neblo09.huizeneter;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

/**
 * Waar alles ligt. Vanaf de village loopt het verhaal in een rechte richting:
 * village - eerste gevallen huis - huizenveld - grot - nethergebied.
 * a = afstand langs die richting, b = opzij.
 */
final class Route {
    static BlockPos o = BlockPos.ZERO;
    static Direction d = Direction.NORTH;
    static int a0, mond, f0, f1;
    /** minX minY minZ maxX maxY maxZ van de huizen die er nog staan */
    static final List<int[]> huizen = new ArrayList<>();
    static final Map<String, Vec3> PUNT = new LinkedHashMap<>();
    private static Random r = new Random();
    private static ServerLevel l;

    static int x(double a, double b) { return o.getX() + (int) Math.round(d.getStepX() * a + d.getClockWise().getStepX() * b); }
    static int z(double a, double b) { return o.getZ() + (int) Math.round(d.getStepZ() * a + d.getClockWise().getStepZ() * b); }
    static double a(Vec3 p) { return (p.x - o.getX() - 0.5) * d.getStepX() + (p.z - o.getZ() - 0.5) * d.getStepZ(); }
    static double b(Vec3 p) { return (p.x - o.getX() - 0.5) * d.getClockWise().getStepX() + (p.z - o.getZ() - 0.5) * d.getClockWise().getStepZ(); }
    static Vec3 vec(double a, double y, double b) { return new Vec3(x(a, b) + 0.5, y, z(a, b) + 0.5); }
    static Vec3 opGrond(ServerLevel l, double a, double b) { return vec(a, Blokken.grond(l, x(a, b), z(a, b)) + 1, b); }

    // ---------------- de loop van de grot ----------------
    record Stuk(double a, double b, double breed, double hoog, double y, boolean uitgang, double rand) {}
    private static final List<Stuk> GROT = new ArrayList<>();

    static List<Stuk> grot() {
        if (!GROT.isEmpty()) return GROT;
        double[][] in = {{0, 0, 13, 23}, {25, 6, 11, 20}, {50, -8, 11, 20}, {76, 0, 12, 21}, {100, 0, 25, 31}};
        double[][] uit = {{102, 14, 13, 23}, {114, 38, 10, 20}, {137, 41, 10, 20}, {160, 30, 12, 21}};
        lijn(in, false);
        lijn(uit, true);
        return GROT;
    }

    private static void lijn(double[][] k, boolean uitgang) {
        for (int i = 0; i + 1 < k.length; i++) {
            double len = Math.hypot(k[i + 1][0] - k[i][0], k[i + 1][1] - k[i][1]);
            for (double t = 0; t < len || i + 2 == k.length && t < len + 0.5; t++) {
                double f = t / len, s = f * f * (3 - 2 * f), a = k[i][0] + (k[i + 1][0] - k[i][0]) * f, b = k[i][1] + (k[i + 1][1] - k[i][1]) * s;
                double y = f0 + (f1 - f0) * Math.clamp((a < 104 ? Math.min(a, 78) : a - 26) / 134.0, 0, 1);
                GROT.add(new Stuk(mond + a, b, k[i][2] + (k[i + 1][2] - k[i][2]) * s, k[i][3] + (k[i + 1][3] - k[i][3]) * s, Math.round(y), uitgang, uitgang ? 160 - a : a));
            }
        }
    }

    static void opnieuw() {
        GROT.clear();
        huizen.clear();
        PUNT.clear();
    }

    static Vec3 inGrot(double s, double opzij) {
        for (Stuk k : grot()) if (!k.uitgang && k.a >= mond + s) return vec(k.a, k.y + 1, k.b + opzij);
        return PUNT.get("zaal");
    }

    /** de vluchtroute van het monster, door de zijgang naar buiten */
    static List<Vec3> vlucht() {
        List<Vec3> v = new ArrayList<>();
        int i = 0;
        for (Stuk k : grot()) if (k.uitgang && i++ % 5 == 0) v.add(vec(k.a, k.y + 1, k.b));
        return v;
    }

    // ---------------- zoeken ----------------
    private record Plek(BlockPos p, Direction d, double score) {}

    static boolean bouw(ServerLevel level) {
        l = level;
        long t0 = System.currentTimeMillis();
        opnieuw();
        var reg = l.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var gen = l.getChunkSource().getGenerator();
        BlockPos begin = l.getRespawnData().pos();
        Plek best = null;
        List<BlockPos> gehad = new ArrayList<>();
        int[][] om = {{0, 0}, {1100, 0}, {-1100, 0}, {0, 1100}, {0, -1100}, {1800, 1800}, {-1800, -1800}, {1800, -1800}};
        for (int[] q : om) {
            var v = gen.findNearestMapStructure(l, HolderSet.direct(reg.getOrThrow(BuiltinStructures.VILLAGE_PLAINS)), begin.offset(q[0], 0, q[1]), 24, false);
            if (v == null || gehad.contains(v.getFirst())) continue;
            gehad.add(v.getFirst());
            for (Direction k : Direction.Plane.HORIZONTAL) {
                double s = score(v.getFirst(), k);
                if (best == null || s < best.score) best = new Plek(v.getFirst(), k, s);
            }
            LogUtils.getLogger().info("huizeneter: village {} beste score {} na {} ms", v.getFirst().toShortString(), best.score, System.currentTimeMillis() - t0);
            if (best.score < 22) break;
        }
        if (best == null) {
            BlockPos v = l.findNearestMapStructure(StructureTags.VILLAGE, begin, 100, false);
            if (v == null) return false;
            for (Direction k : Direction.Plane.HORIZONTAL) {
                double s = score(v, k);
                if (best == null || s < best.score) best = new Plek(v, k, s);
            }
        }
        StructureStart start = null;
        for (var e : l.getChunk(best.p.getX() >> 4, best.p.getZ() >> 4).getAllStarts().entrySet())
            if (e.getValue().isValid() && reg.wrapAsHolder(e.getKey()).is(StructureTags.VILLAGE)) start = e.getValue();
        if (start == null) return false;
        d = best.d;
        r = new Random(l.getSeed() ^ 4242);
        BlockPos m = start.getPieces().get(0).getBoundingBox().getCenter();
        o = new BlockPos(m.getX(), 0, m.getZ());
        double ver = 30, terug = 30;
        for (var p : start.getPieces()) {
            BoundingBox g = p.getBoundingBox();
            for (int[] h : new int[][] {{g.minX(), g.minZ()}, {g.maxX(), g.maxZ()}, {g.minX(), g.maxZ()}, {g.maxX(), g.minZ()}}) {
                double a = a(new Vec3(h[0], 0, h[1])), b = b(new Vec3(h[0], 0, h[1]));
                if (Math.abs(b) < 30) ver = Math.max(ver, a);
                terug = Math.max(terug, -a);
            }
        }
        a0 = (int) Math.min(ver, 85);
        mond = a0 + 200;
        for (double a = -terug - 60; a <= mond + 320; a += 8) for (double b = -84; b <= 84; b += 8) l.getChunk(x(a, b) >> 4, z(a, b) >> 4);
        LogUtils.getLogger().info("huizeneter: stukken geladen na {} ms", System.currentTimeMillis() - t0);
        droog();
        dorp(start);
        // beginplek: een open plek vanwaar je de village ziet liggen
        double sp = -Math.min(terug, 70) - 22;
        Vec3 s = null;
        double beste = 1e9;
        for (int a = -96; a <= -44; a += 6) for (int b = -66; b <= 66; b += 6) {
            double afst = Math.hypot(a, b);
            if (afst < 58 || afst > 92) continue;
            int y = Blokken.grond(l, x(a, b), z(a, b)), bomen = 0;
            if (!l.getBlockState(new BlockPos(x(a, b), y, z(a, b))).getFluidState().isEmpty() || l.getHeight(Heightmap.Types.MOTION_BLOCKING, x(a, b), z(a, b)) > y + 1) continue;
            double dicht = 0;
            for (double f = 0.04; f < 0.8; f += 0.04) {
                int px = x(a * (1 - f), b * (1 - f)), pz = z(a * (1 - f), b * (1 - f)), g = Blokken.grond(l, px, pz);
                if (l.getHeight(Heightmap.Types.MOTION_BLOCKING, px, pz) > g + 2) dicht += 3;
                if (g > y + 1) dicht += 1.5;
                if (!l.getBlockState(new BlockPos(px, g, pz)).getFluidState().isEmpty()) dicht += 1;
            }
            dicht += Math.abs(afst - 70) * 0.08;
            if (dicht < beste) {
                beste = dicht;
                s = opGrond(l, a, b);
            }
        }
        for (int b : new int[] {0, 12, -12, 24, -24, 40, -40}) {
            if (s != null) break;
            int y = Blokken.grond(l, x(sp, b), z(sp, b));
            if (l.getBlockState(new BlockPos(x(sp, b), y, z(sp, b))).getFluidState().isEmpty() && l.getHeight(Heightmap.Types.MOTION_BLOCKING, x(sp, b), z(sp, b)) <= y + 1) s = opGrond(l, sp, b);
        }
        PUNT.put("spawn", s == null ? opGrond(l, 0, 0) : s);
        PUNT.put("h1", opGrond(l, a0 + 48, 0));
        berg();
        LogUtils.getLogger().info("huizeneter: berg na {} ms", System.currentTimeMillis() - t0);
        nether();
        LogUtils.getLogger().info("huizeneter: alles klaar na {} ms, village {}, richting {}, huizen {}, grot op {}, vloer {} tot {}", System.currentTimeMillis() - t0, o.toShortString(), d, huizen.size(), mond, f0, f1);
        return true;
    }

    private static double score(BlockPos v, Direction k) {
        var gen = l.getChunkSource().getGenerator();
        var rs = l.getChunkSource().randomState();
        int nat = 0, n = 0, min = 999, max = -999;
        double ruw = 0;
        int vorig = -1;
        for (int a = 50; a <= 540; a += 24) {
            for (int b = -40; b <= 40; b += 40) {
                int px = v.getX() + k.getStepX() * a + k.getClockWise().getStepX() * b, pz = v.getZ() + k.getStepZ() * a + k.getClockWise().getStepZ() * b;
                int h = gen.getBaseHeight(px, pz, Heightmap.Types.OCEAN_FLOOR_WG, l, rs);
                n++;
                if (h < l.getSeaLevel()) nat++;
                min = Math.min(min, h);
                max = Math.max(max, h);
                if (b == 0) {
                    if (vorig > 0) ruw += Math.abs(h - vorig);
                    vorig = h;
                }
            }
        }
        for (int i = -56; i <= 56; i += 14) for (int j = -56; j <= 56; j += 28) { // de village zelf ook graag vlak
            int h = gen.getBaseHeight(v.getX() + i, v.getZ() + j, Heightmap.Types.OCEAN_FLOOR_WG, l, rs), h2 = gen.getBaseHeight(v.getX() + i + 7, v.getZ() + j, Heightmap.Types.OCEAN_FLOOR_WG, l, rs);
            ruw += Math.abs(h - h2) * 0.5;
            if (h < l.getSeaLevel()) ruw += 1.5;
        }
        return 90.0 * nat / n + (max - min) * 0.25 + ruw * 0.12;
    }

    // ---------------- grond ----------------
    /** Water op de route dichtgooien, zodat je nergens hoeft te zwemmen. */
    private static void droog() {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int a = a0 + 15; a <= mond + 310; a++) for (int b = -66; b <= 66; b++) {
            int x = x(a, b), z = z(a, b), y = Blokken.grond(l, x, z);
            if (l.getBlockState(p.set(x, y, z)).getFluidState().isEmpty() && !l.getBlockState(p).is(Blocks.ICE)) continue;
            l.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), Blokken.STIL);
            for (int q = y - 1; q > y - 40; q--) {
                BlockState s = l.getBlockState(p.set(x, q, z));
                if (s.getFluidState().isEmpty() && !s.canBeReplaced() && !s.is(Blocks.ICE)) break;
                l.setBlock(p, Blocks.DIRT.defaultBlockState(), Blokken.STIL);
            }
        }
    }

    static void kaal(ServerLevel l, int x, int z, int g) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = l.getHeight(Heightmap.Types.WORLD_SURFACE, x, z); y > g; y--) if (!l.getBlockState(p.set(x, y, z)).isAir()) l.setBlock(p, Blokken.LUCHT, Blokken.STIL);
    }

    private static String kies(String... k) { return k[r.nextInt(k.length)]; }
    private static double ruis(double x, double z) { return Math.sin(x * 0.13 + Math.sin(z * 0.09) * 2.1) * 0.5 + Math.sin(z * 0.17 + Math.cos(x * 0.07) * 2.4) * 0.3 + Math.sin((x + z) * 0.31) * 0.2; }

    /** Gat waar een huis stond. */
    static void krater(ServerLevel l, int[] h, int g, Random r) {
        double mx = (h[0] + h[3]) / 2.0, mz = (h[2] + h[5]) / 2.0, rx = (h[3] - h[0]) / 2.0 + 1.6, rz = (h[5] - h[2]) / 2.0 + 1.6;
        String[] k = {"dirt", "dirt", "coarse_dirt", "coarse_dirt", "rooted_dirt", "gravel", "cobblestone"};
        for (int x = h[0] - 2; x <= h[3] + 2; x++) for (int z = h[2] - 2; z <= h[5] + 2; z++) {
            double e = Math.pow(Math.abs(x - mx) / rx, 3) + Math.pow(Math.abs(z - mz) / rz, 3) + r.nextDouble() * 0.12;
            boolean in = x >= h[0] && x <= h[3] && z >= h[2] && z <= h[5];
            if (e > 1 && !in) continue;
            int diep = e > 1 ? 1 : 1 + (int) Math.round(3.2 * (1 - e));
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int y = h[4] + 3; y > g - diep; y--) if ((in || y <= g + 1) && !l.getBlockState(p.set(x, y, z)).isAir()) l.setBlock(p, Blokken.LUCHT, Blokken.STIL);
            for (int y = g - diep; y > g - diep - 2; y--) l.setBlock(p.set(x, y, z), Blokken.blok(l, k[r.nextInt(k.length)]), Blokken.STIL);
        }
    }

    /** Sleepspoor: omgewoelde grond, stenen, glas, planken. */
    static void spoor(ServerLevel l, double x0, double z0, double x1, double z1, double dicht, Random r) {
        double len = Math.hypot(x1 - x0, z1 - z0), ux = (x1 - x0) / len, uz = (z1 - z0) / len;
        List<BlockPos> gezet = new ArrayList<>();
        for (double t = 0; t < len; t += 0.7) {
            double zw = Math.sin(t * 0.12) * 2.2;
            for (int i = 0; i < 3; i++) {
                if (r.nextDouble() > dicht) continue;
                double s = zw + r.nextGaussian() * 1.7;
                int x = (int) Math.floor(x0 + ux * t - uz * s), z = (int) Math.floor(z0 + uz * t + ux * s), y = Blokken.grond(l, x, z);
                BlockPos p = new BlockPos(x, y, z);
                if (!Blokken.natuur(l.getBlockState(p))) continue;
                int q = r.nextInt(40);
                if (q < 22) l.setBlock(p, Blokken.blok(l, q < 11 ? "coarse_dirt" : q < 17 ? "dirt" : q < 20 ? "gravel" : "rooted_dirt"), Blokken.STIL);
                BlockPos b = p.above();
                if (q >= 24 && (l.getBlockState(b).isAir() || l.getBlockState(b).canBeReplaced())) {
                    String n = q < 27 ? "glass_pane" : q < 31 ? "cobblestone" : q < 34 ? "oak_planks" : q < 35 ? "oak_stairs[facing=" + (r.nextBoolean() ? "north" : "east") + "]" : q < 37 ? "cobblestone_slab" : q < 38 ? "stripped_oak_log[axis=" + (r.nextBoolean() ? "x" : "z") + "]" : q < 39 ? "glass" : "dirt";
                    l.setBlock(b, Blokken.blok(l, n), Blokken.STIL);
                    gezet.add(b);
                } else if (q < 8 && l.getBlockState(b).canBeReplaced() && !l.getBlockState(b).isAir()) l.setBlock(b, Blokken.LUCHT, Blokken.STIL);
            }
        }
        Blokken.aansluiten(l, gezet);
    }

    /** Afdruk van een voet van 14 blokken lang. */
    static void voet(ServerLevel l, double x, double z, double hoek, boolean nether, Random r) {
        double c = Math.cos(hoek), s = Math.sin(hoek);
        int g = Blokken.grond(l, (int) x, (int) z);
        for (int i = -9; i <= 9; i++) for (int j = -9; j <= 9; j++) {
            double f = i * c + j * s, q = -i * s + j * c;
            boolean zool = Math.pow(q / 3.3, 2) + Math.pow((f + 1) / 5.2, 2) < 1, teen = false;
            for (int k = 0; k < 4; k++) teen |= Math.hypot(q - (k * 2.3 - 3.45), (f - 6.2 + Math.abs(k - 1.5) * 0.7) * 0.62) < 1.05;
            if (!zool && !teen) continue;
            int px = (int) Math.floor(x + i), pz = (int) Math.floor(z + j), y = Blokken.grond(l, px, pz);
            if (Math.abs(y - g) > 2 || !Blokken.natuur(l.getBlockState(new BlockPos(px, y, pz)))) continue;
            int diep = zool && Math.pow(q / 2.4, 2) + Math.pow((f + 1) / 4.2, 2) < 1 ? 2 : 1;
            kaal(l, px, pz, y);
            for (int k = 0; k < diep; k++) l.setBlock(new BlockPos(px, y - k, pz), Blokken.LUCHT, Blokken.STIL);
            String[] n = nether ? new String[] {"blackstone", "blackstone", "soul_soil", "magma_block", "basalt"} : new String[] {"coarse_dirt", "coarse_dirt", "dirt", "netherrack", "packed_mud"};
            Blokken.zet(l, px, y - diep, pz, n[r.nextInt(n.length)]);
        }
    }

    /** Een stuk losse huismuur met bloed erop. kijkt = kant waar je hem leest. */
    static void muurstuk(ServerLevel l, BlockPos voet, Direction kijkt, int tekst, String... blok) {
        Direction op = kijkt.getClockWise();
        for (int i = -2; i <= 2; i++) for (int y = -2; y < 4; y++) {
            if (Math.abs(i) == 2 && y > 1 + (i > 0 ? 1 : 0)) continue;
            Blokken.zet(l, voet.relative(op, i).above(y), blok[Math.floorMod(i * 7 + y * 3, blok.length)]);
        }
        for (int i = -1; i <= 1; i++) for (int y = 0; y < 3; y++) l.setBlock(voet.relative(kijkt).relative(op, i).above(y), Blokken.LUCHT, Blokken.STIL);
        Bloed.zet(l, voet.relative(kijkt).above(1), kijkt, tekst);
    }

    // ---------------- de village ----------------
    private static void dorp(StructureStart start) {
        List<int[]> alle = new ArrayList<>();
        for (var p : start.getPieces()) {
            BoundingBox g = p.getBoundingBox();
            String n = p instanceof PoolElementStructurePiece e ? e.getElement().toString() : "";
            if (!n.contains("houses/") || n.contains("farm") || n.contains("pen") || n.contains("stable") || n.contains("accessory")) continue;
            if (g.getXSpan() < 5 || g.getZSpan() < 5 || g.getYSpan() < 5) continue;
            alle.add(new int[] {g.minX(), g.minY(), g.minZ(), g.maxX(), g.maxY(), g.maxZ()});
        }
        alle.sort(Comparator.comparingInt(h -> (h[3] - h[0]) * (h[5] - h[2])));
        LogUtils.getLogger().info("huizeneter: {} huizen in de village", alle.size());
        List<int[]> weg = new ArrayList<>();
        int hoeveel = Math.min(4, Math.max(1, alle.size() / 3));
        List<int[]> klein = new ArrayList<>(alle.subList(0, Math.max(1, alle.size() * 2 / 3)));
        Collections.shuffle(klein, r);
        for (int[] h : klein) if (weg.size() < hoeveel && (h[3] - h[0]) < 13 && (h[5] - h[2]) < 13) weg.add(h);
        huizen.addAll(alle);
        huizen.removeAll(weg);
        int nr = 0;
        for (int[] h : weg) {
            int g = rand(h);
            krater(l, h, g, r);
            double mx = (h[0] + h[3]) / 2.0, mz = (h[2] + h[5]) / 2.0;
            // de deur staat er nog
            BlockPos dr = new BlockPos(h[3] + 1, g + 1, (int) mz);
            Blokken.zet(l, dr.below(), "cobblestone");
            Blokken.zet(l, dr, "oak_door[facing=west,half=lower]");
            Blokken.zet(l, dr.above(), "oak_door[facing=west,half=upper]");
            String[] t = {"hier woonden|Jan en Mia|(en het huis)", "ons huis was|hier gisteren|nog", "niet meer|binnen slapen", "het was zo|snel weg.|van BOVEN"};
            Blokken.bord(l, dr.offset(1, 0, 2).atY(Blokken.grond(l, dr.getX() + 1, dr.getZ() + 2) + 1), 12, t[nr % t.length]);
            // sleepspoor dat nergens heen gaat
            double hoek = Math.atan2(mz - o.getZ(), mx - o.getX()) + (r.nextDouble() - 0.5) * 0.9, ver = 26 + r.nextInt(14);
            for (int i = 0; i < 24 && (Math.abs(Blokken.grond(l, (int) (mx + Math.cos(hoek) * ver), (int) (mz + Math.sin(hoek) * ver)) - g) > 4 || Math.abs(Blokken.grond(l, (int) (mx + Math.cos(hoek) * ver / 2), (int) (mz + Math.sin(hoek) * ver / 2)) - g) > 4); i++) hoek += 0.7; // niet een ravijn in
            double ex = mx + Math.cos(hoek) * ver, ez = mz + Math.sin(hoek) * ver;
            spoor(l, mx + Math.cos(hoek) * 5, mz + Math.sin(hoek) * 5, ex, ez, 0.75, r);
            if (nr == 0) voet(l, ex, ez, hoek, false, r);
            PUNT.put("krater" + nr, new Vec3(mx, g + 1, mz));
            PUNT.put("einde" + nr, new Vec3(ex, Blokken.grond(l, (int) ex, (int) ez) + 1, ez));
            nr++;
        }
        // een hap uit een dak
        if (huizen.size() > 3) {
            int[] h = huizen.get(huizen.size() - 1);
            BlockPos.betweenClosed(h[0], h[1], h[2], h[3], h[4], h[5]).forEach(p -> {
                if (p.distToCenterSqr(h[3], h[4], h[5]) < 15 + r.nextInt(6)) l.setBlock(p, Blokken.LUCHT, Blokken.STIL);
            });
        }
        // bloed op de muren
        int[] t = {Bloed.DEUREN, Bloed.BOVEN, Bloed.HAND, Bloed.STIL, Bloed.HAND, Bloed.HONGER};
        int i = 0;
        List<int[]> door = new ArrayList<>(huizen);
        Collections.shuffle(door, r);
        for (int[] h : door) if (i < t.length && opMuur(h, t[i])) i++;
        LogUtils.getLogger().info("huizeneter: {} bloedteksten in de village, {} huizen weg", i, weg.size());
        // tellen
        Vec3 m = opGrond(l, 4, 7);
        int n = alle.size();
        Blokken.bord(l, vrij(m), 0, n + " huizen|" + (n - 1) + " huizen|" + (n - 2) + " huizen|" + (n - weg.size()) + " huizen");
        Blokken.bord(l, vrij(opGrond(l, -24, 3)), d.getAxis() == Direction.Axis.Z ? (d == Direction.NORTH ? 0 : 8) : (d == Direction.WEST ? 12 : 4), "doe GEEN|deuren open|hij hoort het");
        Blokken.bord(l, vrij(opGrond(l, 12, -9)), r.nextInt(16), "de grond|trilde|weer vannacht");
        BlockPos kb = vrij(opGrond(l, -6, -8));
        Blokken.kist(l, kb, "north", Blokken.boek("dagboek", "Mia", "dag 1\n\nHet huis van de smid is weg. Niet kapot. WEG. Er zit alleen nog een gat.", "dag 3\n\nWeer een huis. We hoorden eerst stappen. Heel langzaam. Heel zwaar.",
                "dag 4\n\nWe volgden het spoor. Glas, stenen, hout. En toen hield het gewoon op.\n\nAlsof het huis de lucht in ging.", "dag 6\n\nHij komt als hij een deur hoort. Doe ze niet open. DOE ZE NIET OPEN.", "dag 7\n\nik hoor st"),
                Blokken.spul("bread 9"), Blokken.spul("torch 12"), Blokken.spul("stone_sword"));
        Blokken.zet(l, BlockPos.containing(opGrond(l, -18, 10)).below(), "netherrack");
        voet(l, x(-30, 26), z(-30, 26), Math.atan2(d.getStepZ(), d.getStepX()), false, r);
    }

    private static BlockPos vrij(Vec3 v) {
        BlockPos p = BlockPos.containing(v);
        for (int i = 0; i < 12; i++) {
            BlockPos q = p.offset((i % 4) - (i / 4), 0, (i / 4) * 2 - (i % 3));
            q = q.atY(Blokken.grond(l, q.getX(), q.getZ()) + 1);
            if (Blokken.natuur(l.getBlockState(q.below())) && (l.getBlockState(q).isAir() || l.getBlockState(q).canBeReplaced())) return q;
        }
        return p;
    }

    /** grondhoogte net buiten een huis */
    static int rand(int[] h) {
        List<Integer> y = new ArrayList<>();
        for (int x = h[0] - 2; x <= h[3] + 2; x++) for (int z : new int[] {h[2] - 2, h[5] + 2}) y.add(Blokken.grond(Verhaal.wereld, x, z));
        for (int z = h[2] - 2; z <= h[5] + 2; z++) for (int x : new int[] {h[0] - 2, h[3] + 2}) y.add(Blokken.grond(Verhaal.wereld, x, z));
        Collections.sort(y);
        return Math.clamp(y.get(y.size() / 2), h[1] - 1, h[1] + 3);
    }

    /** Zoekt een recht stuk buitenmuur van drie bij drie. */
    private static boolean opMuur(int[] h, int tekst) {
        List<Direction> kant = new ArrayList<>(List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST));
        Collections.shuffle(kant, r);
        for (Direction k : kant) {
            Direction op = k.getClockWise();
            for (int y = h[1] + 1; y <= h[1] + 5; y++) for (int x = h[0]; x <= h[3]; x++) for (int z = h[2]; z <= h[5]; z++) {
                BlockPos m = new BlockPos(x, y, z);
                int vast = 0, vrij = 0;
                for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                    BlockPos p = m.relative(op, i).above(j);
                    BlockState s = l.getBlockState(p), v = l.getBlockState(p.relative(k));
                    if (s.isFaceSturdy(l, p, k)) vast++;
                    if (v.getCollisionShape(l, p.relative(k)).isEmpty() && l.getBrightness(net.minecraft.world.level.LightLayer.SKY, p.relative(k)) >= 0) vrij++;
                }
                if (vast < 9 || vrij < 9) continue;
                boolean buiten = true;
                for (int i = 1; i < 5; i++) buiten &= l.getBlockState(m.relative(k, i)).getCollisionShape(l, m.relative(k, i)).isEmpty();
                if (!buiten || Hulp.dak(l, m.relative(k, 2).below(2))) continue;
                for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (!l.getBlockState(m.relative(op, i).above(j).relative(k)).isAir()) l.setBlock(m.relative(op, i).above(j).relative(k), Blokken.LUCHT, Blokken.STIL);
                Bloed.zet(l, m.relative(k), k, tekst);
                PUNT.put("bloed" + tekst, Vec3.atCenterOf(m.relative(k, 5)));
                return true;
            }
        }
        return false;
    }

    // ---------------- de berg met de grot ----------------
    private static void berg() {
        f0 = Blokken.grond(l, x(mond, 0), z(mond, 0));
        f1 = Blokken.grond(l, x(mond + 162, 30), z(mond + 162, 30));
        GROT.clear();
        List<Stuk> g = grot();
        for (int a = mond - 24; a <= mond + 190; a++) for (int b = -66; b <= 84; b++) {
            Stuk k = null;
            double best = 1e9, af = 0;
            for (Stuk s : g) {
                double q = Math.hypot(a - s.a, b - s.b), e = q - s.breed;
                if (e < best) {
                    best = e;
                    k = s;
                    af = q;
                }
            }
            int x = x(a, b), z = z(a, b);
            double n = ruis(x, z), n2 = ruis(x * 2.3 + 40, z * 2.3);
            best += n * 1.6;
            if (best > 30) continue;
            int gr = Blokken.grond(l, x, z), y0 = (int) k.y;
            double rand = Math.clamp((k.rand + 3) / 17, 0, 1), val = Math.clamp(1 - Math.max(0, best - 2) / 27, 0, 1);
            val = val * val * (3 - 2 * val);
            int top = (int) Math.round(y0 + (k.hoog + 9) * rand * val + n * 3.5 * val + n2 * 2 * val);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            boolean hel = k.uitgang && k.rand < 60;
            if (top > gr || best < 3) kaal(l, x, z, gr);
            for (int y = gr + 1; y <= top; y++) {
                String s = y > top - 2 && !hel && n2 > -0.1 ? (y == top ? "grass_block" : "dirt") : hel ? (n2 > 0.1 ? "netherrack" : "blackstone") : n2 > 0.35 ? "andesite" : n2 < -0.35 ? "tuff" : "stone";
                l.setBlock(p.set(x, y, z), Blokken.blok(l, s), Blokken.STIL);
            }
            if (top > gr) l.setBlock(p.set(x, gr, z), Blokken.blok(l, "stone"), Blokken.STIL);
            if (best > 3) continue;
            boolean open = best < 0;
            int plafond = open ? y0 + (int) Math.round(k.hoog * (0.2 + 0.8 * Math.sqrt(Math.max(0, 1 - Math.pow(af / (k.breed + 1.5), 2)))) + n2 * 2) : y0;
            int hoog = Math.max(top, gr);
            for (int y = y0 - 3; y <= y0 + k.hoog + 3 && y <= hoog; y++) {
                p.set(x, y, z);
                if (open && y > y0 && y <= plafond) {
                    l.setBlock(p, Blokken.LUCHT, Blokken.STIL);
                    continue;
                }
                BlockState s = l.getBlockState(p);
                double w = k.a - mond;
                boolean heet = w > 70 || k.uitgang;
                if (y <= y0 || !s.isSolidRender() || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || n2 > 0.2) {
                    String t = y == y0 ? (heet ? kies("netherrack", "netherrack", "blackstone", "gravel", "soul_soil") : kies("gravel", "stone", "coarse_dirt", "coarse_dirt", "cobbled_deepslate", "tuff"))
                            : heet && n > -0.2 ? kies("netherrack", "blackstone", "blackstone") : n > 0.1 ? "deepslate" : n < -0.3 ? "tuff" : "stone";
                    l.setBlock(p, Blokken.blok(l, t), Blokken.STIL);
                }
            }
            // druipsteen
            if (open && best < -2 && plafond < hoog - 1 && r.nextInt(46) == 0) {
                int len = 2 + r.nextInt(5);
                for (int i = 0; i < len; i++) l.setBlock(p.set(x, plafond - i, z), Blokken.blok(l, k.uitgang ? "basalt" : "dripstone_block"), Blokken.STIL);
            }
            if (open && r.nextInt(150) == 0) l.setBlock(p.set(x, y0 + 1, z), Blokken.blok(l, kies("bone_block[axis=x]", "cobblestone", "oak_planks", "oak_fence", "glass", "bone_block")), Blokken.STIL);
        }
        // tanden in de opening
        Stuk in = g.get(17);
        for (int b = -9; b <= 9; b += 3) for (int kant = 0; kant < 2; kant++) {
            int x = x(in.a, in.b + b + kant), z = z(in.a, in.b + b + kant), y = (int) in.y + 1;
            while (y < in.y + 30 && l.getBlockState(new BlockPos(x, y, z)).isAir()) y++;
            if (y > in.y + 27) continue;
            int len = 3 + (Math.abs(b) % 2) * 2 + r.nextInt(2);
            for (int i = 0; i < len - kant * 2; i++) Blokken.zet(l, x, y - 1 - i, z, i == 0 ? "calcite" : "bone_block");
        }
        // licht, net genoeg
        for (int i = 8; i < g.size(); i += 5) {
            Stuk s = g.get(i);
            int kant = i % 2 == 0 ? 6 : -6, sterk = i < 14 ? 9 : 15;
            licht(s.a, s.y + 3, s.b + kant, sterk);
            licht(s.a, s.y + 3, s.b, sterk - 2);
            licht(s.a, s.y + 10, s.b - kant, sterk);
        }
        double mid = mond + 100;
        for (int[] q : new int[][] {{0, 0}, {-12, 10}, {12, -10}, {-12, -12}, {14, 10}, {0, 17}, {0, -18}}) {
            licht(mid + q[0], g.get(100).y + 5, q[1], 15);
            licht(mid + q[0] * 0.8, g.get(100).y + 16, q[1] * 0.8, 15);
        }
        PUNT.put("mond", vec(mond, f0 + 1, 0));
        PUNT.put("zaal", vec(mid + 6, g.get(100).y + 1, -5));
        PUNT.put("uitgang", vec(mond + 158, f1 + 1, 30));
        spullenInGrot(g);
        biome(mond + 12, mond + 150, -60, 60, Biomes.NETHER_WASTES, f0 - 20, f0 + 50, false);
    }

    /** Zet de verlichting opnieuw aan nu alles geladen is; tijdens het bouwen gaat er weleens licht verloren. */
    static void lichtAan(ServerLevel l) {
        int n = 0;
        for (Stuk s : grot()) for (int b = -22; b <= 22; b++) for (int y = 2; y < 20; y++) {
            BlockPos p = new BlockPos(x(s.a, s.b + b), (int) s.y + y, z(s.a, s.b + b));
            if (!Hulp.geladen(l, p)) continue;
            BlockState st = l.getBlockState(p);
            if (!st.is(Blocks.LIGHT) || !gehad.add(p)) continue;
            l.setBlock(p, Blokken.LUCHT, Blokken.STIL);
            l.setBlock(p, st, Blokken.STIL);
            n++;
        }
        gehad.clear();
        LogUtils.getLogger().info("huizeneter: {} lichten aan", n);
    }
    private static final java.util.Set<BlockPos> gehad = new java.util.HashSet<>();

    private static void licht(double a, double y, double b, int sterk) {
        BlockPos p = new BlockPos(x(a, b), (int) y, z(a, b));
        if (l.getBlockState(p).isAir()) Blokken.zet(l, p, "light[level=" + sterk + "]");
    }

    private static void spullenInGrot(List<Stuk> g) {
        List<Huis> h = new ArrayList<>(Huis.soorten(l));
        Collections.shuffle(h, r);
        int n = 0;
        // {langs, opzij, happen}
        for (double[] q : new double[][] {{21, -7, 2}, {37, 8, 3}, {58, -8, 3}, {68, 8, 3}}) {
            Vec3 v = inGrot(q[0], q[1]);
            h.get(n++).hap((int) q[2], r).kantel(Huis.stand(r.nextInt(4), 1 + r.nextInt(5))).zet(l, (int) Math.floor(v.x), (int) v.y - 1, (int) Math.floor(v.z));
        }
        double m = mond + 100, y = g.get(100).y;
        for (double hoek : new double[] {2.3, 2.9, 3.6, 4.2, 5.2, 5.9}) { // rond de eetzaal, niet voor de zijgang
            int x = x(m + Math.cos(hoek) * 19, Math.sin(hoek) * 19 * (Math.sin(hoek) > 0 ? 0.9 : 1)), z = z(m + Math.cos(hoek) * 19, Math.sin(hoek) * 19 * (Math.sin(hoek) > 0 ? 0.9 : 1));
            if (Math.abs(hoek - 2.9) < 0.1) continue; // ingang vrij
            h.get(n++).hap(3, r).kantel(Huis.stand(r.nextInt(4), r.nextInt(6))).zet(l, x, (int) y, z);
        }
        for (double[] q : new double[][] {{18, 4}, {33, -3}, {46, -5}, {61, 3}, {72, -6}, {84, 7}, {88, -9}}) {
            Vec3 v = inGrot(q[0], q[1]);
            BlockPos p = BlockPos.containing(v);
            while (!l.getBlockState(p).getCollisionShape(l, p).isEmpty() && p.getY() < v.y + 6) p = p.above();
            Dode.leg(l, Vec3.atBottomCenterOf(p), r.nextInt(360));
        }
        Direction terug = d.getOpposite();
        muurstuk(l, BlockPos.containing(inGrot(29, 4)), terug, Bloed.STIL, "oak_planks", "oak_planks", "stripped_oak_log");
        muurstuk(l, BlockPos.containing(inGrot(64, -4)), terug, Bloed.HOORT, "spruce_planks", "spruce_planks", "cobblestone");
        muurstuk(l, BlockPos.containing(inGrot(50, 6)), terug, Bloed.HAND, "oak_planks", "cobblestone", "oak_planks");
    }

    // ---------------- het stuk nether ----------------
    static double padB(double a) { // a vanaf de uitgang
        return 30 * (1 - Math.min(1, a / 105)) + 9 * Math.sin(a * 0.07);
    }

    private static void nether() {
        int z0 = mond + 156, kist = z0 + 112;
        double ca = z0 + 66, cb = 14;
        for (int a = z0 - 14; a <= z0 + 146; a++) for (int b = -52; b <= 80; b++) {
            int x = x(a, b), z = z(a, b);
            double n = ruis(x, z), n2 = ruis(z * 1.9, x * 1.9 + 70), e = Math.pow((a - ca) / 80, 2) + Math.pow((b - cb) / 62, 2) + n * 0.22;
            if (e > 1) {
                if (e < 1.35 && r.nextInt(4) == 0) {
                    BlockPos p = new BlockPos(x, Blokken.grond(l, x, z), z);
                    if (Blokken.natuur(l.getBlockState(p))) Blokken.zet(l, p, kies("netherrack", "coarse_dirt", "soul_soil"));
                }
                continue;
            }
            int g = Blokken.grond(l, x, z);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int y = l.getHeight(Heightmap.Types.WORLD_SURFACE, x, z); y > g; y--) {
                BlockState s = l.getBlockState(p.set(x, y, z));
                if (s.isAir()) continue;
                l.setBlock(p, s.is(BlockTags.LOGS) ? Blocks.CRIMSON_STEM.defaultBlockState() : s.is(BlockTags.LEAVES) ? (r.nextInt(40) == 0 ? Blocks.SHROOMLIGHT : Blocks.NETHER_WART_BLOCK).defaultBlockState() : Blokken.LUCHT, Blokken.STIL);
            }
            double pad = Math.abs(b - padB(a - z0)), bijKist = Math.hypot(a - kist, b);
            String top = n2 > 0.42 ? "crimson_nylium" : n2 > 0.25 ? "netherrack" : n2 > 0 ? kies("netherrack", "netherrack", "crimson_nylium") : n2 > -0.3 ? "netherrack" : n2 > -0.5 ? "soul_sand" : kies("blackstone", "basalt", "blackstone", "magma_block");
            Blokken.zet(l, x, g, z, top);
            for (int i = 1; i < 4; i++) Blokken.zet(l, x, g - i, z, "netherrack");
            if (!l.getBlockState(p.set(x, g + 1, z)).isAir()) continue;
            if (pad > 6 && bijKist > 22) {
                if (top.equals("netherrack") && r.nextInt(45) == 0) Blokken.zet(l, x, g + 1, z, "fire");
                else if (r.nextInt(420) == 0) for (int i = 1; i < 4 + r.nextInt(9); i++) Blokken.zet(l, x, g + i, z, "basalt");
            }
            if (top.equals("crimson_nylium") && l.getBlockState(p).isAir() && r.nextInt(7) == 0) Blokken.zet(l, x, g + 1, z, kies("crimson_roots", "crimson_roots", "crimson_fungus"));
        }
        // lava
        for (int i = 0; i < 16; i++) {
            double a = z0 + 20 + r.nextInt(110), b = -38 + r.nextInt(104);
            if (Math.abs(b - padB(a - z0)) < 15 || Math.hypot(a - kist, b) < 30) continue;
            int s = 2 + r.nextInt(3), g = 999;
            for (int j = -s - 1; j <= s + 1; j++) for (int k = -s - 1; k <= s + 1; k++) g = Math.min(g, Blokken.grond(l, x(a + j, b + k), z(a + j, b + k)));
            for (int j = -s; j <= s; j++) for (int k = -s; k <= s; k++) if (Math.hypot(j, k) < s + 0.3) {
                int x = x(a + j, b + k), z = z(a + j, b + k);
                kaal(l, x, z, g);
                Blokken.zet(l, x, g, z, "lava");
                Blokken.zet(l, x, g - 1, z, "netherrack");
            }
        }
        portaal(z0 + 40, -20);
        for (int i = 0; i < 4; i++) ribben(z0 + 30 + i * 9, padB(30 + i * 9) + 17);
        // bouwplek met de kist
        int g = Blokken.grond(l, x(kist, 0), z(kist, 0));
        for (int a = -18; a <= 18; a++) for (int b = -18; b <= 18; b++) {
            double q = Math.hypot(a, b);
            if (q > 18) continue;
            int x = x(kist + a, b), z = z(kist + a, b), nu = Blokken.grond(l, x, z), wil = q < 13 ? g : (int) Math.round(g + (nu - g) * (q - 13) / 5);
            kaal(l, x, z, Math.min(nu, wil));
            for (int y = Math.min(nu, wil) - 1; y <= wil; y++) Blokken.zet(l, x, y, z, y == wil ? kies("netherrack", "crimson_nylium", "netherrack") : "netherrack");
        }
        // voetstappen ernaartoe
        int n = 0;
        for (double a = 9; a < 96; a += 11.5) {
            double b = padB(a), hoek = Math.atan2(padB(a + 3) - b, 3), zij = n++ % 2 == 0 ? 4.5 : -4.5;
            double wx = d.getStepX() * Math.cos(hoek) + d.getClockWise().getStepX() * Math.sin(hoek), wz = d.getStepZ() * Math.cos(hoek) + d.getClockWise().getStepZ() * Math.sin(hoek);
            voet(l, x(z0 + a, b + zij), z(z0 + a, b + zij), Math.atan2(wz, wx), true, r);
        }
        BlockPos k = new BlockPos(x(kist, 0), g + 1, z(kist, 0));
        Blokken.kist(l, k, d.getOpposite().getName(), Blokken.boek("lees dit", "?", "Ik weet wat hij wil.\n\nHij heeft altijd honger. Hij kan het niet laten.", "Bouw een huis. Hier. Met muren en een dak.\n\nGa erin staan.", "Zeg dan in de chat:\n\nik heb een huis voor je!", "En dan rennen.\n\nIk was te laat."),
                Blokken.spul("oak_planks 64"), Blokken.spul("oak_planks 64"), Blokken.spul("oak_planks 64"), Blokken.spul("oak_log 32"), Blokken.spul("cobblestone 64"), Blokken.spul("glass_pane 16"), Blokken.spul("oak_door 2"), Blokken.spul("oak_stairs 64"),
                Blokken.spul("oak_slab 32"), Blokken.spul("torch 16"), Blokken.spul("red_bed"), Blokken.spul("crafting_table"), Blokken.spul("stone_axe"), Blokken.spul("cooked_beef 12"));
        PUNT.put("kist", Vec3.atBottomCenterOf(k));
        Dode.leg(l, Vec3.atBottomCenterOf(k.relative(d, 2)), 40);
        // leave nu het nog kan
        vlak(z0 - 2, z0 + 24, 8, f1);
        BlockPos b = BlockPos.containing(opGrond(l, z0 + 16, padB(16) - 1));
        muurstuk(l, b, d.getOpposite(), Bloed.LEAVE, "blackstone", "blackstone", "polished_blackstone_bricks");
        PUNT.put("leave", Vec3.atBottomCenterOf(b.relative(d.getOpposite(), 6)));
        Dode.leg(l, opGrond(l, z0 + 14, padB(14) + 2), 200);
        BlockPos bk = b.relative(d.getOpposite()).relative(d.getClockWise(), 3);
        bk = bk.atY(Blokken.grond(l, bk.getX(), bk.getZ()) + 1);
        Blokken.kist(l, bk, d.getOpposite().getName(), Blokken.boek("leave", "iemand", "Als je dit leest: leave nu het nog kan.", "Hij komt hier vandaan. De nether is hier gewoon naar BINNEN gelekt toen hij geboren werd.", "Overal waar hij slaapt, wordt het hier.\n\nloop niet verder"), Blokken.spul("bread 5"));
        biome(z0 - 4, z0 + 150, -60, 88, Biomes.CRIMSON_FOREST, f1 - 24, f1 + 70, true);
    }

    /** Stuk langs het pad gelijkmaken, met een helling opzij. */
    private static void vlak(int a1, int a2, int breed, int y) {
        for (int a = a1; a <= a2 + 10; a++) for (int b = -breed - 10; b <= breed + 10; b++) {
            double m = padB(a - mond - 156);
            int x = x(a, m + b), z = z(a, m + b), nu = Blokken.grond(l, x, z), ring = Math.max(Math.max(0, Math.abs(b) - breed), a - a2), wil = Math.clamp(nu, y - ring, y + ring);
            if (nu == wil) continue;
            kaal(l, x, z, Math.min(nu, wil));
            for (int q = Math.min(nu, wil) - 1; q <= wil; q++) Blokken.zet(l, x, q, z, q == wil ? kies("netherrack", "netherrack", "crimson_nylium", "soul_soil") : "netherrack");
        }
    }

    private static void portaal(double a, double b) {
        int g = Blokken.grond(l, x(a, b), z(a, b));
        for (int i = -7; i <= 7; i++) for (int j = -4; j <= 4; j++) if (i * i / 50.0 + j * j / 17.0 < 1) {
            int x = x(a + j, b + i), z = z(a + j, b + i);
            kaal(l, x, z, Math.min(g, Blokken.grond(l, x, z)));
            for (int y = Blokken.grond(l, x, z); y <= g; y++) Blokken.zet(l, x, y, z, kies("netherrack", "magma_block", "netherrack", "gold_block", "stone_bricks"));
        }
        for (int i = -6; i <= 6; i++) for (int y = 0; y <= 17; y++) {
            if (Math.abs(i) < 5 && y > 1 && y < 16) continue;
            if (y > 13 && i > 2 || r.nextInt(14) == 0) continue; // opengebroken
            for (int j = 0; j < 2; j++) Blokken.zet(l, x(a + j, b + i), g + y, z(a + j, b + i), kies("obsidian", "obsidian", "crying_obsidian"));
        }
        PUNT.put("portaal", vec(a - 20, g + 4, b));
    }

    private static void ribben(double a, double b) {
        int g = Blokken.grond(l, x(a, b), z(a, b));
        for (int kant = -1; kant <= 1; kant += 2) for (double t = 0; t < 1.45; t += 0.07) {
            int x = x(a, b + kant * Math.cos(t) * 6), z = z(a, b + kant * Math.cos(t) * 6);
            Blokken.zet(l, x, g + (int) Math.round(Math.sin(t) * 9), z, "bone_block");
        }
    }

    private static void biome(double a1, double a2, double b1, double b2, net.minecraft.resources.ResourceKey<Biome> soort, int y0, int y1, boolean rond) {
        Holder<Biome> h = l.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(soort);
        var sampler = l.getChunkSource().randomState().sampler();
        Map<Long, Boolean> gedaan = new HashMap<>();
        for (double a = a1; a <= a2; a += 8) for (double b = b1; b <= b2; b += 8) {
            int cx = x(a, b) >> 4, cz = z(a, b) >> 4;
            if (gedaan.put(net.minecraft.world.level.ChunkPos.asLong(cx, cz), true) != null) continue;
            var c = l.getChunk(cx, cz);
            c.fillBiomesFromNoise((qx, qy, qz, s) -> {
                Vec3 p = new Vec3(qx * 4 + 2, 0, qz * 4 + 2);
                double a_ = a(p), b_ = b(p);
                boolean in = qy * 4 >= y0 && qy * 4 <= y1 && a_ >= a1 && a_ <= a2 && b_ >= b1 && b_ <= b2;
                if (rond && in) in = Math.pow((a_ - (a1 + a2) / 2) / ((a2 - a1) / 2), 2) + Math.pow((b_ - 14) / 66, 2) < 1;
                return in ? h : c.getNoiseBiome(qx, qy, qz);
            }, sampler);
            c.markUnsaved();
        }
    }

    // ---------------- eerste huis en huizenveld ----------------
    /** Het meegenomen huis, op zijn zijkant, met de tekst binnenin. */
    static void eersteHuis(ServerLevel level, Map<BlockPos, BlockState> gepakt) {
        l = level;
        Random r = new Random(l.getSeed() ^ 99);
        Huis h = gepakt == null || gepakt.size() < 60 ? Huis.soorten(l).get(3) : new Huis(gepakt);
        h = h.kantel(Huis.stand(d.get2DDataValue(), 1 + r.nextInt(4)));
        int x = x(a0 + 48, 0), z = z(a0 + 48, 0), g = Blokken.grond(l, x, z);
        for (int i = -h.w / 2 - 3; i <= h.w / 2 + 3; i++) for (int j = -h.d / 2 - 3; j <= h.d / 2 + 3; j++) { // vlak, met een deuk
            int nu = Blokken.grond(l, x + i, z + j);
            kaal(l, x + i, z + j, Math.min(nu, g));
            for (int y = Math.min(nu, g); y <= g; y++) Blokken.zet(l, x + i, y, z + j, r.nextInt(3) == 0 ? "grass_block" : r.nextBoolean() ? "coarse_dirt" : "dirt");
        }
        h.zet(l, x, g, z);
        // ruimte binnen
        Direction op = d.getClockWise();
        BlockPos m = new BlockPos(x, g + 1, z);
        int langs = d.getAxis() == Direction.Axis.X ? h.w : h.d, diep = Math.max(2, Math.min(3, langs / 2 - 1));
        for (int i = -2; i <= 2; i++) for (int j = -2; j < diep; j++) {
            for (int y = 0; y < 4; y++) l.setBlock(m.relative(op, i).relative(d, j).above(y), Blokken.LUCHT, Blokken.STIL);
            BlockPos v = m.relative(op, i).relative(d, j).below();
            if (!l.getBlockState(v).isSolidRender() || Blokken.natuur(l.getBlockState(v))) Blokken.zet(l, v, "oak_planks");
        }
        for (int i = -3; i <= 3; i++) for (int y = 0; y < 5; y++) {
            BlockPos w = m.relative(op, i).relative(d, diep).above(y);
            if (!l.getBlockState(w).isSolidRender() || Math.abs(i) < 2 && y < 4) Blokken.zet(l, w, Math.abs(i) == 2 ? "stripped_oak_log" : "oak_planks");
        }
        // dak en zijkanten van de kamer dicht
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= diep; j++) {
            BlockPos t = m.relative(op, i).relative(d, j).above(4);
            if (l.getBlockState(t).isAir()) Blokken.zet(l, t, r.nextInt(6) == 0 ? "air" : "oak_planks");
            if (Math.abs(i) == 3) for (int y = 0; y < 4; y++) {
                BlockPos q = m.relative(op, i).relative(d, j).above(y);
                if (l.getBlockState(q).isAir()) Blokken.zet(l, q, r.nextInt(9) == 0 ? "air" : "oak_planks");
            }
        }
        // gat om door naar binnen te gaan
        for (int j = -2; j >= -langs / 2 - 4; j--) for (int i = -1; i <= 1; i++) for (int y = 0; y < (i == 0 ? 4 : 3); y++) l.setBlock(m.relative(op, i).relative(d, j).above(y), Blokken.LUCHT, Blokken.STIL);
        Bloed.zet(l, m.relative(d, diep - 1).above(1), d.getOpposite(), Bloed.HUIZEN);
        PUNT.put("h1", Vec3.atBottomCenterOf(m));
        Vec3 dv = opGrond(l, a0 + 48 - langs / 2.0 - 4, 4);
        Dode.leg(l, dv, 30 + d.toYRot());
        PUNT.put("dode", dv);
        for (int i = 0; i < 70; i++) { // brokstukken
            double hk = r.nextDouble() * 6.3, q = 5 + r.nextDouble() * 8;
            int px = (int) (x + Math.cos(hk) * q), pz = (int) (z + Math.sin(hk) * q);
            if (Math.abs(b(new Vec3(px, 0, pz))) < 2.5 && a(new Vec3(px, 0, pz)) < a0 + 48) continue;
            BlockPos p = new BlockPos(px, Blokken.grond(l, px, pz) + 1, pz);
            if (Blokken.natuur(l.getBlockState(p.below())) && l.getBlockState(p).canBeReplaced()) Blokken.zet(l, p, new String[] {"cobblestone", "glass", "oak_planks", "cobblestone_slab", "dirt", "oak_fence"}[r.nextInt(6)]);
        }
    }

    private static final List<double[]> veld = new ArrayList<>();
    private static List<Huis> keuze;
    static int veldNr;

    static boolean veldKlaar() { return veldNr > 0 && veldNr >= veld.size(); }

    static void veldBegin(ServerLevel level) {
        l = level;
        veld.clear();
        veldNr = 0;
        Random r = new Random(l.getSeed() ^ 7);
        for (int i = 0; i < 900 && veld.size() < 34; i++) {
            double a = a0 + 80 + r.nextInt(108), b = -52 + r.nextInt(105);
            if (Math.abs(b) < 7) continue;
            boolean vrij = true;
            for (double[] v : veld) vrij &= Math.hypot(v[0] - a, v[1] - b) > 14;
            if (vrij) veld.add(new double[] {a, b});
        }
        keuze = new ArrayList<>(Huis.soorten(l)); // elk huis is een ander huis
        Collections.shuffle(keuze, r);
    }

    static void veldStap(ServerLevel l) {
        if (veldNr >= veld.size()) return;
        double[] v = veld.get(veldNr);
        Random r = new Random(l.getSeed() * 31 + veldNr);
        int x = x(v[0], v[1]), z = z(v[0], v[1]);
        int rol = veldNr % 7 == 6 ? 0 : veldNr % 5 == 4 ? 5 : 1 + (veldNr + r.nextInt(2)) % 4;
        Huis h = keuze.get(veldNr % keuze.size()).hap(r.nextInt(3) == 0 ? 2 : r.nextInt(2), r).kantel(Huis.stand(r.nextInt(4), rol));
        int g = Blokken.grond(l, x, z), laag = 1 + r.nextInt(3);
        for (int i = -h.w / 2 - 1; i <= h.w / 2 + 1; i++) for (int j = -h.d / 2 - 1; j <= h.d / 2 + 1; j++) {
            int nu = Blokken.grond(l, x + i, z + j);
            kaal(l, x + i, z + j, nu);
            if (Blokken.natuur(l.getBlockState(new BlockPos(x + i, nu, z + j))) && r.nextInt(3) > 0) Blokken.zet(l, x + i, nu, z + j, r.nextBoolean() ? "coarse_dirt" : "dirt");
        }
        h.zet(l, x, g - laag + 1, z);
        if (veldNr % 4 == 1) Dode.leg(l, opGrond(l, v[0] - 9, v[1] * 0.8), r.nextInt(360));
        if (veldNr % 6 == 2) muurstuk(l, BlockPos.containing(opGrond(l, v[0] - 10, v[1] * 0.45)), d.getOpposite(), new int[] {Bloed.HONGER, Bloed.HAND, Bloed.TERUG, Bloed.BOVEN}[(veldNr / 6) % 4], "oak_planks", "cobblestone", "oak_planks");
        if (veldNr % 3 == 0) spoor(l, x, z, x(v[0] - 16, v[1] * 0.7), z(v[0] - 16, v[1] * 0.7), 0.5, r);
        veldNr++;
        if (veldNr == veld.size()) LogUtils.getLogger().info("huizeneter: veld klaar, {} huizen uit {} soorten", veldNr, keuze.size());
    }
}
