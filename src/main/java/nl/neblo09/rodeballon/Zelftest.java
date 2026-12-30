package nl.neblo09.rodeballon;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

/** Alleen met -Drodeballon.test=prep|vol|foto (testserver). Speelt het hele verhaal een keer door. */
final class Zelftest {
    static final String SOORT = System.getProperty("rodeballon.test", "");
    static final boolean AAN = !SOORT.isEmpty();

    private record Stap(String naam, int max, BooleanSupplier klaar) {}

    private static final Deque<Stap> stappen = new ArrayDeque<>();
    private static MinecraftServer server;
    private static ServerLevel level;
    private static ServerPlayer p;
    private static int t, fouten;
    private static BlockPos dorp;

    static void init() {
        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> tick(e.server()));
    }

    static void fout(Throwable e) { fouten++; }

    private static void log(String s) { LogUtils.getLogger().info("ZELFTEST {}", s); }

    private static void doe(String naam, Runnable r) { stappen.add(new Stap(naam, 1, () -> { r.run(); return true; })); }
    private static void wacht(String naam, int max, BooleanSupplier b) { stappen.add(new Stap(naam, max, b)); }
    private static void pauze(int n) { stappen.add(new Stap("", n, () -> t >= n)); }

    private static void foto(String naam) {
        doe("", () -> LogUtils.getLogger().info("FOTO {}", naam));
        pauze(45);
    }

    private static void tick(MinecraftServer s) {
        if (server == null) {
            server = s;
            level = s.overworld();
            plan();
        }
        Stap stap = stappen.peek();
        if (stap == null) return;
        t++;
        boolean ok;
        try {
            ok = stap.klaar.getAsBoolean();
        } catch (RuntimeException e) {
            LogUtils.getLogger().error("ZELFTEST FOUT bij " + stap.naam, e);
            fouten++;
            ok = true;
        }
        if (!ok && t < stap.max) return;
        if (!stap.naam.isEmpty()) log(stap.naam + (ok ? "=ok" : "=MISLUKT") + " na " + t + " ticks");
        if (!ok) fouten++;
        stappen.poll();
        t = 0;
    }

    private static void ga(Vec3 at, float yaw, float pitch) {
        if (SOORT.equals("foto")) p.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw, pitch, true);
        else { p.snapTo(at.x, at.y, at.z, yaw, pitch); p.setYHeadRot(yaw); }
    }

    private static void kijk(Vec3 naar) {
        Vec3 d = naar.subtract(p.getEyePosition());
        ga(p.position(), Hulp.hoekNaar(p.position(), naar), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
    }

    private static Frame g() { return Spel.gang.f; }
    private static float in() { return Spel.huis.deur.in().toYRot(); }

    private static boolean loop(double doel, double stap) {
        double u = g().u(p.position());
        if (Math.abs(doel - u) <= stap) return true;
        ga(g().vec(u + Math.signum(doel - u) * stap, 0, 0), doel > u ? in() : in() + 180, 0);
        return false;
    }

    private static void plan() {
        if (SOORT.equals("foto")) {
            wacht("speler", 20000, () -> !server.getPlayerList().getPlayers().isEmpty());
            doe("", () -> { p = server.getPlayerList().getPlayers().get(0); p.setGameMode(GameType.CREATIVE); level.setDayTime(3000); });
        } else {
            doe("", () -> {
                var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "zelftest");
                p = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
                new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), p, CommonListenerCookie.createInitial(profile, false));
            });
        }
        if (SOORT.equals("prep")) {
            doe("", () -> {
                dorp = level.findNearestMapStructure(StructureTags.VILLAGE, BlockPos.ZERO, 100, false);
                log("village bij " + dorp);
                for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) level.setChunkForced((dorp.getX() >> 4) + x, (dorp.getZ() >> 4) + z, true);
            });
            wacht("chunks", 6000, () -> {
                for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) if (level.getChunkSource().getChunkNow((dorp.getX() >> 4) + x, (dorp.getZ() >> 4) + z) == null) return false;
                return true;
            });
            doe("", () -> { ga(new Vec3(dorp.getX(), 80, dorp.getZ()), 0, 0); Spel.test = p; });
            wacht("huis gebouwd", 400, () -> !Huis.ALLE.isEmpty());
            doe("", () -> {
                Huis h = Huis.ALLE.values().iterator().next();
                log("gebouwen: " + h.gebouwen.size() + " stijl " + h.stijl + " deur " + h.deur);
                Frame f = h.deur;
                for (int hh = 3; hh >= -1; hh--) {
                    StringBuilder b = new StringBuilder("h" + hh + ": ");
                    for (int u = -3; u <= 8; u++) {
                        for (int v = -4; v <= 4; v++) {
                            var st = level.getBlockState(f.at(u, v, hh));
                            String n = st.getBlock().getDescriptionId();
                            b.append(st.isAir() ? '.' : n.contains("door") ? 'D' : n.contains("black_concrete") ? '#' : n.contains("glass") ? 'g' : n.contains("ballon") ? 'O' : n.contains("sign") ? 'S' : n.contains("grass") || n.contains("dirt") || n.contains("sand") && !n.contains("stone") ? '_' : 'x');
                        }
                        b.append(' ');
                    }
                    log(b.toString());
                }
                Spel.test = null;
            });
            doe("klaar fouten=" + 0, () -> log("PREP KLAAR fouten=" + fouten));
            doe("", () -> server.halt(false));
            return;
        }
        boolean foto = SOORT.equals("foto");
        doe("", () -> {
            if (!foto) Spel.test = p;
            Huis h = Huis.ALLE.values().iterator().next();
            Spel.huis = h;
            Vec3 at = h.deur.vec(-6.5, 1.5, 3.5);
            ga(at, Hulp.hoekNaar(at, h.deur.vec(0, 0, 0)), 8);
            for (String st : new String[] {"plains", "desert", "savanna", "snowy", "taiga"}) log("deur " + st + "=" + Huis.deurRichting(level, st));
        });
        if (foto) { pauze(300); foto("01_huis"); doe("", () -> { ga(Spel.huis.deur.vec(-3, 0, 0), in(), 5); open(); }); pauze(40); foto("02_deur"); }
        wacht("gang gebouwd", 400, () -> Spel.huis.gangKlaar);
        doe("", () -> ga(Spel.huis.deur.vec(0.5, 0, 0), in(), 0));
        wacht("naar binnen", 60, () -> Spel.fase == Spel.GANG && Spel.gang.erin(p));
        if (foto) { pauze(60); foto("03_gang"); }
        wacht("lopen naar 13", 400, () -> loop(13, 0.22));
        if (foto) { doe("", () -> { ga(g().vec(14, 0, 0), in() + 60, 0); }); foto("04_raam"); }
        wacht("lopen naar feest", 400, () -> loop(26.6, 0.22));
        if (foto) { pauze(55); foto("05_feest"); }
        pauze(120);
        wacht("de lus", 1500, () -> loop(50, 0.22) && Spel.gang.voortgang() < 60);
        if (foto) foto("06_lus");
        wacht("lopen naar kamer", 900, () -> loop(68.5, 0.22));
        if (foto) { pauze(60); foto("07_jarige"); }
        wacht("hij kijkt op", 200, () -> Spel.gang.jarige().gezicht() == BallonVillager.NAAR_JOU);
        doe("knal", () -> Spel.gang.ballon().hurtServer(level, level.damageSources().generic(), 1));
        wacht("", 300, () -> Spel.gang.naKnal() > 95);
        if (foto) foto("08_naar_ballon");
        wacht("", 300, () -> Spel.gang.naKnal() > 200);
        if (foto) foto("09_zielig");
        wacht("", 300, () -> Spel.gang.naKnal() >= 363);
        if (foto) doe("", () -> LogUtils.getLogger().info("FOTO 10_schrik"));
        wacht("verdwenen", 300, () -> Spel.gang.naKnal() == -1 && Spel.gang.jarige().isRemoved());
        wacht("terug tot 50", 900, () -> loop(50, 0.3));
        if (foto) { pauze(30); foto("11_terug"); }
        wacht("terug naar buiten", 900, () -> Spel.fase == Spel.DORP || loop(0.1, 0.3) && Spel.fase == Spel.DORP);
        doe("", () -> {
            var k = Spel.dorp.kistjes;
            log("kistjes " + k.size() + " " + k.stream().map(b -> b.toShortString() + (level.getBlockEntity(b) instanceof ChestBlockEntity ? " kist" : " GEEN KIST")).toList());
            if (k.size() != 3) fouten++;
        });
        if (foto) { pauze(20); foto("12_buiten"); doe("", () -> {
            BlockPos k = Spel.dorp.kistjes.get(0);
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) if (Hulp.staanbaar(level, k.relative(d))) { ga(k.relative(d).getBottomCenter(), 0, 0); break; }
            kijk(Vec3.atCenterOf(k)); }); pauze(20); foto("13_kist"); }
        doe("", () -> { BlockPos b = plein(); ga(b.getBottomCenter(), in() + 180, 0); });
        if (foto) pauze(60);
        for (String naam : Eng.NAMEN) {
            doe("", () -> { p.setHealth(20); log("eng " + naam + "=" + Spel.dorp.eng.doe(naam, level, p)); });
            if (foto && Set.of("borden", "kring", "nabij", "staren", "spoor", "regen").contains(naam)) { pauze(20); if (naam.equals("nabij") || naam.equals("kring")) doe("", () -> {
                var e = naam.equals("nabij") ? level.getEntitiesOfClass(BallonVillager.class, p.getBoundingBox().inflate(20)) : level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, p.getBoundingBox().inflate(24), v -> v.isNoAi());
                if (!e.isEmpty()) { if (e.get(0) instanceof BallonVillager v) v.kijktijd = 80; kijk(e.get(0).getEyePosition()); } }); foto("14_" + naam); }
            pauze(foto ? 40 : 110);
        }
        pauze(300);
        wacht("stalker", 3000, () -> Spel.dorp.stalker() != null && !Spel.dorp.stalker().isRemoved());
        if (foto) { doe("", () -> { Stalker s = Spel.dorp.stalker(); BlockPos at = Hulp.rondom(p, 0, 4); if (at != null) s.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5); s.decor = true; kijk(s.getEyePosition()); }); pauze(15); foto("15_stalker"); }
        doe("", () -> Spel.dorp.stalker().decor = false);
        doe("", () -> Spel.dorp.stalker().hurtServer(level, level.damageSources().playerAttack(p), 1));
        wacht("stalker vlucht", 200, () -> Spel.dorp.stalker() == null);
        if (foto) { pauze(10); foto("16_stalker_weg"); }
        doe("", () -> { Spel.ticks = 13 * Spel.MINUUT; });
        wacht("minuut 13", 1200, () -> Spel.dorp.kijker() != null && !Spel.dorp.kijker().isRemoved());
        if (foto) { doe("", () -> { Spel.dorp.kijker().kijktijd = 60; kijk(Spel.dorp.kijker().getEyePosition()); }); pauze(8); foto("17_minuut13"); }
        wacht("aankijken = weg", 200, () -> { if (Spel.dorp.bezoek == 0) kijk(Spel.dorp.kijker().getEyePosition()); return Spel.dorp.bezoek == 1; });
        doe("", () -> { if (level.getBlockEntity(Spel.dorp.kistjes.get(0)) instanceof ChestBlockEntity c) c.startOpen(p); });
        wacht("kist 1 (openen)", 60, () -> Spel.dorp.gevonden == 1);
        doe("", () -> log("in kist: " + (level.getBlockEntity(Spel.dorp.kistjes.get(0)) instanceof ChestBlockEntity c ? c.getItem(13) : "?")));
        pauze(40);
        for (int i = 1; i < 3; i++) {
            final int n = i;
            doe("", () -> level.destroyBlock(Spel.dorp.kistjes.get(n), false));
            wacht("kist " + (i + 1) + " (slopen)", 60, () -> Spel.dorp.gevonden == n + 1);
            pauze(60);
        }
        doe("minuut 34", () -> { Spel.ticks = 34 * Spel.MINUUT; });
        pauze(foto ? 100 : 1200);
        doe("opslaan/laden", () -> { Spel.opslaan(server); int g = Spel.dorp.gevonden; Spel.dorp.stop(level); Spel.laden(server); if (Spel.fase != Spel.DORP || Spel.dorp.gevonden != g || Spel.dorp.kistjes.size() != 3) throw new IllegalStateException("laden"); });
        doe("", () -> {
            BlockPos b = plein();
            ga(b.getBottomCenter(), in(), 12);
            BlockPos a = b.relative(Spel.huis.deur.in(), 3);
            for (int i = -1; i <= 1; i++) {
                BlockPos q = Hulp.plek(level, a.getX() + i, b.getY(), a.getZ() + 0.5);
                if (q == null) q = a.offset(i, 0, 0);
                q = new BlockPos(a.getX() + i, a.getY(), a.getZ());
                level.setBlockAndUpdate(q.below(), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(q, i == -1 ? Blocks.CANDLE.defaultBlockState() : i == 0 ? Blocks.CAKE.defaultBlockState() : BallonBlok.staand());
            }
        });
        wacht("finale begint", 60, () -> Spel.fase == Spel.FINALE);
        if (foto) { pauze(120); foto("20_liedje"); }
        wacht("", 700, () -> Spel.finale.t >= Finale.LICHT - 20);
        doe("", () -> log("ballonnen in huizen: " + tel()));
        if (foto) doe("", () -> { p.getAbilities().flying = true; p.onUpdateAbilities(); Vec3 at = Vec3.atCenterOf(Spel.finale.taart).add(-14, 13, -14); ga(at, Hulp.hoekNaar(at, Vec3.atCenterOf(Spel.finale.taart)), 32); });
        wacht("", 700, () -> Spel.finale.t >= Finale.LICHT + 30);
        if (foto) { foto("21_ballonnen"); doe("", () -> vlakbijHuis()); pauze(10); foto("22_huis_vol"); doe("", () -> { Vec3 at = Vec3.atCenterOf(Spel.finale.taart).add(-14, 13, -14); ga(at, Hulp.hoekNaar(at, Vec3.atCenterOf(Spel.finale.taart)), 32); }); }
        wacht("", 700, () -> Spel.finale.t >= Finale.SCHEUR + 100);
        if (foto) foto("23_scheur");
        wacht("jager", 900, () -> Spel.finale.jager != null);
        if (foto) { doe("", () -> { BlockPos b = plein(); p.setGameMode(GameType.SURVIVAL); ga(b.getBottomCenter(), 0, 0); }); pauze(75); doe("", () -> { BlockPos at = Hulp.rondom(p, 0, 6); if (at != null) Spel.finale.jager.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5); kijk(Spel.finale.jager.getEyePosition()); }); pauze(6); foto("24_jager"); }
        wacht("hij pakt je", 20 * 90, () -> !p.isAlive());
        if (foto) { pauze(20); foto("25_dood"); }
        else doe("", () -> p.setHealth(20));
        if (!foto) wacht("afgelopen", 400, () -> Spel.fase == Spel.NIKS);
        doe("", () -> log("ALLES KLAAR fouten=" + fouten));
        doe("", () -> server.halt(false));
    }

    private static void open() {
        var d = Spel.huis.deur.o();
        var s = level.getBlockState(d);
        if (s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock b) b.setOpen(null, level, s, d, true);
    }

    private static BlockPos plein() {
        Frame f = Spel.huis.deur;
        for (int u = -4; u > -16; u--) {
            Vec3 v = f.vec(u, 0, 0);
            BlockPos b = Hulp.plek(level, v.x, v.y, v.z);
            if (b != null && !Hulp.dak(level, b)) return b;
        }
        return f.at(-3, 0, 0);
    }

    private static void vlakbijHuis() {
        for (int[] b : Spel.huis.gebouwen) {
            for (BlockPos c : BlockPos.betweenClosed(b[0], b[1], b[2], b[3], b[4], b[5])) {
                var s = level.getBlockState(c);
                if (!(s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) || s.getValue(net.minecraft.world.level.block.DoorBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) continue;
                Frame f = new Frame(c.immutable(), s.getValue(net.minecraft.world.level.block.DoorBlock.FACING));
                ((net.minecraft.world.level.block.DoorBlock) s.getBlock()).setOpen(null, level, s, c.immutable(), true);
                ga(f.vec(-4, 1.2, 0.3), f.in().toYRot(), 5);
                return;
            }
        }
    }

    private static int tel() {
        int n = 0;
        for (int[] b : Spel.huis.gebouwen) for (BlockPos c : BlockPos.betweenClosed(b[0], b[1], b[2], b[3], b[4], b[5])) if (level.getBlockState(c).is(BallonMod.BALLON_BLOK.get())) n++;
        return n;
    }
}
