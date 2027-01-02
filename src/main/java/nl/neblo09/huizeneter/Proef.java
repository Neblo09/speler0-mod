package nl.neblo09.huizeneter;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

/** Automatische test: alleen met -Dhuizeneter.test=bouw|foto. Speelt het hele verhaal met een echte speler. */
final class Proef {
    static final String SOORT = System.getProperty("huizeneter.test", "");
    static final boolean AAN = !SOORT.isEmpty();
    private record Stap(String naam, int max, BooleanSupplier klaar) {}
    private static final Deque<Stap> plan = new ArrayDeque<>();
    private static MinecraftServer s;
    private static ServerLevel l;
    private static int t, fouten;

    static void fout() { fouten++; }
    static void einde() { if (AAN) log("verhaal uit, fouten=" + fouten); }
    private static void log(String x) { LogUtils.getLogger().info("PROEF {}", x); }
    private static ServerPlayer p() { return s.getPlayerList().getPlayers().get(0); }

    static void init() {
        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> {
            if (s == null) {
                s = e.server();
                l = s.overworld();
                if (SOORT.equals("bouw")) bouw();
                else foto();
            }
            Stap st = plan.peek();
            if (st == null) return;
            t++;
            boolean ok;
            try {
                ok = st.klaar.getAsBoolean();
            } catch (RuntimeException x) {
                LogUtils.getLogger().error("PROEF FOUT bij " + st.naam, x);
                fouten++;
                ok = true;
            }
            if (!ok && t < st.max) return;
            if (!st.naam.isEmpty()) log(st.naam + (ok ? "=ok" : "=MISLUKT") + " na " + t);
            if (!ok) fouten++;
            plan.poll();
            t = 0;
        });
    }

    private static void doe(Runnable r) { plan.add(new Stap("", 1, () -> { r.run(); return true; })); }
    private static void wacht(String n, int max, BooleanSupplier b) { plan.add(new Stap(n, max, b)); }
    private static void pauze(int n) { plan.add(new Stap("", n + 5, () -> t >= n)); }
    private static void foto(String n) { doe(() -> LogUtils.getLogger().info("FOTO {}", n)); pauze(38); }
    private static void flits(String n) { doe(() -> LogUtils.getLogger().info("FOTO {}", n)); pauze(6); }
    private static void fase(String n, int f, int max) { wacht(n, max, () -> Verhaal.fase == f); }

    private static void ga(Vec3 at, Vec3 kijk) {
        Vec3 v = kijk.subtract(at.add(0, 1.62, 0));
        p().teleportTo(l, at.x, at.y, at.z, Set.of(), Hulp.hoek(at, kijk), (float) -Math.toDegrees(Math.atan2(v.y, v.horizontalDistance())), true);
    }
    private static void kijk(Vec3 naar) { ga(p().position(), naar); }
    private static Vec3 pt(String n) { return Route.PUNT.get(n); }
    private static Vec3 langs(double a, double y, double b) { return new Vec3(Route.d.getStepX() * a + Route.d.getClockWise().getStepX() * b, y, Route.d.getStepZ() * a + Route.d.getClockWise().getStepZ() * b); }
    private static void vlieg(boolean aan) { p().setGameMode(GameType.CREATIVE); p().getAbilities().flying = aan; p().onUpdateAbilities(); }

    private static void bouw() {
        doe(() -> {
            log("fase " + Verhaal.fase + " punten " + Route.PUNT.size() + " huizen " + Route.huizen.size() + " soorten " + Huis.soorten(l).size());
            if (Verhaal.fase != Verhaal.AANKOMST) fouten++;
            for (String n : new String[] {"spawn", "h1", "mond", "zaal", "uitgang", "leave", "kist"}) if (pt(n) == null) { log("punt " + n + " ontbreekt"); fouten++; }
            // is de grot overal begaanbaar?
            int dicht = 0;
            for (var k : Route.grot()) for (int y = 1; y < 12; y++) if (!l.getBlockState(new BlockPos(Route.x(k.a(), k.b()), (int) k.y() + y, Route.z(k.a(), k.b()))).getCollisionShape(l, BlockPos.ZERO).isEmpty()) { dicht++; break; }
            log("licht in de grot, blok=" + l.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, BlockPos.containing(Route.inGrot(40, 0))) + "/" + l.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, BlockPos.containing(pt("zaal"))));
            log("lopen door de grot: zaal " + loop(pt("mond"), pt("zaal")) + ", uitgang " + loop(pt("zaal"), pt("uitgang")) + ", leave " + loop(pt("uitgang"), pt("leave")) + ", kist " + loop(pt("leave"), pt("kist")));
            log("grot dicht op " + dicht + " van " + Route.grot().size());
            java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> w = new java.util.HashMap<>(); // zwevende blokken werken ook op een gewone server?
            for (int i = 0; i < 9; i++) w.put(new BlockPos(i, 200, 0), Blocks.STONE.defaultBlockState());
            Drager g = Drager.maak(l, new Vec3(4, 200, 0), w, 15);
            g.hel(new org.joml.Quaternionf().rotateX(0.2F), 5);
            log("drager met " + g.delen.size() + " delen");
            g.weg();
            if (System.getProperty("huizeneter.veld") != null) {
                Route.eersteHuis(l, null);
                Route.veldBegin(l);
                while (!Route.veldKlaar()) Route.veldStap(l);
            }
        });
        pauze(60);
        doe(() -> { log("ALLES KLAAR fouten=" + fouten); s.halt(false); });
    }

    /** Kan een gewone speler hier komen zonder te slopen? Stappen van één blok omhoog, drie omlaag. */
    private static boolean loop(Vec3 van, Vec3 naar) {
        BlockPos a = BlockPos.containing(van), b = BlockPos.containing(naar);
        Set<BlockPos> g = new java.util.HashSet<>();
        Deque<BlockPos> q = new ArrayDeque<>();
        q.add(a);
        while (!q.isEmpty() && g.size() < 200000) {
            BlockPos p = q.poll();
            if (Math.abs(p.getX() - b.getX()) + Math.abs(p.getZ() - b.getZ()) < 4 && Math.abs(p.getY() - b.getY()) < 4) return true;
            for (Direction d : Direction.Plane.HORIZONTAL) for (int dy = 1; dy >= -3; dy--) {
                BlockPos n = p.relative(d).above(dy);
                if (n.distSqr(a) > 190 * 190 || !open(n) || !open(n.above()) || open(n.below()) || dy == 1 && !open(p.above(2))) continue;
                if (g.add(n)) q.add(n);
                break;
            }
        }
        fouten++;
        return false;
    }
    private static boolean open(BlockPos p) { return l.getBlockState(p).getCollisionShape(l, p).isEmpty() && !l.getBlockState(p).is(Blocks.LAVA); }

    private static void huisje(int opzij) {
        BlockPos c = BlockPos.containing(pt("kist")).relative(Route.d.getClockWise(), opzij);
        c = c.atY(Blokken.grond(l, c.getX(), c.getZ()) + 1);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y <= 4; y++) {
            boolean wand = Math.abs(x) == 3 || Math.abs(z) == 3 || y == 4;
            BlockPos b = c.offset(x, y, z);
            if (!wand || x == 0 && z == 3 && y < 2) continue;
            l.setBlock(b, Math.abs(x) == 3 && Math.abs(z) == 3 ? Blocks.OAK_LOG.defaultBlockState() : y == 2 && (x == 0 || z == 0) ? Blocks.GLASS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState(), 3);
            Verhaal.gebouwd.add(b);
        }
        vlieg(false);
        p().setGameMode(GameType.SURVIVAL);
        ga(Vec3.atBottomCenterOf(c), Vec3.atCenterOf(c).add(0, 1, 5));
    }

    private static double afst;
    private static Villager bang;

    private static void foto() {
        wacht("speler", 20000, () -> !s.getPlayerList().getPlayers().isEmpty());
        doe(() -> vlieg(false));
        pauze(160);
        foto("01_aankomst");
        doe(() -> { vlieg(true); Vec3 m = Route.opGrond(l, 0, 0); ga(m.add(langs(-45, 34, 20)), m); });
        pauze(60);
        foto("02_village");
        doe(() -> { vlieg(true); ga(pt("krater0").add(9, 7, 9), pt("krater0")); });
        foto("03_krater");
        doe(() -> { if (pt("einde0") != null) ga(pt("einde0").add(-9, 12, -5), pt("einde0")); });
        foto("04_voetafdruk");
        for (int b : new int[] {Bloed.DEUREN, Bloed.BOVEN}) {
            doe(() -> { Vec3 v = pt("bloed" + b); if (v != null) for (Direction d : Direction.Plane.HORIZONTAL) { BlockPos q = BlockPos.containing(v).relative(d, 4); if (l.getBlockState(q).is(HuizeneterMod.BLOED.get())) ga(v.add(0, -1, 0), Vec3.atCenterOf(q)); } });
            foto("05_bloed" + b);
        }
        doe(() -> { Villager v = l.getEntitiesOfClass(Villager.class, p().getBoundingBox().inflate(60)).get(0); ga(v.position().add(3, 2, 0), v.position()); Verhaal.deur(l, p(), v.blockPosition()); log("bange villagers " + Verhaal.bangen); bang = v; afst = v.distanceTo(p()); });
        pauze(70);
        doe(() -> { log("villager vlucht van " + (int) afst + " naar " + (int) bang.distanceTo(p())); kijk(bang.position().add(0, 1, 0)); });
        foto("06_bang");
        doe(() -> { vlieg(false); Vec3 m = Route.opGrond(l, 2, 3); ga(m, m.add(langs(20, 2, 0))); if (Verhaal.fase != Verhaal.DORP) Verhaal.naar(Verhaal.DORP); Verhaal.tijd = 1200 * 5; Verhaal.t = 2000; });
        fase("voetstappen", Verhaal.STAPPEN, 40);
        pauze(100);
        doe(() -> { int[] h = Route.huizen.get(Math.min(2, Route.huizen.size() - 1)); Vec3 m = new Vec3((h[0] + h[3]) / 2.0, h[1] + 4, (h[2] + h[5]) / 2.0), o = Vec3.atBottomCenterOf(Route.o); Vec3 k = o.subtract(m).multiply(1, 0, 1); k = k.length() < 4 ? new Vec3(1, 0, 0) : k.normalize(); Vec3 q = m.add(k.scale(24)); vlieg(true); ga(new Vec3(q.x, Blokken.grond(l, (int) q.x, (int) q.z) + 5, q.z), m.add(0, 4, 0)); });
        fase("hand", Verhaal.HAND, 500);
        for (int i : new int[] {34, 60, 78, 100, 150, 185, 215}) {
            wacht("", 400, () -> Verhaal.t >= i || Verhaal.fase != Verhaal.HAND);
            doe(() -> { if (Verhaal.arm != null) kijk(Verhaal.arm.position().add(0, -3, 0)); });
            pauze(3);
            flits("07_hand_" + i);
        }
        fase("spoor", Verhaal.SPOOR, 600);
        pauze(90);
        doe(() -> Verhaal.tijd = 1200 * 12); // te lang blijven staan: de hand brengt je verder
        pauze(46);
        doe(() -> p().setXRot(-60));
        flits("08_te_lang");
        pauze(60);
        doe(() -> { double v = p().position().distanceTo(pt("h1")); log("hand zette je neer op " + (int) v + " van het huis"); if (v > 40) fouten++; Verhaal.tijd = 1200 * 6; });
        doe(() -> { Vec3 k = pt("krater"); ga(k.add(langs(-10, 9, 4)), k.add(langs(14, 0, 0))); });
        foto("08_spoor");
        doe(() -> ga(pt("h1").add(langs(-21, 5, -8)), pt("h1").add(0, 3, 0)));
        pauze(40);
        foto("09_gevallen_huis");
        doe(() -> ga(pt("dode").add(langs(-4, 2, 1)), pt("dode")));
        foto("10_dode_villager");
        doe(() -> { vlieg(false); ga(pt("h1").add(langs(-1.6, 0, 0)), pt("h1").add(langs(3, 1.6, 0))); });
        fase("binnen", Verhaal.BINNEN, 40);
        pauze(70);
        foto("11_bloedtekst");
        doe(() -> ga(Route.opGrond(l, Route.a0 + 62, 2), Route.opGrond(l, Route.a0 + 120, 0).add(0, 4, 0)));
        fase("veld", Verhaal.VELD, 100);
        pauze(60);
        foto("12_veld");
        doe(() -> { vlieg(true); ga(Route.opGrond(l, Route.a0 + 70, 0).add(0, 38, 0), Route.opGrond(l, Route.a0 + 135, 0)); });
        pauze(60);
        foto("13_veld_boven");
        doe(() -> ga(Route.opGrond(l, Route.mond - 40, 3).add(0, 4, 0), pt("mond").add(langs(12, 9, 0))));
        pauze(80);
        foto("14_grotmond");
        doe(() -> ga(pt("mond").add(langs(40, 75, -90)), pt("mond").add(langs(70, 20, 0))));
        pauze(80);
        foto("15_berg");
        doe(() -> { vlieg(false); ga(Route.inGrot(15, 0), Route.inGrot(41, 1).add(0, 2, 0)); });
        fase("grot", Verhaal.GROT, 40);
        pauze(60);
        foto("16_grot");
        doe(() -> log("licht=" + l.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, BlockPos.containing(Route.inGrot(40, 0))) + "/" + l.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, BlockPos.containing(pt("zaal")))));
        doe(() -> ga(Route.inGrot(30, 1), Route.inGrot(41, 1).add(0, 2, 0)));
        pauze(33);
        flits("17_gegrepen");
        flits("17_gegrepen2");
        pauze(40);
        doe(() -> ga(Route.inGrot(50, 0), Route.inGrot(34, 0).add(0, 4, 0)));
        pauze(34);
        foto("18_huis_valt");
        doe(() -> ga(Route.inGrot(62, 0), Route.inGrot(84, 0).add(0, 5, 0)));
        pauze(40);
        foto("19_dieper");
        doe(() -> ga(Route.inGrot(81, 2), pt("zaal").add(0, 9, 0)));
        fase("eetzaal", Verhaal.EETZAAL, 60);
        pauze(25);
        foto("20_eet");
        doe(() -> ga(Route.inGrot(86, 1), pt("zaal").add(0, 10, 0)));
        fase("gezien", Verhaal.GEZIEN, 200);
        pauze(12);
        foto("21_kijkt");
        wacht("sprint", 200, () -> Verhaal.t > 103);
        flits("22_sprint");
        flits("22_sprint2");
        flits("22_sprint3");
        fase("achterna", Verhaal.ACHTERNA, 400);
        doe(() -> ga(pt("uitgang").add(langs(-16, 0, 2)), pt("uitgang").add(langs(20, 5, 0))));
        pauze(60);
        foto("23_uitgang");
        doe(() -> ga(pt("uitgang").add(langs(2, 0, 0)), pt("leave")));
        fase("nether", Verhaal.NETHER, 60);
        pauze(80);
        foto("24_nether");
        doe(() -> ga(pt("leave"), pt("leave").add(langs(6, 1.5, 0))));
        foto("25_leave");
        doe(() -> { vlieg(true); ga(Route.opGrond(l, Route.mond + 190, Route.padB(34)).add(0, 15, 0), Route.opGrond(l, Route.mond + 215, Route.padB(58))); });
        pauze(40);
        foto("26_voetstappen");
        doe(() -> { ga(pt("portaal"), pt("portaal").add(langs(20, 4, 0))); });
        pauze(40);
        foto("27_portaal");
        doe(() -> { vlieg(false); Vec3 q = Route.opGrond(l, Route.mond + 196, Route.padB(40)); ga(q, q.add(langs(40, 6, -8))); });
        wacht("stalk", 900, () -> Verhaal.eter != null || Verhaal.stalkNu(l, p()));
        doe(() -> kijk(Verhaal.eter.position().add(0, 13, 0)));
        pauze(8);
        flits("28_stalkt");
        pauze(90);
        flits("29_mist");
        wacht("weg", 400, () -> Verhaal.eter == null);
        doe(() -> ga(pt("kist").add(langs(-4, 0, 0)), pt("kist")));
        fase("bouwen", Verhaal.BOUWEN, 40);
        foto("30_kist");
        doe(() -> huisje(8));
        pauze(20);
        foto("31_eigen_huis");
        doe(() -> Verhaal.gezegd(p(), "ik heb een huis voor je!"));
        fase("komt", Verhaal.KOMT, 20);
        fase("opgetild", Verhaal.TILT, 700);
        pauze(45);
        doe(() -> { log("eter y=" + Verhaal.eter.getY() + " op het huis=" + Verhaal.opHuis(p()) + " y=" + p().getY() + " drager=" + Verhaal.drager.getY()); if (!Verhaal.opHuis(p())) fouten++; kijk(Verhaal.eter.position().add(0, 17, 0)); });
        flits("32_opgetild");
        pauze(14);
        // eraf springen
        doe(() -> { Vec3 w = Verhaal.drager.position().subtract(Verhaal.eter.position()).multiply(1, 0, 1).normalize(), q = null; for (double v = 12; v < 30 && q == null; v++) for (float h : new float[] {0, 0.5F, -0.5F, 1, -1}) { Vec3 k = Verhaal.drager.position().add(w.yRot(h).scale(v)); k = new Vec3(k.x, Blokken.grond(l, (int) Math.floor(k.x), (int) Math.floor(k.z)) + 1, k.z); if (!Hulp.dak(l, BlockPos.containing(k))) { q = k; break; } } if (q == null) q = Verhaal.drager.position(); ga(q, Verhaal.eter.position().add(0, 13, 0)); });
        wacht("", 200, () -> Verhaal.t > 120);
        doe(() -> kijk(Verhaal.eter.position().add(0, 13, 0)));
        flits("33_houdt");
        wacht("", 200, () -> Verhaal.t > 185);
        flits("34_eet_huis");
        pauze(40);
        flits("34_eet_huis2");
        fase("jaagt", Verhaal.JAAGT, 500);
        pauze(14);
        doe(() -> kijk(Verhaal.eter.position().add(0, 14, 0)));
        flits("35_jaagt");
        wacht("trapt", 300, () -> Verhaal.eter != null && Verhaal.eter.houding() == Eter.TRAPT || !p().isAlive());
        flits("36_trapt");
        wacht("dood", 300, () -> !p().isAlive());
        foto("37_dood");
        fase("klaar", Verhaal.KLAAR, 400);
        // tweede einde: in het huis blijven zitten, en niets zeggen tot de tijd om is
        doe(() -> p().connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN)));
        wacht("terug", 100, () -> p().isAlive());
        pauze(20);
        // doodgaan midden in het verhaal: je komt terug bij je laatste plek
        doe(() -> { Verhaal.naar(Verhaal.VELD); });
        pauze(10);
        doe(() -> p().hurtServer(l, l.damageSources().genericKill(), 1000));
        pauze(30);
        doe(() -> p().connection.handleClientCommand(new net.minecraft.network.protocol.game.ServerboundClientCommandPacket(net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action.PERFORM_RESPAWN)));
        pauze(60);
        doe(() -> { double a = Route.a(p().position()) - Route.a0; log("na doodgaan terug op " + (int) a + " (66 verwacht), leeft=" + p().isAlive()); if (Math.abs(a - 66) > 6 || !p().isAlive()) fouten++; });
        doe(() -> { Verhaal.gebouwd.clear(); Verhaal.naar(Verhaal.BOUWEN); Verhaal.tijd = 1200 * 35; huisje(-8); });
        pauze(40);
        doe(() -> Verhaal.tijd = 1200 * 36 + 5);
        fase("komt vanzelf", Verhaal.KOMT, 20);
        wacht("rent", 300, () -> Verhaal.t > 212);
        doe(() -> kijk(Verhaal.eter.position().add(0, 12, 0)));
        flits("38_rent");
        fase("opgetild 2", Verhaal.TILT, 700);
        pauze(70);
        flits("39_binnen_blijven");
        wacht("gegeten", 300, () -> !p().isAlive());
        foto("40_gegeten");
        fase("klaar 2", Verhaal.KLAAR, 900);
        doe(() -> log("einde op minuut " + Verhaal.minuut()));
        doe(() -> log("ALLES KLAAR fouten=" + fouten));
    }
}
