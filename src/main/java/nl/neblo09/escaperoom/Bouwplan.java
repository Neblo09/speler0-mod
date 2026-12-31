package nl.neblo09.escaperoom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;

/**
 * De hele escape room in lokale coordinaten: x = rechts, y = omhoog, z = vooruit, (0,0,0) = de drukplaat.
 * In de blok-teksten staat {voor} / {achter} voor de windrichting.
 */
final class Bouwplan {
    static final int X = 5, ONDER = -6, BOVEN = 17, Z0 = -5, DEUR1 = 5, DEUR2 = 23, DEUR3 = 33, Z1 = 43;
    static final int[] KNOP_X = {-3, -1, 1, 3}, TEL_X = {-3, 0, 3};
    static final String[] KLEUREN = {"red", "blue", "lime", "yellow"};
    static final int RIJEN = 4;
    static final String BEDROCK = "bedrock", LUCHT = "air", KNOP = "stone_button[face=wall,facing={achter}]";
    /** x0, z0, x1, z1 van elke sprong in de lavakamer; het blok ligt op y = nummer. */
    static final int[][] SPRONGEN = {
            {3, 34, 4, 35}, {3, 37, 4, 38}, {3, 41, 4, 42}, {0, 41, 1, 42}, {-4, 41, -3, 42}, {-4, 37, -3, 38},
            {-4, 34, -3, 35}, {-1, 34, 0, 35}, {3, 34, 4, 35}, {3, 37, 4, 38}, {3, 41, 4, 42}, {-1, 41, 1, 42}};
    static final BlockPos EINDE = new BlockPos(0, SPRONGEN.length, 42);

    final Map<BlockPos, String> cellen = new LinkedHashMap<>();
    final Random r = new Random();
    /** kleur op elke knop, en de volgorde (nummers van knoppen) waarin je moet drukken */
    final List<String> knopKleur = new ArrayList<>(Arrays.asList(KLEUREN));
    final List<Integer> volgorde = new ArrayList<>(List.of(0, 1, 2, 3));
    final boolean[] linksVeilig = new boolean[RIJEN];
    final int[] aantal = new int[3];

    Bouwplan() {
        doos(Z0, DEUR1, -1, 5);
        doos(DEUR1, DEUR2, ONDER, 5);
        doos(DEUR2, DEUR3, -1, 5);
        doos(DEUR3, Z1, -1, BOVEN);
        kleuren();
        brug();
        tellen();
        lava();
        cellen.remove(BlockPos.ZERO); // daar ligt de drukplaat zelf
    }

    private void zet(int x, int y, int z, String b) { cellen.put(new BlockPos(x, y, z), b); }

