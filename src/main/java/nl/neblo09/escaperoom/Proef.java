package nl.neblo09.escaperoom;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

/** Automatische test: alleen met -Descaperoom.test=prep|foto. Speelt drie potjes met een echte speler. */
final class Proef {
    static final String SOORT = System.getProperty("escaperoom.test", "");
    static final boolean AAN = !SOORT.isEmpty();
    private record Stap(String naam, int max, BooleanSupplier klaar) {}
    private static final Deque<Stap> plan = new ArrayDeque<>();
    private static final Map<BlockPos, BlockState> eerst = new HashMap<>();
    private static MinecraftServer s;
    private static ServerLevel l;
    private static ServerPlayer p;
    private static BlockPos o, kist;
    private static int t, fouten;

    static void fout() { fouten++; }
    private static void log(String x) { LogUtils.getLogger().info("PROEF {}", x); }
    private static void eis(String naam, boolean ok) {
        log(naam + (ok ? "=ok" : "=MISLUKT"));
        if (!ok) fouten++;
    }

    static void init() {
        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> {
            if (s == null) {
                s = e.server();
                l = s.overworld();
                if (SOORT.equals("prep")) { pauze(40); doe(() -> s.halt(false)); }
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
    private static void pauze(int n) { plan.add(new Stap("", n, () -> t >= n)); }
    private static void foto(String n) {
        doe(() -> LogUtils.getLogger().info("FOTO {}", n));
        pauze(34);
    }

    private static Vec3 plek(double x, double y, double z) {
        return Vec3.atBottomCenterOf(Spel.plaat).add(Vec3.atLowerCornerOf(Spel.voor.getUnitVec3i()).scale(z))
                .add(Vec3.atLowerCornerOf(Spel.voor.getClockWise().getUnitVec3i()).scale(x)).add(0, y, 0);
    }

    private static void ga(Vec3 at, Vec3 kijk) {
        Vec3 d = kijk.subtract(at.add(0, 1.62, 0));
        p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90F, (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), true);
    }

    /** lokaal: staan op a, kijken naar b */
    private static void ga(double ax, double ay, double az, double bx, double by, double bz) { doe(() -> ga(plek(ax, ay, az), plek(bx, by, bz))); }

    private static void druk(int x, int z) {
        doe(() -> ga(plek(x, 0, z - 1.5), plek(x, 1.5, z)));
        pauze(4);
        doe(() -> {
            BlockPos b = Spel.w(x, 1, z);
            if (!l.getBlockState(b).is(Blocks.STONE_BUTTON)) eis("knop aanwezig", false);
            p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(b), Spel.voor.getOpposite(), b, false));
        });
        pauze(26); // knop springt terug
    }

    private static void boven() {
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        ga(Vec3.atBottomCenterOf(o.offset(9, 24, 12)), Vec3.atCenterOf(o.offset(0, 0, -12)));
    }

    private static void begin() {
        doe(() -> { p.setGameMode(GameType.SURVIVAL); ga(Vec3.atBottomCenterOf(o), Vec3.atCenterOf(o.offset(0, 1, -10))); });
        wacht("plaat start de bouw", 60, () -> Spel.fase == Spel.BOUWEN);
    }

    private static void controle(String naam) {
        wacht(naam + " wereld terug", 400, () -> Spel.fase == Spel.UIT);
        pauze(10);
        doe(() -> {
            int anders = 0;
            for (var e : eerst.entrySet()) if (!e.getKey().equals(o) && !l.getBlockState(e.getKey()).equals(e.getValue())) {
                if (anders++ < 5) log("anders " + e.getKey().toShortString() + " " + e.getValue() + " -> " + l.getBlockState(e.getKey()));
            }
            log(naam + " verschillen=" + anders + " van " + eerst.size());
            eis(naam + " blokken gelijk", anders < 4); // gras kan intussen groeien
            eis(naam + " kist nog vol", l.getBlockEntity(kist) instanceof ChestBlockEntity c && c.getItem(4).is(Items.DIAMOND) && c.getItem(4).getCount() == 7);
            eis(naam + " survival terug", p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL);
            eis(naam + " bij de plaat", p.blockPosition().equals(o));
            eis(naam + " herstelbestand weg", !java.nio.file.Files.exists(Opslag.bestand(s)));
        });
        pauze(40);
        doe(() -> eis(naam + " begint niet vanzelf opnieuw", Spel.fase == Spel.UIT));
        doe(() -> { p.setGameMode(GameType.CREATIVE); boven(); });
        pauze(10);
    }

