package nl.neblo09.rodeballon;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Houdt bij waar je in het verhaal bent. */
final class Spel {
    static final int NIKS = 0, GANG = 1, DORP = 2, FINALE = 3;
    static final int MINUUT = 1200;

    static int fase = NIKS;
    static int ticks;
    static UUID slachtoffer;
    static Huis huis;
    static Gang gang;
    static Dorp dorp;
    static Finale finale;
    private static int buiten;
    /** alleen voor de zelftest */
    static ServerPlayer test;

    static double minuut() { return ticks / (double) MINUUT; }

    /** 1 t/m 5: hoe erg het is. Loopt op tot vlak voor minuut 35. */
    static int niveau() {
        double m = minuut();
        return m < 6 ? 1 : m < 13 ? 2 : m < 20 ? 3 : m < 27 ? 4 : 5;
    }

    static ServerPlayer speler(MinecraftServer server) {
        if (test != null) return test;
        return slachtoffer == null ? null : server.getPlayerList().getPlayer(slachtoffer);
    }

    static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        try {
            if (fase == NIKS) zoeken(server, level);
            else spelen(server, level);
        } catch (RuntimeException e) { // nooit je wereld laten crashen tijdens een opname
            LogUtils.getLogger().error("rodeballon", e);
            if (Zelftest.AAN) Zelftest.fout(e);
        }
    }

    private static List<ServerPlayer> spelers(MinecraftServer server) {
        return test != null ? List.of(test) : server.getPlayerList().getPlayers();
    }

    private static void zoeken(MinecraftServer server, ServerLevel level) {
        int t = server.getTickCount();
        for (ServerPlayer p : spelers(server)) {
            if (p.level() != level || p.isSpectator() || !p.isAlive()) continue;
            if (t % 40 == 0) Huis.zoek(level, p);
            for (Huis h : Huis.ALLE.values()) {
                if (h.gebruikt) continue;
                Vec3 rel = p.position();
                double d = rel.distanceTo(h.deur.vec(0, 0, 0));
                if (d < 40 && !h.gangKlaar) {
                    Gang g = new Gang(level, h);
                    if (g.geladen(level)) g.bouw(level);
                }
                if (t % 500 == 0) h.lok(level, p);
                if (h.gangKlaar && inDeur(h.deur, rel)) {
                    begin(level, p, h);
                    return;
                }
            }
        }
    }

    private static boolean inDeur(Frame f, Vec3 p) {
        return f.u(p) > 0.25 && f.u(p) < 1.6 && Math.abs(f.v(p)) < 0.6 && f.h(p) > -0.6 && f.h(p) < 1.5;
    }

    static void begin(ServerLevel level, ServerPlayer p, Huis h) {
        slachtoffer = p.getUUID();
        huis = h;
        ticks = 0;
        gang = new Gang(level, h);
        gang.bouw(level); // fris, ook als er al eens iemand binnen is geweest
        fase = GANG;
        buiten = 0;
        gang.naarBinnen(level, p);
        opslaan(level.getServer());
    }

    private static void spelen(MinecraftServer server, ServerLevel level) {
        ServerPlayer p = speler(server);
        if (p == null || p.level() != level) return; // pauze als je weg bent
        ticks++;
        if (ticks % 200 == 0) opslaan(server);
        if (ticks % 20 == 0) geenMonsters(level);
        switch (fase) {
            case GANG -> {
                if (!p.isAlive()) return;
                if (gang.erin(p)) {
                    buiten = 0;
                    gang.tick(level, p);
                    // vrienden die ook naar binnen lopen komen in dezelfde gang
                    for (ServerPlayer q : spelers(server)) if (q != p && inDeur(huis.deur, q.position())) gang.naarBinnen(level, q);
                } else if (++buiten > 60) {
                    gang.opruimen(level);
                    if (gang.geknapt) naarDorp(level, p);
                    else stop(server); // dood of weggeteleporteerd: het huisje wacht gewoon weer
                }
            }
            case DORP -> dorp.tick(level, p);
            case FINALE -> finale.tick(level, p);
            default -> { }
        }
    }

    private static void geenMonsters(ServerLevel level) {
        AABB box = new AABB(huis.deur.o()).inflate(110, 400, 110);
        for (Monster m : level.getEntitiesOfClass(Monster.class, box)) if (!m.isPersistenceRequired()) m.discard();
    }

    static void ballonGeknapt(MinecraftServer server) {
        opslaan(server);
    }

    static void naarDorp(ServerLevel level, ServerPlayer p) {
        huis.gebruikt = true;
        fase = DORP;
        dorp = new Dorp(level, huis, p);
        opslaan(level.getServer());
    }

    static void stalkerWeg() {
        if (dorp != null) dorp.stalkerWeg();
    }

    static void naarFinale(ServerLevel level, BlockPos taart) {
        if (dorp != null) dorp.stop(level);
        finale = new Finale(level, huis, taart);
        fase = FINALE;
        opslaan(level.getServer());
    }

    static void stop(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (gang != null) gang.opruimen(level);
        if (dorp != null) dorp.stop(level);
        List<net.minecraft.world.entity.Entity> weg = new ArrayList<>();
        for (var e : level.getAllEntities()) if (e instanceof BallonVillager || e instanceof Stalker) weg.add(e);
        weg.forEach(net.minecraft.world.entity.Entity::discard);
        gang = null;
        dorp = null;
        finale = null;
        fase = NIKS;
        slachtoffer = null;
        opslaan(server);
    }

    static void bericht(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }

    // ---------------- opslaan in de wereldmap ----------------
    private static Path bestand(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("rodeballon.properties");
    }

    private static String pos(BlockPos b) { return b.getX() + "," + b.getY() + "," + b.getZ(); }

    private static BlockPos pos(String s) {
        int[] i = getallen(s);
        return new BlockPos(i[0], i[1], i[2]);
    }

    private static int[] getallen(String s) { return Arrays.stream(s.split(",")).mapToInt(Integer::parseInt).toArray(); }

    static void opslaan(MinecraftServer server) {
        Properties q = new Properties();
        for (Huis h : Huis.ALLE.values()) {
            q.setProperty("huis." + h.key, String.join(";", pos(h.deur.o()), h.deur.in().getName(), h.stijl, "" + h.gebruikt,
                    h.gebouwen.stream().map(b -> Arrays.stream(b).mapToObj(String::valueOf).collect(Collectors.joining(","))).collect(Collectors.joining("/"))));
        }
        q.setProperty("fase", "" + fase);
        if (fase != NIKS) {
            q.setProperty("ticks", "" + ticks);
            q.setProperty("speler", slachtoffer.toString());
            q.setProperty("in", "" + huis.key);
            if (gang != null) q.setProperty("geknapt", "" + gang.geknapt);
            if (dorp != null) dorp.opslaan(q);
            if (finale != null) q.setProperty("taart", pos(finale.taart));
        }
        try (Writer w = Files.newBufferedWriter(bestand(server))) {
            q.store(w, "De Rode Ballon");
        } catch (IOException e) {
            LogUtils.getLogger().warn("rodeballon: opslaan mislukt", e);
        }
    }

    static void laden(MinecraftServer server) {
        Huis.leeg();
        fase = NIKS;
        gang = null;
        dorp = null;
        finale = null;
        slachtoffer = null;
        Path file = bestand(server);
        if (!Files.exists(file)) return;
        Properties q = new Properties();
        try (Reader r = Files.newBufferedReader(file)) {
            q.load(r);
            for (String k : q.stringPropertyNames()) {
                if (!k.startsWith("huis.")) continue;
                String[] d = q.getProperty(k).split(";", -1);
                List<int[]> gebouwen = new ArrayList<>();
                if (!d[4].isEmpty()) for (String b : d[4].split("/")) gebouwen.add(getallen(b));
                long key = Long.parseLong(k.substring(5));
                Huis h = new Huis(key, new Frame(pos(d[0]), Direction.byName(d[1])), d[2], gebouwen);
                h.gebruikt = Boolean.parseBoolean(d[3]);
                Huis.ALLE.put(key, h);
            }
            int was = Integer.parseInt(q.getProperty("fase", "0"));
            if (was == NIKS) return;
            ServerLevel level = server.overworld();
            huis = Huis.ALLE.get(Long.parseLong(q.getProperty("in")));
            slachtoffer = UUID.fromString(q.getProperty("speler"));
            ticks = Integer.parseInt(q.getProperty("ticks"));
            if (huis == null) return;
            gang = new Gang(level, huis);
            gang.geknapt = Boolean.parseBoolean(q.getProperty("geknapt", "true"));
            if (was >= DORP) dorp = new Dorp(huis, q);
            if (was == FINALE) finale = new Finale(level, huis, pos(q.getProperty("taart")));
            fase = was;
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().warn("rodeballon: laden mislukt, begint opnieuw", e);
            fase = NIKS;
        }
    }

    static void afsluiten(MinecraftServer server) {
        if (dorp != null && fase == DORP) dorp.herstel(server.overworld());
        opslaan(server);
    }
}