    private void vul(int x0, int y0, int z0, int x1, int y1, int z1, String b) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) zet(x, y, z, b);
    }

    private void doos(int z0, int z1, int y0, int y1) {
        vul(-X, y0, z0, X, y1, z1, BEDROCK);
        vul(-X + 1, y0 + 1, z0 + 1, X - 1, y1 - 1, z1 - 1, LUCHT);
    }

    /** Kamer 1: in elke hoek een kleur met 1 tot 4 kaarsen; dat is de volgorde. */
    private void kleuren() {
        Collections.shuffle(knopKleur, r);
        Collections.shuffle(volgorde, r);
        List<int[]> hoeken = new ArrayList<>(List.of(new int[] {-4, -4}, new int[] {4, -4}, new int[] {-4, 4}, new int[] {4, 4}));
        Collections.shuffle(hoeken, r);
        for (int i = 0; i < 4; i++) {
            zet(KNOP_X[i], 1, DEUR1, knopKleur.get(i) + "_concrete");
            zet(KNOP_X[i], 1, DEUR1 - 1, KNOP);
            zet(KNOP_X[i], 3, DEUR1, "redstone_lamp[lit=false]");
            String k = knopKleur.get(volgorde.get(i));
            int[] h = hoeken.get(i);
            zet(h[0], 0, h[1], k + "_concrete");
            zet(h[0], 1, h[1], k + "_candle[candles=" + (i + 1) + ",lit=true]");
        }
        for (int x : new int[] {-3, 0, 3}) for (int z : new int[] {-3, 0, 3}) zet(x, 5, z, "sea_lantern");
    }

    static int rijZ(int rij) { return DEUR1 + 4 + rij * 3; }

    /** Kamer 2: glazen brug boven lava; het plafond verraadt welke ruit goed is. */
    private void brug() {
        vul(-4, -5, DEUR1 + 1, 4, -5, DEUR2 - 1, "lava");
        vul(-4, -5, DEUR1 + 1, 4, -1, DEUR1 + 2, BEDROCK);
        vul(-4, -5, DEUR2 - 2, 4, -1, DEUR2 - 1, BEDROCK);
        for (int i = 0; i < RIJEN; i++) {
            linksVeilig[i] = r.nextBoolean();
            int z = rijZ(i);
            vul(-2, -1, z, -1, -1, z + 1, "light_blue_stained_glass");
            vul(1, -1, z, 2, -1, z + 1, "light_blue_stained_glass");
            vul(-2, 5, z, -1, 5, z + 1, linksVeilig[i] ? "lime_concrete" : "red_concrete");
            vul(1, 5, z, 2, 5, z + 1, linksVeilig[i] ? "red_concrete" : "lime_concrete");
            zet(0, 5, z, "sea_lantern"); // licht op de kleuren ernaast
            zet(0, 5, z + 1, "sea_lantern");
        }
        for (int x : new int[] {-5, 5}) for (int z : new int[] {7, 21}) zet(x, 2, z, "sea_lantern");
    }

    /** Kamer 3: tel de schedels, pompoenen en diamantblokken. */
    private void tellen() {
        for (int x : new int[] {-3, 3}) for (int z : new int[] {27, 30}) vul(x, 0, z, x, 1, z, BEDROCK);
        List<int[]> vloer = new ArrayList<>(List.of(new int[] {-3, 2, 27}, new int[] {3, 2, 27}, new int[] {-3, 2, 30}, new int[] {3, 2, 30},
                new int[] {-4, 0, 24}, new int[] {4, 0, 24}, new int[] {-4, 0, 29}, new int[] {4, 0, 28}, new int[] {-2, 0, 29}, new int[] {2, 0, 26},
                new int[] {-4, 0, 32}, new int[] {4, 0, 32}));
        List<int[]> muur = new ArrayList<>(List.of(new int[] {-5, 1, 26}, new int[] {-5, 3, 31}, new int[] {5, 2, 25}, new int[] {5, 3, 29},
                new int[] {0, 5, 28}, new int[] {-3, 5, 25}, new int[] {-5, 3, 24}, new int[] {5, 0, 31}, new int[] {3, 4, 23}));
        Collections.shuffle(vloer, r);
        Collections.shuffle(muur, r);
        for (int i = 0; i < 3; i++) aantal[i] = 2 + r.nextInt(4);
        int v = 0;
        for (int i = 0; i < aantal[0]; i++, v++) zet(vloer.get(v)[0], vloer.get(v)[1], vloer.get(v)[2], "skeleton_skull[rotation=" + r.nextInt(16) + "]");
        for (int i = 0; i < aantal[1]; i++, v++) zet(vloer.get(v)[0], vloer.get(v)[1], vloer.get(v)[2], "jack_o_lantern[facing={achter}]");
        for (int i = 0; i < aantal[2]; i++) zet(muur.get(i)[0], muur.get(i)[1], muur.get(i)[2], "diamond_block");
        for (int x : TEL_X) zet(x, 1, DEUR3 - 1, KNOP);
        for (int x : new int[] {-3, 0, 3}) for (int z : new int[] {26, 30}) zet(x, 5, z, "sea_lantern");
        for (int x : new int[] {-2, 2}) zet(x, 4, DEUR3, "sea_lantern");
    }

    /** Kamer 4: omhoog springen terwijl de lava stijgt. */
    private void lava() {
        for (int i = 0; i < SPRONGEN.length; i++) {
            int[] s = SPRONGEN[i];
            vul(s[0], i, s[1], s[2], i, s[3], i == SPRONGEN.length - 1 ? "gold_block" : "sea_lantern");
        }
        zet(EINDE.getX(), EINDE.getY(), EINDE.getZ(), "stone_pressure_plate");
        for (int x : new int[] {-2, 2}) zet(x, BOVEN, 38, "sea_lantern");
    }
}