    private static void foto() {
        wacht("speler", 20000, () -> !s.getPlayerList().getPlayers().isEmpty());
        doe(() -> {
            p = s.getPlayerList().getPlayers().get(0);
            p.setGameMode(GameType.CREATIVE);
            l.setDayTime(3000);
            BlockPos c = p.blockPosition();
            o = new BlockPos(c.getX(), l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ()), c.getZ());
            l.setBlock(o.below(), Blocks.STONE.defaultBlockState(), 3);
            l.setBlock(o, Blocks.STONE_PRESSURE_PLATE.defaultBlockState(), 3);
            kist = o.offset(2, 0, -9);
            l.setBlock(kist, Blocks.CHEST.defaultBlockState(), 3);
            ((ChestBlockEntity) l.getBlockEntity(kist)).setItem(4, new ItemStack(Items.DIAMOND, 7));
            boven();
        });
        pauze(200);
        doe(() -> { for (BlockPos b : BlockPos.betweenClosed(o.offset(-7, -8, -45), o.offset(7, 19, 7))) eerst.put(b.immutable(), l.getBlockState(b)); });
        foto("01_plaat");

        // potje 1: alles oplossen
        begin();
        pauze(26);
        foto("02_bouwt");
        wacht("speelt", 200, () -> Spel.fase == Spel.SPELEN);
        doe(() -> eis("adventure", p.gameMode.getGameModeForPlayer() == GameType.ADVENTURE));
        doe(() -> eis("kijkt vooruit", Spel.voor == Direction.NORTH));
        pauze(50);
        ga(0, 0, -3, 0, 1.6, 5);
        foto("03_kamer1");
        ga(0, 0, 3, 0, 0.5, -5);
        foto("04_kamer1_achter");
        doe(() -> { // eerst fout, dan goed
            Deque<Stap> rest = new ArrayDeque<>(plan);
            plan.clear();
            plan.add(rest.peek());
            druk(Bouwplan.KNOP_X[Spel.plan.volgorde.get(1)], 4);
            doe(() -> eis("foute knop telt niet", Spel.goed == 0));
            for (int i = 0; i < 4; i++) {
                druk(Bouwplan.KNOP_X[Spel.plan.volgorde.get(i)], 4);
                if (i == 2) { ga(0, 0, 0, 0, 2, 5); foto("05_drie_goed"); }
            }
            wacht("deur 1 open", 60, () -> Spel.kamer == 2 && l.getBlockState(Spel.w(0, 0, 5)).isAir());
            ga(0, 0, 6, 0, 0, 20);
            foto("06_brug");
            ga(0, 0, 6, 0, 5, 12);
            foto("07_plafond");
            doe(() -> { int x = Spel.plan.linksVeilig[0] ? 1 : -1; ga(plek(x * 1.5, 0, 9.5), plek(0, 0, 20)); });
            wacht("ruit breekt", 40, () -> l.getBlockState(Spel.w(Spel.plan.linksVeilig[0] ? 1 : -1, -1, 9)).isAir());
            wacht("terug na val", 80, () -> Spel.lokaal(p.position()).z < 7 && Spel.lokaal(p.position()).y > -0.1);
            pauze(10);
            for (int i = 0; i < Bouwplan.RIJEN; i++) {
                int r = i;
                doe(() -> ga(plek(Spel.plan.linksVeilig[r] ? -1.5 : 1.5, 0, Bouwplan.rijZ(r) + 0.5), plek(0, 0, 23)));
                pauze(12);
                doe(() -> eis("ruit " + r + " houdt", Math.abs(Spel.lokaal(p.position()).y) < 0.05));
            }
            ga(0, 0, 21, 0, 1.5, 30);
            wacht("deur 2 open", 60, () -> Spel.kamer == 3 && l.getBlockState(Spel.w(0, 0, 23)).isAir());
            ga(0, 0, 24, 0, 1.5, 33);
            pauze(20);
            foto("08_tellen");
            ga(0, 0, 31, 0, 1.5, 24);
            foto("09_tellen_achter");
            for (int i = 0; i < 3; i++) for (int n = 0; n < Spel.plan.aantal[i]; n++) druk(Bouwplan.TEL_X[i], 32);
            wacht("deur 3 open", 60, () -> Spel.kamer == 4 && l.getBlockState(Spel.w(0, 0, 33)).isAir());
            ga(0, 0, 35, 0, 9, 40);
            foto("10_lavakamer");
            ga(0, 0, 38, 0, 9, 40);
            wacht("lava pakt je", 200, () -> Spel.lokaal(p.position()).z < 35);
            doe(() -> eis("lava weer weg", l.getBlockState(Spel.w(0, 0, 38)).isAir()));
            for (int i = 0; i < Bouwplan.SPRONGEN.length; i++) {
                int n = i;
                doe(() -> { int[] q = Bouwplan.SPRONGEN[n]; ga(plek((q[0] + q[2]) / 2.0, n + 1, (q[1] + q[3]) / 2.0 - (n == 11 ? 0.45 : 0)), plek(0, n + 1.5, 42)); });
                pauze(18);
                if (i == 5) { ga(-3.5, 6, 37.5, 2, 0, 38); foto("11_klimmen"); }
            }
            foto("12_goud");
            doe(() -> eis("lava boven nul", Spel.lavaHoogte > 0));
            doe(() -> ga(plek(0, 12, 42), plek(0, 13, 34)));
            wacht("gewonnen", 40, () -> Spel.fase == Spel.EINDE);
            foto("13_ontsnapt");
            pauze(44);
            foto("14_lost_op");
            controle("potje 1");
            doe(() -> { int n = ProefClient.anders(eerst); log("bij de speler anders=" + n); eis("speler ziet oude wereld", n < 5); });
            foto("15_wereld_terug");
            pauze(200);
            foto("15b_later");
            // potje 2: te laat
            begin();
            wacht("speelt 2", 200, () -> Spel.fase == Spel.SPELEN);
            doe(() -> Spel.tijd = 130);
            pauze(60);
            foto("16_laatste_seconden");
            wacht("te laat", 200, () -> Spel.fase == Spel.EINDE);
            foto("17_te_laat");
            controle("potje 2");
            // potje 3: midden in het bouwen stoppen
            begin();
            pauze(40);
            doe(() -> s.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "escaperoom stop"));
            controle("potje 3");
            // potje 4: herstellen vanaf schijf, zoals na een crash
            begin();
            wacht("speelt 4", 200, () -> Spel.fase == Spel.SPELEN);
            doe(() -> { Spel.serverStart(s); Spel.erbij(p); });
            controle("potje 4 (crash)");
            // potje 5: andere windrichting
            doe(() -> { p.setGameMode(GameType.SURVIVAL); ga(Vec3.atBottomCenterOf(o), Vec3.atCenterOf(o.offset(10, 1, 0))); });
            wacht("speelt 5", 200, () -> Spel.fase == Spel.SPELEN);
            doe(() -> eis("kijkt oost", Spel.voor == Direction.EAST));
            doe(() -> {
                Deque<Stap> r5 = new ArrayDeque<>(plan);
                plan.clear();
                plan.add(r5.poll());
                for (int i = 0; i < 4; i++) druk(Bouwplan.KNOP_X[Spel.plan.volgorde.get(i)], 4);
                wacht("oost deur 1 open", 60, () -> Spel.kamer == 2 && l.getBlockState(Spel.w(0, 0, 5)).isAir());
                ga(0, 0, 21, 0, 1.5, 30);
                wacht("oost deur 2 open", 60, () -> Spel.kamer == 3 && l.getBlockState(Spel.w(0, 0, 23)).isAir());
                ga(0, 0, 30, 0, 2, 33);
                foto("18_oost_tellen");
                doe(() -> Spel.meteenStoppen());
                plan.addAll(r5);
            });
            controle("potje 5");
            doe(() -> log("ALLES KLAAR fouten=" + fouten));
            rest.poll();
            plan.addAll(rest);
        });
    }
}
