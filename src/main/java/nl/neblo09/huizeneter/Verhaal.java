package nl.neblo09.huizeneter;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import org.joml.Quaternionf;

/** Het verhaal, van de village tot het einde. Alles samen past in 40 minuten. */
final class Verhaal {
    static final int UIT = 0, AANKOMST = 1, DORP = 2, STAPPEN = 3, HAND = 4, SPOOR = 5, BINNEN = 6, VELD = 7, GROT = 8, EETZAAL = 9, GEZIEN = 10, ACHTERNA = 11, NETHER = 12, BOUWEN = 13, KOMT = 14, TILT = 15, JAAGT = 16, EINDE = 17, KLAAR = 18;
    static final String[] NAMEN = {"uit", "aankomst", "village", "voetstappen", "de hand", "het spoor", "in het gevallen huis", "huizenveld", "grot", "eetzaal", "gezien", "achterna", "nether", "huis bouwen", "hij komt", "opgetild", "hij jaagt", "einde", "klaar"};
    /** uiterste minuut per fase; daarna helpt de hand een handje */
    private static final double[] UITERLIJK = {0, 6, 99, 99, 99, 11.5, 13, 17, 21, 23, 99, 25, 30, 36, 99, 99, 99, 99, 99};
    static final int STAP_MINUUT = 5;

    static ServerLevel wereld;
    static int fase, t;
    /** ticks sinds je in de wereld bent */
    static long tijd;
    static UUID wie;
    static boolean aangekomen;
    private static int spelerNr = -1;
    private static final Set<String> gedaan = new HashSet<>();

    // lopende scene
    static Eter eter;
    static Arm arm;
    static Drager drager;
    private static Villager slachtoffer;
    private static int[] doelHuis;
    private static Map<BlockPos, BlockState> gepakt;
    private static Vec3 plek = Vec3.ZERO, doel;
    private static double stijg, half;
    private static Direction voorkant = Direction.NORTH;
    private static int veldTimer, schrik = 200, stalk = 200, gekeken, paniek, hulp;
    private static Vec3 hulpNaar;
    private static Arm hulpArm;
    private static ServerPlayer paniekDoor;
    static final Set<BlockPos> gebouwd = new HashSet<>();
    private static boolean gedood, vloerKlaar;
    private record Later(long wanneer, Runnable r) {}
    private static final List<Later> later = new ArrayList<>();

    static double minuut() { return tijd / 1200.0; }

    static ServerPlayer speler(MinecraftServer s) {
        var lijst = s.getPlayerList().getPlayers();
        if (lijst.isEmpty()) return null;
        return wie == null ? lijst.get(0) : s.getPlayerList().getPlayer(wie);
    }

    /** Geen gewone monsters op de route: alleen hij. */
    static boolean magNiet(net.minecraftforge.event.entity.EntityJoinLevelEvent e) {
        if (fase == UIT || fase == KLAAR || e.getLevel() != wereld || !(e.getEntity() instanceof net.minecraft.world.entity.monster.Enemy)) return false;
        double a = Route.a(e.getEntity().position()), b = Route.b(e.getEntity().position());
        return a > -140 && a < Route.mond + 340 && Math.abs(b) < 140;
    }

    // ---------------- begin ----------------
    static void start(MinecraftServer s) {
        leeg();
        wereld = s.overworld();
        if (laden(s)) return;
        if (wereld.getGameTime() < 200) bouwen(s); // alleen in een nieuwe wereld, je andere werelden blijven heel
    }

    static boolean bouwen(MinecraftServer s) {
        leeg();
        wereld = s.overworld();
        if (!Route.bouw(wereld)) {
            LogUtils.getLogger().warn("huizeneter: geen village gevonden");
            return false;
        }
        Vec3 p = Route.PUNT.get("spawn");
        Hulp.commando(s, "setworldspawn " + (int) Math.floor(p.x) + " " + (int) p.y + " " + (int) Math.floor(p.z));
        Hulp.commando(s, "gamerule keep_inventory true");
        Hulp.commando(s, "gamerule advance_time false");
        Hulp.commando(s, "gamerule advance_weather false");
        wereld.setDayTime(2500);
        fase = AANKOMST;
        opslaan(s);
        return true;
    }

    private static void leeg() {
        fase = UIT;
        t = 0;
        tijd = 0;
        wie = null;
        aangekomen = false;
        spelerNr = -1;
        gedaan.clear();
        gebouwd.clear();
        later.clear();
        scene();
        Route.opnieuw();
    }

    private static void scene() {
        if (eter != null) eter.discard();
        if (arm != null) arm.discard();
        if (drager != null) drager.weg();
        if (slachtoffer != null) slachtoffer.discard();
        if (hulpArm != null) hulpArm.discard();
        eter = null;
        arm = hulpArm = null;
        drager = null;
        slachtoffer = null;
        gepakt = null;
        doelHuis = null;
        hulp = 0;
        stalk = 200;
    }

    static void naar(int f) {
        LogUtils.getLogger().info("huizeneter: {} -> {} op minuut {}", NAMEN[fase], NAMEN[f], String.format("%.1f", minuut()));
        fase = f;
        t = 0;
        gekeken = 0;
        if (wereld != null) opslaan(wereld.getServer());
    }

    private static boolean eens(String s) { return gedaan.add(s); }
    private static void straks(int ticks, Runnable r) { later.add(new Later(tijd + ticks, r)); }

    // ---------------- elke tick ----------------
    static void tick(MinecraftServer s) {
        if (fase == UIT || fase == KLAAR) return;
        ServerPlayer p = speler(s);
        if (p == null || !p.isAlive() && fase != EINDE || p.level() != wereld) return;
        try {
            stap(s, wereld, p);
        } catch (RuntimeException e) { // een fout mag nooit je opname laten crashen
            LogUtils.getLogger().error("huizeneter", e);
            Proef.fout();
        }
    }

    private static void stap(MinecraftServer s, ServerLevel l, ServerPlayer p) {
        tijd++;
        t++;
        if (!aangekomen) {
            aangekomen = true;
            wie = p.getUUID();
            Vec3 q = Route.PUNT.get("spawn");
            p.teleportTo(l, q.x, q.y, q.z, Set.of(), Hulp.hoek(q, Vec3.atCenterOf(Route.o)), 0F, true);
        }
        if (spelerNr != p.getId()) { // net binnen of net doodgegaan
            if (spelerNr != -1 && fase > DORP && fase < EINDE) {
                Vec3 q = terug();
                p.teleportTo(l, q.x, q.y, q.z, Set.of(), p.getYRot(), 0F, true);
                if (fase >= KOMT) naar(JAAGT);
            }
            spelerNr = p.getId();
        }
        if (!later.isEmpty()) {
            List<Later> nu = later.stream().filter(x -> x.wanneer <= tijd).toList();
            later.removeAll(nu);
            nu.forEach(x -> x.r.run());
        }
        if (tijd % 300 == 0) opslaan(s);
        if (tijd % 20 == 0) {
            licht(l);
            for (Monster m : l.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(90, 120, 90))) if (!m.isPersistenceRequired()) m.discard();
            if (fase >= ACHTERNA) for (var m : l.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, p.getBoundingBox().inflate(80))) if (Route.a(m.position()) > Route.mond + 140) m.discard(); // de dieren zijn al gevlucht
        }
        if (paniek > 0) bang(l);
        if (hulp > 0) {
            handje(l, p);
            return;
        }
        if (minuut() > UITERLIJK[fase]) teLang(l, p);
        switch (fase) {
            case AANKOMST -> {
                if (Route.a(p.position()) > -44 && p.position().multiply(1, 0, 1).distanceTo(Vec3.atCenterOf(Route.o).multiply(1, 0, 1)) < 52) naar(DORP);
            }
            case DORP -> dorp(l, p);
            case STAPPEN -> stappen(l, p);
            case HAND -> hand(l, p);
            case SPOOR -> spoor(l, p);
            case BINNEN -> binnen(l, p);
            case VELD -> veld(l, p);
            case GROT -> grot(l, p);
            case EETZAAL -> eetzaal(l, p);
            case GEZIEN -> gezien(l, p);
            case ACHTERNA -> achterna(l, p);
            case NETHER, BOUWEN -> nether(l, p);
            case KOMT -> komt(l, p);
            case TILT -> tilt(l, p);
            case JAAGT -> jaagt(l, p);
            case EINDE -> einde(s, l, p);
            default -> { }
        }
    }

    /** Het wordt langzaam later, zonder dat de dag-nachtcyclus je verrast. */
    private static void licht(ServerLevel l) {
        long wil = switch (fase) {
            case AANKOMST, DORP -> 2500 + tijd / 2;
            case STAPPEN, HAND, SPOOR, BINNEN -> 7500;
            case VELD -> 11400;
            case GROT, EETZAAL, GEZIEN -> 12600;
            default -> 12950;
        };
        long nu = l.getDayTime() % 24000;
        if (Math.abs(wil - nu) > 8) l.setDayTime(nu + Math.clamp(wil - nu, -400, fase >= GROT ? 200 : 60));
    }

    private static Vec3 terug() {
        return switch (fase) {
            case STAPPEN, HAND -> Route.opGrond(wereld, 3, 3);
            case SPOOR, BINNEN -> Route.opGrond(wereld, Route.a0 + 25, 0);
            case VELD -> Route.opGrond(wereld, Route.a0 + 66, 0);
            case GROT -> Route.PUNT.get("mond");
            case EETZAAL, GEZIEN -> Route.inGrot(74, 0);
            case ACHTERNA -> Route.inGrot(90, 5);
            case NETHER -> Route.PUNT.get("uitgang");
            default -> Route.PUNT.get("kist").add(3, 0, 3);
        };
    }

    // ---------------- te lang bezig: de hand zet je verder ----------------
    private static void teLang(ServerLevel l, ServerPlayer p) {
        switch (fase) {
            case AANKOMST -> pak(l, p, Route.opGrond(l, 3, 3));
            case SPOOR -> pak(l, p, Route.opGrond(l, Route.a0 + 32, 0));
            case BINNEN, VELD -> pak(l, p, Route.PUNT.get("mond"));
            case GROT -> pak(l, p, Route.inGrot(78, 0));
            case ACHTERNA -> pak(l, p, Route.PUNT.get("uitgang").add(Route.d.getStepX() * 4, 0, Route.d.getStepZ() * 4));
            case NETHER -> pak(l, p, Route.PUNT.get("kist").add(4, 0, 4));
            case BOUWEN -> aanbod(l, p);
            case EETZAAL -> zieMij(l, p);
            default -> { }
        }
    }

    private static void pak(ServerLevel l, ServerPlayer p, Vec3 heen) {
        LogUtils.getLogger().info("huizeneter: te lang bezig in {}, de hand brengt je verder", NAMEN[fase]);
        hulp = 1;
        hulpNaar = heen;
        if (fase == SPOOR && !gedaan.contains("huis1")) eersteHuis(l);
    }

    private static void handje(ServerLevel l, ServerPlayer p) {
        hulp++;
        boolean dak = Hulp.dak(l, p.blockPosition());
        if (hulp == 5) Hulp.klank(l, p.position(), HuizeneterMod.SUIS.get(), 5F, 0.8F);
        if (hulp == 20 && !dak) hulpArm = Arm.maak(l, p.position().add(0, 70, 0), 0, 7F);
        if (hulp > 20 && hulp <= 50 && hulpArm != null) {
            hulpArm.setPos(p.getX(), p.getY() + 3 + 67 * Math.pow(1 - (hulp - 20) / 30.0, 2), p.getZ());
            if (hulp == 44) hulpArm.greep(1F);
        }
        if (hulp == 40) Hulp.effect(p, MobEffects.DARKNESS, 90, 0);
        if (hulp == 48) Hulp.effect(p, MobEffects.BLINDNESS, 50, 0);
        if (hulp == 52) Hulp.klank(l, p.position(), HuizeneterMod.LOSRUKKEN.get(), 2F, 1.2F);
        if (hulp == 62) {
            if (hulpArm != null) hulpArm.discard();
            hulpArm = null;
            p.teleportTo(l, hulpNaar.x, hulpNaar.y + 0.2, hulpNaar.z, Set.of(), Route.d.toYRot(), 0F, true);
            p.resetFallDistance();
            Hulp.klank(l, hulpNaar, HuizeneterMod.STAP.get(), 2F, 1F);
            hulp = 0;
        }
    }

    // ---------------- deuren en bange villagers ----------------
    private static List<Villager> villagers(ServerLevel l, Vec3 at, double r) { return l.getEntitiesOfClass(Villager.class, new AABB(BlockPos.containing(at)).inflate(r, 12, r), v -> v != slachtoffer); }

    static void klik(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || fase < AANKOMST || fase > SPOOR) return;
        BlockState b = p.level().getBlockState(e.getPos());
        if (!(b.getBlock() instanceof DoorBlock) || b.getValue(DoorBlock.OPEN)) return; // alleen bij open doen
        deur(p.level(), p, e.getPos());
    }

    private static final String[] BANG = {"DICHT! DOE DICHT!!", "NEE niet de deur", "straks hoort hij het", "wil je dat hij terugkomt?!", "stil. STIL.", "zo begon het de vorige keer ook"};
    static int bangen;

    static void deur(ServerLevel l, ServerPlayer p, BlockPos at) {
        List<Villager> v = villagers(l, Vec3.atCenterOf(at), 18);
        bangen = v.size();
        if (v.isEmpty()) return;
        paniek = 150;
        paniekDoor = p;
        for (Villager q : v) {
            Hulp.klank(l, q.position(), SoundEvents.VILLAGER_HURT, 1F, 1.1F + l.getRandom().nextFloat() * 0.3F);
            l.broadcastEntityEvent(q, (byte) 42);
        }
        if (!gedaan.contains("bang" + tijd / 160)) {
            gedaan.add("bang" + tijd / 160);
            Villager q = v.get(0);
            for (Villager x : v) if (x.distanceTo(p) < q.distanceTo(p)) q = x;
            p.sendSystemMessage(Component.literal("<Villager> " + BANG[l.getRandom().nextInt(BANG.length)]));
        }
    }

    private static void bang(ServerLevel l) {
        paniek--;
        if (paniekDoor == null || paniek % 8 != 0) return;
        for (Villager v : villagers(l, paniekDoor.position(), 26)) {
            var b = v.getBrain();
            b.setMemoryWithExpiry(MemoryModuleType.HURT_BY, l.damageSources().generic(), 30);
            b.setMemoryWithExpiry(MemoryModuleType.HURT_BY_ENTITY, paniekDoor, 30);
            if (paniek % 24 == 0) {
                Vec3 weg = v.position().subtract(paniekDoor.position()).multiply(1, 0, 1).normalize().yRot((l.getRandom().nextFloat() - 0.5F) * 1.6F).scale(12).add(v.position());
                b.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(new Vec3(weg.x, Blokken.grond(l, (int) weg.x, (int) weg.z) + 1, weg.z), 0.85F, 1));
                l.broadcastEntityEvent(v, (byte) 42);
                if (l.getRandom().nextInt(3) == 0) Hulp.klank(l, v.position(), SoundEvents.VILLAGER_NO, 1F, 1.2F);
            }
        }
    }

    private static void iedereenBang(ServerPlayer p, int ticks) {
        paniekDoor = p;
        paniek = Math.max(paniek, ticks);
    }

    private static void bellen(ServerLevel l) {
        Vec3 m = Route.opGrond(l, 0, 0);
        for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(m).offset(-16, -6, -16), BlockPos.containing(m).offset(16, 12, 16)))
            if (l.getBlockState(b).getBlock() instanceof BellBlock k) k.attemptToRing(l, b.immutable(), null);
    }

    // ---------------- village: rondkijken ----------------
    private static void dorp(ServerLevel l, ServerPlayer p) {
        if (t == 1 && villagers(l, Vec3.atCenterOf(Route.o).add(0, p.getY(), 0), 60).size() < 6) { // altijd genoeg bange mensen
            for (int i = 0; i < 6; i++) {
                Villager v = EntityType.VILLAGER.create(l, EntitySpawnReason.EVENT);
                Vec3 q = Route.opGrond(l, -12 + i * 5, i % 2 == 0 ? 4 : -4);
                v.snapTo(q.x, q.y, q.z, 0, 0);
                v.setPersistenceRequired();
                l.addFreshEntity(v);
            }
        }
        if (t % 50 == 0) { // ze blijven naar boven kijken
            List<Villager> v = villagers(l, p.position(), 30);
            if (!v.isEmpty()) {
                Villager q = v.get(l.getRandom().nextInt(v.size()));
                q.getLookControl().setLookAt(q.getX() + 2, q.getY() + 22, q.getZ(), 30, 60);
                if (l.getRandom().nextInt(3) == 0) l.broadcastEntityEvent(q, (byte) 42);
            }
        }
        double m = minuut();
        if (m > 2 && eens("rommel1")) Hulp.klank(l, p.position().add(Route.d.getStepX() * 90, 20, Route.d.getStepZ() * 90), HuizeneterMod.DREUN.get(), 5F, 0.8F);
        if (m > 3.4 && eens("rommel2")) {
            Hulp.klank(l, p.position().add(Route.d.getStepX() * 110, 0, Route.d.getStepZ() * 110), HuizeneterMod.STAP.get(), 6F, 0.6F);
            iedereenBang(p, 60);
        }
        if (m > 4.5 && eens("stil")) Hulp.klank(l, p.position(), HuizeneterMod.ADEM.get(), 0.5F, 0.6F);
        if (tijd >= 1200L * STAP_MINUUT && t > 20 * 45 || tijd >= 1200L * 7) naar(STAPPEN);
    }

    private static void stappen(ServerLevel l, ServerPlayer p) {
        Vec3 van = p.position().add(Route.d.getStepX() * Math.max(12, 80 - t * 0.2), 0, Route.d.getStepZ() * Math.max(12, 80 - t * 0.2));
        if (t % 44 == 10) {
            Hulp.klank(l, van, HuizeneterMod.STAP.get(), 5F + t / 70F, 0.75F);
            trillen(l, p);
        }
        if (t == 54) {
            iedereenBang(p, 400);
            bellen(l);
        }
        if (t == 140 || t == 230) bellen(l);
        if (t == 330) Hulp.klank(l, p.position().add(0, 30, 0), HuizeneterMod.SUIS.get(), 6F, 0.7F);
        if (t >= 370) {
            doelHuis = kiesHuis(l, p);
            if (doelHuis == null) naar(SPOOR);
            else naar(HAND);
        }
    }

    private static void trillen(ServerLevel l, ServerPlayer p) {
        for (int i = 0; i < 14; i++) {
            double x = p.getX() + l.getRandom().nextGaussian() * 9, z = p.getZ() + l.getRandom().nextGaussian() * 9;
            BlockPos g = new BlockPos((int) Math.floor(x), Blokken.grond(l, (int) Math.floor(x), (int) Math.floor(z)), (int) Math.floor(z));
            if (!l.getBlockState(g).isAir()) l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, l.getBlockState(g)), x, g.getY() + 1.1, z, 7, 0.3, 0.1, 0.3, 0.15);
        }
    }

    // ---------------- de hand pakt een huis ----------------
    private static int[] kiesHuis(ServerLevel l, ServerPlayer p) {
        int[] best = null;
        double hoog = -1e9;
        for (int[] h : Route.huizen) {
            Vec3 m = new Vec3((h[0] + h[3]) / 2.0 + 0.5, (h[1] + h[4]) / 2.0, (h[2] + h[5]) / 2.0 + 0.5);
            double ver = m.distanceTo(p.position()), groot = Math.max(h[3] - h[0], h[5] - h[2]);
            if (p.getX() > h[0] - 2 && p.getX() < h[3] + 3 && p.getZ() > h[2] - 2 && p.getZ() < h[5] + 3 || groot > 13) continue;
            double s = p.getViewVector(1F).multiply(1, 0, 1).normalize().dot(m.subtract(p.position()).multiply(1, 0, 1).normalize()) * 22 - Math.abs(ver - 23) - groot * 0.8;
            if (s > hoog) {
                hoog = s;
                best = h;
            }
        }
        return best;
    }

    private static void hand(ServerLevel l, ServerPlayer p) {
        if (doelHuis == null) { // opnieuw geladen midden in de scene
            doelHuis = kiesHuis(l, p);
            if (doelHuis == null) {
                naar(SPOOR);
                return;
            }
        }
        int[] h = doelHuis;
        Vec3 m = new Vec3((h[0] + h[3]) / 2.0 + 0.5, 0, (h[2] + h[5]) / 2.0 + 0.5);
        int g = Route.rand(h);
        double maat = Math.max(10, Math.max(h[3] - h[0], h[5] - h[2]) * 1.15 + 2), top = h[4] + 2.5;
        if (t == 1) {
            voorkant = Direction.getApproximateNearest(p.getX() - m.x, 0, p.getZ() - m.z);
            double uit = (voorkant.getAxis() == Direction.Axis.X ? h[3] - h[0] : h[5] - h[2]) / 2.0 + 3;
            plek = m.add(voorkant.getStepX() * uit, 0, voorkant.getStepZ() * uit);
            int vx = (int) Math.floor(plek.x), vz = (int) Math.floor(plek.z);
            Route.kaal(l, vx, vz, Blokken.grond(l, vx, vz));
            slachtoffer = EntityType.VILLAGER.create(l, EntitySpawnReason.EVENT);
            slachtoffer.snapTo(plek.x, Blokken.grond(l, vx, vz) + 1, plek.z, voorkant.toYRot(), 0);
            slachtoffer.setNoAi(true);
            slachtoffer.setInvulnerable(true);
            slachtoffer.setPersistenceRequired();
            l.addFreshEntity(slachtoffer);
            arm = Arm.maak(l, m.add(0, top + 95, 0), voorkant.toYRot(), (float) maat);
            Hulp.klank(l, m.add(0, top + 20, 0), HuizeneterMod.SUIS.get(), 7F, 0.6F);
        }
        if (slachtoffer != null && t < 82) {
            slachtoffer.setYHeadRot(Hulp.hoek(slachtoffer.position(), p.position()));
            slachtoffer.setXRot(t > 20 ? -50 : 0);
            if (t % 14 == 0) {
                Hulp.klank(l, slachtoffer.position(), SoundEvents.VILLAGER_HURT, 2F, 1.3F);
                l.broadcastEntityEvent(slachtoffer, (byte) 42);
            }
        }
        if (t <= 64 && arm != null) {
            double f = Math.pow(1 - t / 64.0, 1.7);
            arm.setPos(m.x, top + 95 * f, m.z);
            if (t % 6 == 0) l.sendParticles(ParticleTypes.CLOUD, true, true, m.x, top + 95 * f + 6, m.z, 30, 5, 2, 5, 0.05);
        }
        if (t == 66) {
            arm.greep(1F);
            Hulp.klank(l, m.add(0, g, 0), HuizeneterMod.INSLAG.get(), 4F, 1.1F);
            iedereenBang(p, 500);
        }
        if (t == 74) Hulp.klank(l, m.add(0, g, 0), HuizeneterMod.LOSRUKKEN.get(), 6F, 0.85F);
        if (t > 66 && t < 110 && t % 2 == 0) for (int i = 0; i < 4; i++)
            Hulp.blokjes(l, i % 2 == 0 ? "dirt" : "cobblestone", new Vec3(h[0] + l.getRandom().nextDouble() * (h[3] - h[0] + 1), g + 1, h[2] + l.getRandom().nextDouble() * (h[5] - h[2] + 1)), 12, 1.2, 0.2);
        if (t == 80) {
            gepakt = pakHuis(l, h, g, plek);
            drager = Drager.maak(l, new Vec3(m.x, g + 1, m.z), gepakt, 15);
            stijg = 0;
        }
        if (t == 83) {
            for (BlockPos b : gepakt.keySet()) l.setBlock(b, Blokken.LUCHT, Blokken.STIL);
            Route.krater(l, h, g, new Random(5));
        }
        if (drager == null || arm == null) return;
        if (t > 88) {
            stijg = t < 140 ? 0.035 + 0.02 * Math.sin(t * 0.5) : Math.min(1.1, stijg + 0.009);
            double y = drager.getY() + stijg, weg = Math.max(0, y - g - 34) * 0.012;
            drager.setPos(drager.getX() + Route.d.getStepX() * weg, y, drager.getZ() + Route.d.getStepZ() * weg);
            arm.setPos(drager.getX(), y + top - g - 1, drager.getZ());
            if (t % 20 == 9) {
                float hel = 0.035F + Math.min(0.06F, (t - 88) * 0.0004F);
                drager.hel(new Quaternionf().rotateZ((t / 20 % 2 == 0 ? hel : -hel)).rotateX(t / 40 % 2 == 0 ? hel * 0.6F : -hel * 0.6F), 20);
            }
            if (t % 2 == 0) {
                Hulp.blokjes(l, "dirt", drager.position().add(0, -2, 0), 16, 3.5, 0.02);
                if (t % 6 == 0) Hulp.blokjes(l, "cobblestone", drager.position().add(0, -2, 0), 8, 3.5, 0.02);
            }
            if (slachtoffer != null) { // rent rondjes op zijn stukje gras
                double k = t * 0.55;
                Vec3 q = drager.position().add(plek.x - m.x, 0, plek.z - m.z).add(Math.cos(k) * 0.7, t % 12 < 4 ? 0.35 : 0, Math.sin(k) * 0.7);
                slachtoffer.setPos(q);
                float yaw = (float) Math.toDegrees(k);
                slachtoffer.setYRot(yaw);
                slachtoffer.setYBodyRot(yaw);
                slachtoffer.setYHeadRot(yaw + (t % 8 < 4 ? 50 : -50));
                slachtoffer.setXRot(20);
                if (t % 9 == 0) Hulp.klank(l, q, t % 27 == 0 ? SoundEvents.VILLAGER_DEATH : SoundEvents.VILLAGER_HURT, 4F, 1.2F + l.getRandom().nextFloat() * 0.3F);
                if (t % 12 == 0) l.broadcastEntityEvent(slachtoffer, (byte) 42);
            }
            if (drager.getY() > g + 125 || t > 420) {
                Hulp.klank(l, p.position().add(0, 40, 0), HuizeneterMod.GIL_VER.get(), 3F, 1F);
                drager.weg();
                arm.discard();
                slachtoffer.discard();
                drager = null;
                arm = null;
                slachtoffer = null;
                Route.huizen.remove(h);
                Route.PUNT.put("krater", new Vec3(m.x, g + 1, m.z));
                naar(SPOOR);
            }
        }
    }

    /** Alle blokken van het huis plus een kluit aarde eronder, met een stukje gras aan de voorkant. */
    private static Map<BlockPos, BlockState> pakHuis(ServerLevel l, int[] h, int g, Vec3 stoep) {
        Map<BlockPos, BlockState> uit = new HashMap<>();
        double mx = (h[0] + h[3]) / 2.0, mz = (h[2] + h[5]) / 2.0, rx = (h[3] - h[0]) / 2.0 + 1.8, rz = (h[5] - h[2]) / 2.0 + 1.8;
        for (int x = h[0] - 5; x <= h[3] + 5; x++) for (int z = h[2] - 5; z <= h[5] + 5; z++) {
            boolean in = x >= h[0] && x <= h[3] && z >= h[2] && z <= h[5];
            double e = Math.max(Math.abs(x - mx) / rx, Math.abs(z - mz) / rz), s = Math.hypot(x + 0.5 - stoep.x, z + 0.5 - stoep.z);
            if (e > 1.02 && s > 2.3) continue;
            int top = in ? h[4] + 2 : g + 1, diep = (int) Math.round(Math.max(3.4 * (1 - e * e * 0.8), s < 2.3 ? 1 : 0.6));
            for (int y = g - diep; y <= top; y++) {
                BlockPos b = new BlockPos(x, y, z);
                BlockState q = l.getBlockState(b);
                if (q.isAir() || !q.getFluidState().isEmpty()) continue;
                uit.put(b, y < g && q.isSolidRender() ? Blocks.DIRT.defaultBlockState() : q);
            }
        }
        return uit;
    }

    private static void eersteHuis(ServerLevel l) {
        gedaan.add("huis1");
        Map<BlockPos, BlockState> k = null;
        if (gepakt != null) {
            k = new HashMap<>(gepakt);
            int y = k.entrySet().stream().filter(e -> e.getValue().is(Blocks.DIRT)).mapToInt(e -> e.getKey().getY()).max().orElse(-999);
            k.entrySet().removeIf(e -> e.getKey().getY() <= y && Blokken.natuur(e.getValue()) || e.getValue().is(Blocks.GRASS_BLOCK) || e.getValue().is(Blocks.SHORT_GRASS));
        }
        Route.eersteHuis(l, k);
        Vec3 van = Route.PUNT.getOrDefault("krater", Route.opGrond(l, 5, 0)), naar = Route.PUNT.get("dode");
        Route.spoor(l, van.x, van.z, naar.x, naar.z, 0.9, new Random(3));
        gepakt = null;
        opslaan(l.getServer());
    }

    // ---------------- het spoor volgen ----------------
    private static void spoor(ServerLevel l, ServerPlayer p) {
        Vec3 h = Route.PUNT.get("h1");
        if (t == 70 && !gedaan.contains("huis1")) {
            Hulp.klank(l, h, HuizeneterMod.INSLAG.get(), 9F, 0.7F);
            Hulp.klank(l, p.position().add(Route.d.getStepX() * 20, 0, Route.d.getStepZ() * 20), HuizeneterMod.INSLAG.get(), 3F, 0.6F);
        }
        if (t == 74 && !gedaan.contains("huis1")) {
            eersteHuis(l);
            l.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, h.x, h.y + 3, h.z, 60, 4, 2, 4, 0.02);
        }
        if (!gedaan.contains("huis1")) return;
        if (t % 6 == 0) { // dwarrelend puin wijst de weg
            Vec3 van = Route.PUNT.getOrDefault("krater", Route.opGrond(l, 5, 0)), naar = Route.PUNT.get("dode"), u = naar.subtract(van);
            double len = u.length(), nu = Math.clamp(p.position().subtract(van).dot(u) / len, 0, len);
            for (int i = 0; i < 5; i++) {
                Vec3 q = van.add(u.scale(Math.min(1, (nu + 3 + l.getRandom().nextDouble() * 34) / len)));
                q = new Vec3(q.x + l.getRandom().nextGaussian() * 2, Blokken.grond(l, (int) q.x, (int) q.z) + 3 + l.getRandom().nextDouble() * 5, q.z + l.getRandom().nextGaussian() * 2);
                Hulp.blokjes(l, new String[] {"dirt", "dirt", "glass", "stone", "oak_planks"}[l.getRandom().nextInt(5)], q, 6, 0.4, 0.01);
            }
        }
        if (t % 500 == 250) Hulp.klank(l, h, HuizeneterMod.GIL_VER.get(), 3F, 0.8F);
        h = Route.PUNT.get("h1");
        if (p.position().distanceTo(h) < 34 && eens("ziet1")) Hulp.klank(l, h, HuizeneterMod.DREUN.get(), 2F, 1F);
        if (Math.abs(p.getX() - h.x) < 3.2 && Math.abs(p.getZ() - h.z) < 3.2 && Math.abs(p.getY() - h.y) < 3) {
            Hulp.klank(l, p.position(), HuizeneterMod.ADEM.get(), 1F, 0.7F);
            Route.veldBegin(l);
            naar(BINNEN);
        } else if (Route.a(p.position()) > Route.a0 + 66) {
            Route.veldBegin(l);
            naar(BINNEN);
        }
    }

    private static void binnen(ServerLevel l, ServerPlayer p) {
        if (!gedaan.contains("veld")) {
            if (Route.veldNr == 0 && t > 1) Route.veldBegin(l); // herladen
            Route.veldStap(l);
            if (Route.veldKlaar()) gedaan.add("veld");
        }
        if (t == 50) Hulp.klank(l, p.position(), HuizeneterMod.HART.get(), 1F, 1F);
        Vec3 h = Route.PUNT.get("h1");
        boolean buiten = p.position().multiply(1, 0, 1).distanceTo(h.multiply(1, 0, 1)) > 6.5 || !Hulp.dak(l, p.blockPosition());
        if (gedaan.contains("veld") && t > 50 && buiten) {
            Hulp.klank(l, p.position(), HuizeneterMod.DREUN.get(), 3F, 0.7F);
            schrik = 300;
            naar(VELD);
        }
    }

    // ---------------- huizenveld ----------------
    private static void veld(ServerLevel l, ServerPlayer p) {
        double a = Route.a(p.position());
        if (--schrik <= 0) {
            schrik = 220 + l.getRandom().nextInt(200);
            Vec3 bij = p.position().add(Vec3.directionFromRotation(0, p.getYRot() + 100 + l.getRandom().nextInt(160)).scale(9));
            switch (l.getRandom().nextInt(5)) {
                case 0 -> Hulp.klank(l, bij, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1.5F, 0.5F);
                case 1 -> Hulp.klank(l, bij, SoundEvents.VILLAGER_AMBIENT, 1F, 0.5F);
                case 2 -> {
                    Hulp.klank(l, Route.PUNT.get("mond"), HuizeneterMod.STAP.get(), 7F, 0.7F);
                    trillen(l, p);
                }
                case 3 -> Hulp.klank(l, bij, SoundEvents.WOODEN_DOOR_OPEN, 1.5F, 0.6F);
                default -> Hulp.klank(l, Route.PUNT.get("mond"), HuizeneterMod.ADEM.get(), 7F, 0.6F);
            }
        }
        if (a > Route.mond - 60 && eens("licht")) Route.lichtAan(l);
        if (a > Route.mond - 34 && eens("grotadem")) {
            Hulp.klank(l, Route.PUNT.get("mond"), HuizeneterMod.ADEM.get(), 6F, 0.55F);
            Vec3 m = Route.PUNT.get("mond");
            for (int i = 0; i < 40; i++) l.sendParticles(ParticleTypes.CLOUD, true, true, m.x, m.y + 5, m.z, 0, -Route.d.getStepX(), 0.05, -Route.d.getStepZ(), 0.7 + i * 0.02);
        }
        if (a > Route.mond + 7 && Math.abs(Route.b(p.position())) < 22) {
            schrik = 120;
            naar(GROT);
        }
    }

    // ---------------- grot ----------------
    private static void eterNeer(ServerLevel l) {
        if (eter != null && !eter.isRemoved()) return;
        Vec3 z = Route.PUNT.get("zaal");
        eter = Eter.maak(l, z, Route.d.toYRot() + 62, Eter.EET); // half met zijn rug naar je toe
        Huis h = Huis.soorten(l).get((int) Math.floorMod(l.getSeed(), 9)).hap(1, new Random(1));
        Map<BlockPos, BlockState> w = new HashMap<>();
        Vec3 v = eter.voor(8).add(0, 8.5, 0);
        BlockPos b = BlockPos.containing(v);
        for (var e : h.b.entrySet()) w.put(e.getKey().offset(b.getX() - h.w / 2, b.getY(), b.getZ() - h.d / 2), e.getValue());
        drager = Drager.maak(l, v, w, 10);
        straks(4, () -> { if (drager != null) drager.hel(new Quaternionf().rotateX(0.35F).rotateZ(0.2F), 5); });
    }

    private static void eet(ServerLevel l, int tempo) {
        if (eter == null) return;
        if (t % 64 == 0) Hulp.klank(l, eter.position().add(0, 9, 0), HuizeneterMod.KAUWEN.get(), 5F, 0.8F);
        if (t % tempo == 0 && drager != null) drager.eet(l, 2);
    }

    private static void grot(ServerLevel l, ServerPlayer p) {
        double s = Route.a(p.position()) - Route.mond;
        if (t % 300 == 20) Hulp.klank(l, p.position(), HuizeneterMod.DREUN.get(), 0.9F, 0.9F);
        if (eens("licht2")) Route.lichtAan(l);
        if (s > 12 && eens("g1")) {
            Hulp.klank(l, Route.inGrot(60, 0), HuizeneterMod.ADEM.get(), 5F, 0.6F);
            for (int i = 0; i < 20; i++) {
                Vec3 q = Route.inGrot(s + 8, 0).add(l.getRandom().nextGaussian() * 4, 3 + l.getRandom().nextDouble() * 4, l.getRandom().nextGaussian() * 4);
                l.sendParticles(ParticleTypes.CLOUD, q.x, q.y, q.z, 0, -Route.d.getStepX(), 0, -Route.d.getStepZ(), 0.6);
            }
        }
        // een levende villager, tot er iets uit het plafond komt
        if (s > 14 && !gedaan.contains("g2") && slachtoffer == null) {
            Vec3 q = Route.inGrot(41, 1);
            slachtoffer = EntityType.VILLAGER.create(l, EntitySpawnReason.EVENT);
            slachtoffer.snapTo(q.x, q.y, q.z, Route.d.toYRot(), 0); // rug naar je toe
            slachtoffer.setYBodyRot(Route.d.toYRot());
            slachtoffer.setYHeadRot(Route.d.toYRot());
            slachtoffer.setNoAi(true);
            slachtoffer.setInvulnerable(true);
            l.addFreshEntity(slachtoffer);
        }
        if (slachtoffer != null && arm == null && p.distanceTo(slachtoffer) < 13 && eens("g2")) {
            slachtoffer.setYHeadRot(Hulp.hoek(slachtoffer.position(), p.position()));
            Hulp.klank(l, slachtoffer.position(), SoundEvents.VILLAGER_NO, 1.5F, 0.7F);
            plek = slachtoffer.position();
            stijg = 0;
            arm = Arm.maak(l, plek.add(0, 24, 0), Route.d.toYRot(), 3.2F);
        }
        if (slachtoffer != null && arm != null) {
            stijg++;
            if (stijg < 26) slachtoffer.setXRot(stijg > 14 ? -60 : 0);
            if (stijg >= 26 && stijg <= 32) arm.setPos(plek.x, plek.y + 2.2 + 21.8 * (1 - (stijg - 26) / 6), plek.z);
            if (stijg == 30) arm.greep(1F);
            if (stijg == 33) {
                Hulp.klank(l, plek, HuizeneterMod.NEK.get(), 2F, 1.1F);
                Hulp.klank(l, plek, SoundEvents.VILLAGER_HURT, 2F, 1.3F);
            }
            if (stijg > 38) {
                Vec3 q = arm.position().add(0, 1.5, 0);
                arm.setPos(q);
                slachtoffer.setPos(q.add(0, -2.2, 0));
            }
            if (stijg == 42) Hulp.klank(l, plek.add(0, 10, 0), HuizeneterMod.GIL_VER.get(), 2.5F, 1.1F);
            if (stijg > 56) {
                slachtoffer.discard();
                arm.discard();
                slachtoffer = null;
                arm = null;
                Hulp.klank(l, plek.add(0, 14, 0), HuizeneterMod.KAUWEN.get(), 3F, 1.1F);
                Hulp.blokjes(l, "redstone_block", plek.add(0, 12, 0), 90, 1, 0.1);
            }
        }
        if (s > 47 && eens("g3")) { // een huis valt achter je neer
            Huis h = Huis.soorten(l).get(20).hap(1, new Random(8)).kantel(Huis.stand(1, 2));
            Vec3 q = Route.inGrot(s - 17, 0);
            Map<BlockPos, BlockState> w = new HashMap<>();
            BlockPos b = BlockPos.containing(q);
            for (var e : h.b.entrySet()) w.put(e.getKey().offset(b.getX() - h.w / 2, b.getY(), b.getZ() - h.d / 2), e.getValue());
            Drager val = Drager.maak(l, q.add(0, 13, 0), schuif(w, 13), 10);
            Hulp.klank(l, q.add(0, 14, 0), HuizeneterMod.LOSRUKKEN.get(), 3F, 1F);
            for (int i = 1; i <= 16; i++) {
                final int n = i;
                straks(12 + i, () -> val.setPos(q.x, q.y + 13 * (1 - n * n / 256.0), q.z));
            }
            straks(29, () -> {
                val.weg();
                for (var e : w.entrySet()) if (l.getBlockState(e.getKey()).canBeReplaced()) l.setBlock(e.getKey(), e.getValue(), Blokken.STIL);
                Blokken.aansluiten(l, new ArrayList<>(w.keySet()));
                Hulp.klank(l, q, HuizeneterMod.INSLAG.get(), 5F, 1F);
                Hulp.blokjes(l, "oak_planks", q.add(0, 2, 0), 120, 4, 0.3);
            });
        }
        if (s > 44) {
            eterNeer(l);
            eet(l, 16);
        }
        if (s > 57 && eens("g4")) {
            Hulp.effect(p, MobEffects.DARKNESS, 60, 0);
            for (int i = 0; i < 6; i++) straks(i * 22, () -> Hulp.klank(l, p.position(), HuizeneterMod.HART.get(), 1.4F, 1F));
            Hulp.klank(l, p.position().add(Vec3.directionFromRotation(0, p.getYRot() + 180).scale(4)), HuizeneterMod.ADEM.get(), 1.4F, 1F);
        }
        if (--schrik <= 0) {
            schrik = 150 + l.getRandom().nextInt(150);
            Vec3 achter = p.position().add(Vec3.directionFromRotation(0, p.getYRot() + 180).scale(7));
            switch (l.getRandom().nextInt(4)) {
                case 0 -> Hulp.klank(l, achter, SoundEvents.WOODEN_DOOR_CLOSE, 1.5F, 0.6F);
                case 1 -> Hulp.blokjes(l, "gravel", p.position().add(0, 9, 0), 60, 2, 0.05);
                case 2 -> Hulp.klank(l, achter, SoundEvents.VILLAGER_AMBIENT, 1F, 0.5F);
                default -> Hulp.klank(l, achter, SoundEvents.GRAVEL_STEP, 2F, 0.5F);
            }
        }
        if (s > 79) naar(EETZAAL);
    }

    private static Map<BlockPos, BlockState> schuif(Map<BlockPos, BlockState> w, int y) {
        Map<BlockPos, BlockState> m = new HashMap<>();
        w.forEach((k, v) -> m.put(k.above(y), v));
        return m;
    }

    private static void eetzaal(ServerLevel l, ServerPlayer p) {
        eterNeer(l);
        eet(l, 16);
        double ver = p.position().distanceTo(eter.position());
        if (t > 30 && ver < 23 || t > 20 * 75) zieMij(l, p);
    }

    /** Zijn kop klapt naar je toe. */
    private static void zieMij(ServerLevel l, ServerPlayer p) {
        eterNeer(l);
        eter.houding(Eter.KIJKT);
        eter.kop(Hulp.hoek(eter.position(), p.position()) - eter.getYRot());
        Hulp.klank(l, eter.position().add(0, 12, 0), HuizeneterMod.NEK.get(), 7F, 0.8F);
        naar(GEZIEN);
    }

    private static void gezien(ServerLevel l, ServerPlayer p) {
        if (eter == null) {
            naar(ACHTERNA);
            return;
        }
        if (t < 100) {
            eter.kop(Hulp.hoek(eter.position(), p.position()) - eter.getYRot());
            if (t == 30 || t == 58 || t == 82) Hulp.klank(l, p.position(), HuizeneterMod.HART.get(), 1.6F, 1F);
            if (t == 50) Hulp.klank(l, eter.position().add(0, 12, 0), HuizeneterMod.ADEM.get(), 3F, 0.6F);
            return;
        }
        if (t == 100) { // precies 5 seconden
            eter.houding(Eter.RENT);
            eter.kop(0);
            Hulp.klank(l, eter.position().add(0, 12, 0), HuizeneterMod.BRUL.get(), 5F, 1F);
            List<Vec3> r = new ArrayList<>(Route.vlucht());
            Vec3 e = Route.PUNT.get("uitgang");
            for (int i = 1; i < 9; i++) r.add(Route.opGrond(l, Route.mond + 158 + i * 12, 30 - i * 2));
            eter.loop(1.5, false, r);
            if (drager != null) {
                Drager v = drager;
                drager = null;
                for (int i = 1; i <= 8; i++) {
                    final int n = i;
                    straks(i, () -> v.setPos(v.getX(), v.getY() - n * 0.18, v.getZ()));
                }
                straks(9, () -> {
                    Hulp.klank(l, v.position(), HuizeneterMod.INSLAG.get(), 4F, 1.2F);
                    Hulp.blokjes(l, "oak_planks", v.position(), 150, 4, 0.3);
                    while (v.eet(l, 40)) { }
                    v.weg();
                });
            }
        }
        if (eter.route.isEmpty() || t > 260) {
            eter.discard();
            eter = null;
            naar(ACHTERNA);
        } else if (t == 125) iets(l, p);
    }

    private static void iets(ServerLevel l, ServerPlayer p) { Hulp.blokjes(l, "stone", p.position().add(0, 10, 0), 90, 5, 0.05); }

    private static void achterna(ServerLevel l, ServerPlayer p) {
        if (t % 50 == 0) {
            Vec3 e = Route.PUNT.get("uitgang");
            Hulp.klank(l, e, HuizeneterMod.STAP.get(), 6F, 0.8F);
            for (Vec3 v : Route.vlucht()) if (v.distanceTo(p.position()) < 40) Hulp.blokjes(l, "netherrack", v.add(0, 0.5, 0), 10, 2, 0.05);
        }
        if (Route.a(p.position()) > Route.mond + 150) {
            Hulp.klank(l, p.position(), HuizeneterMod.DREUN.get(), 2F, 0.6F);
            stalk = 20 * 14;
            naar(NETHER);
        }
    }

    // ---------------- nethergebied: hij kijkt ----------------
    static boolean stalkNu(ServerLevel l, ServerPlayer p) {
        Random r = new Random();
        for (int i = 0; i < 40; i++) {
            double hk = p.getYRot() + (r.nextDouble() - 0.5) * (i < 25 ? 80 : 200), ver = 50 + r.nextInt(18);
            Vec3 k = Vec3.directionFromRotation(0, (float) hk), q = p.position().add(k.scale(ver));
            double a = Route.a(q) - Route.mond - 156;
            if (a < 22 || !Hulp.geladen(l, BlockPos.containing(q))) continue; // niet in de berg
            int y = Blokken.grond(l, (int) Math.floor(q.x), (int) Math.floor(q.z)) + 1;
            if (Math.abs(y - p.getY()) > 16) continue;
            Vec3 kop = new Vec3(q.x, y + 19, q.z);
            if (!Hulp.vrijZicht(p, kop) || !Hulp.vrijZicht(p, new Vec3(q.x, y + 11, q.z))) continue;
            eter = Eter.maak(l, new Vec3(q.x, y, q.z), Hulp.hoek(q, p.position()), Eter.STAART);
            gekeken = 0;
            veldTimer = 0;
            return true;
        }
        return false;
    }

    private static void stalken(ServerLevel l, ServerPlayer p) {
        if (eter == null) {
            if (--stalk <= 0) stalk = stalkNu(l, p) ? 0 : 20;
            return;
        }
        veldTimer++;
        double ver = eter.position().distanceTo(p.position());
        if (gekeken == 0) {
            eter.draai(Hulp.hoek(eter.position(), p.position()));
            if (Hulp.kijktNaar(p, eter.position().add(0, 14, 0), 0.9) && ver < 90) {
                if (++hulpKijk > 12) {
                    gekeken = 1;
                    hulpKijk = 0;
                    Hulp.klank(l, p.position().add(eter.position().subtract(p.position()).normalize().scale(12)), HuizeneterMod.ADEM.get(), 1.6F, 0.6F);
                }
            } else hulpKijk = 0;
            if (veldTimer > 20 * 16) wegEter(l);
            return;
        }
        gekeken++;
        Vec3 weg = eter.position().subtract(p.position()).multiply(1, 0, 1).normalize(); // achteruit de mist in, hij blijft kijken
        eter.draai(Hulp.hoek(eter.position(), p.position()));
        double v = Math.min(0.42, 0.1 + gekeken * 0.004);
        Vec3 q = eter.position().add(weg.scale(v));
        if (Hulp.geladen(l, BlockPos.containing(q))) {
            double g = Blokken.grond(l, (int) Math.floor(q.x), (int) Math.floor(q.z)) + 1;
            eter.setPos(q.x, eter.getY() + Math.clamp(g - eter.getY(), -0.3, 0.3), q.z);
        }
        if (gekeken % 4 == 0) l.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, q.x, eter.getY() + 8, q.z, 10, 5, 7, 5, 0.01);
        if (gekeken % 40 == 0) Hulp.klank(l, eter.position(), HuizeneterMod.STAP.get(), 3F, 0.7F);
        if (ver > 100 || gekeken > 200) wegEter(l);
    }
    private static int hulpKijk;

    private static void wegEter(ServerLevel l) {
        if (eter != null) eter.discard();
        eter = null;
        stalk = 20 * (fase == BOUWEN ? 50 : 20) + l.getRandom().nextInt(300);
    }

    private static void nether(ServerLevel l, ServerPlayer p) {
        stalken(l, p);
        if (t % 360 == 200) Hulp.klank(l, p.position(), HuizeneterMod.DREUN.get(), 1F, 0.8F);
        Vec3 k = Route.PUNT.get("kist");
        if (fase == NETHER) {
            if (p.position().distanceTo(k) < 5.5) {
                Hulp.klank(l, p.position(), HuizeneterMod.HART.get(), 1F, 1F);
                naar(BOUWEN);
            }
        } else if (t % 1200 == 600) Hulp.klank(l, k.add(Route.d.getStepX() * 70, 0, Route.d.getStepZ() * 70), HuizeneterMod.STAP.get(), 5F, 0.7F);
    }

    // ---------------- ik heb een huis voor je! ----------------
    static void geplaatst(BlockEvent.EntityPlaceEvent e) {
        if (fase < NETHER || fase > KOMT || !(e.getEntity() instanceof ServerPlayer)) return;
        gebouwd.add(e.getPos().immutable());
        if (wereld == null) return;
        BlockPos b = e.getPos();
        for (BlockPos q : BlockPos.betweenClosed(b.offset(-7, -3, -7), b.offset(7, 5, 7))) if (wereld.getBlockState(q).is(BlockTags.FIRE)) wereld.setBlock(q, Blokken.LUCHT, Blokken.STIL); // je huis brandt niet af
    }

    private static List<BlockPos> huisVan(ServerPlayer p) {
        List<BlockPos> uit = new ArrayList<>();
        for (BlockPos b : gebouwd) if (b.distSqr(p.blockPosition()) < 14 * 14 && !wereld.getBlockState(b).isAir()) uit.add(b);
        return uit;
    }

    static void gezegd(ServerPlayer p, String tekst) {
        String s = tekst.toLowerCase().replaceAll("[^a-z ]", "").replaceAll(" +", " ").trim();
        if (!s.contains("huis voor je") && !s.contains("huis voor jou")) return;
        p.level().getServer().execute(() -> {
            if (fase == KOMT || fase == TILT || fase == JAAGT || !p.getUUID().equals(wie)) return;
            if (fase != BOUWEN) {
                if (fase == NETHER) p.sendSystemMessage(Component.literal("<???> waar dan"));
                return;
            }
            if (huisVan(p).size() < 20) p.sendSystemMessage(Component.literal("<???> dat is geen huis"));
            else if (!Hulp.dak(wereld, p.blockPosition())) p.sendSystemMessage(Component.literal("<???> jij staat buiten"));
            else aanbod(wereld, p);
        });
    }

    private static void aanbod(ServerLevel l, ServerPlayer p) {
        wegEter(l);
        doel = null;
        plek = p.position();
        gedood = false;
        naar(KOMT);
    }

    private static void komt(ServerLevel l, ServerPlayer p) {
        if (t % 40 == 20 && t < 200) {
            Hulp.klank(l, p.position(), HuizeneterMod.HART.get(), 1F + t / 200F, 1F);
            if (t > 90) {
                Hulp.klank(l, plek.add(Route.d.getStepX() * 90, 0, Route.d.getStepZ() * 90), HuizeneterMod.STAP.get(), 7F, 0.8F);
                trillen(l, p);
            }
        }
        if (t < 200) return;
        List<BlockPos> h = huisVan(p);
        if (t == 200) { // na 10 seconden
            if (h.size() < 20) { // geen huis? dan komt hij voor jou
                spawnVer(l, p.position());
                naar(JAAGT);
                return;
            }
            double x = h.stream().mapToInt(BlockPos::getX).average().orElse(0) + 0.5, z = h.stream().mapToInt(BlockPos::getZ).average().orElse(0) + 0.5;
            int y = h.stream().mapToInt(BlockPos::getY).min().orElse(0);
            doel = new Vec3(x, y, z);
            spawnVer(l, doel);
            Vec3 k = doel.subtract(eter.position()).multiply(1, 0, 1).normalize();
            eter.houding(Eter.RENT);
            eter.loop(1.25, true, List.of(doel.subtract(k.scale(11))));
            Hulp.klank(l, eter.position().add(0, 15, 0), HuizeneterMod.BRUL.get(), 9F, 0.9F);
        }
        if (eter == null || doel == null) { // herladen
            t = 199;
            return;
        }
        if (!eter.route.isEmpty() && t < 420) return;
        if (eter.houding() != Eter.GRIJPT) {
            eter.route.clear();
            eter.draai(Hulp.hoek(eter.position(), doel));
            eter.houding(Eter.GRIJPT);
            eter.stamp(l, 6F);
            t = 1000;
        }
        if (t == 1016) Hulp.klank(l, doel, HuizeneterMod.LOSRUKKEN.get(), 6F, 0.8F);
        if (t == 1020) {
            gepakt = new HashMap<>();
            double ver = 3;
            for (BlockPos b : h) {
                ver = Math.max(ver, Math.max(Math.abs(b.getX() + 0.5 - doel.x), Math.abs(b.getZ() + 0.5 - doel.z)));
                gepakt.put(b, l.getBlockState(b));
            }
            half = Math.min(9, ver + 2);
            int vy = (int) doel.y;
            // een vloer is vaak in de grond gelegd: dan is de onderkant de grond zelf
            int laag = gepakt.keySet().stream().filter(b -> b.getY() == vy).count() > 8 && p.getY() > vy + 0.9 ? vy : vy - 1;
            for (int x = (int) Math.floor(doel.x - half); x <= doel.x + half; x++) for (int z = (int) Math.floor(doel.z - half); z <= doel.z + half; z++) {
                double e = Math.max(Math.abs(x + 0.5 - doel.x), Math.abs(z + 0.5 - doel.z)) / half;
                if (e > 1) continue;
                for (int y = laag - (int) Math.round(3 * (1 - e * e)) - 1; y <= laag + 7; y++) {
                    BlockPos b = new BlockPos(x, y, z);
                    BlockState s = l.getBlockState(b);
                    if (!s.isAir() && s.getFluidState().isEmpty()) gepakt.putIfAbsent(b, s);
                }
            }
            doel = new Vec3(doel.x, laag + 1, doel.z);
            drager = Drager.maak(l, doel, gepakt, 12);
            drager.vloer((float) half);
        }
        if (t == 1023) {
            for (BlockPos b : gepakt.keySet()) l.setBlock(b, Blokken.LUCHT, Blokken.STIL);
            naar(TILT);
        }
    }

    private static void spawnVer(ServerLevel l, Vec3 bij) {
        for (int ver = 95; ver >= 35; ver -= 10) for (int hk : new int[] {0, 30, -30, 60, -60}) {
            Vec3 q = bij.add(Vec3.directionFromRotation(0, Route.d.toYRot() + hk).scale(ver));
            if (!Hulp.geladen(l, BlockPos.containing(q)) || Math.abs(Blokken.grond(l, (int) Math.floor(q.x), (int) Math.floor(q.z)) - bij.y) > 14 && ver > 40) continue;
            eter = Eter.maak(l, new Vec3(q.x, Blokken.grond(l, (int) Math.floor(q.x), (int) Math.floor(q.z)) + 1, q.z), Hulp.hoek(q, bij), Eter.RENT);
            return;
        }
        eter = Eter.maak(l, bij.add(40, 0, 0), 90, Eter.RENT);
    }

    static boolean opHuis(ServerPlayer p) {
        return drager != null && Math.abs(p.getX() - drager.getX()) < half + 0.8 && Math.abs(p.getZ() - drager.getZ()) < half + 0.8 && p.getY() > drager.getY() - 1.6;
    }

    private static void tilt(ServerLevel l, ServerPlayer p) {
        if (drager == null || eter == null) {
            naar(JAAGT);
            return;
        }
        p.resetFallDistance();
        final int omhoog = 90, wacht = 150;
        if (t <= omhoog) { // tijd om te springen
            double f = t / (double) omhoog, y = doel.y + 13 * f * f * (3 - 2 * f);
            Vec3 mond = eter.voor(9);
            drager.setPos(doel.x + (mond.x - doel.x) * f * 0.6, y, doel.z + (mond.z - doel.z) * f * 0.6);
            if (t == 6) eter.houding(Eter.HOUDT);
            if (t % 3 == 0) Hulp.blokjes(l, "netherrack", drager.position().add(0, -2, 0), 14, half * 0.6, 0.02);
        }
        if (t == wacht - 40) Hulp.klank(l, eter.position().add(0, 17, 0), HuizeneterMod.ADEM.get(), 5F, 0.6F);
        if (t == wacht) {
            eter.houding(Eter.HAPT);
            Hulp.klank(l, eter.position().add(0, 17, 0), HuizeneterMod.BRUL.get(), 6F, 1F);
        }
        if (t == wacht + 14 && opHuis(p)) { // je zat er nog in
            Hulp.klank(l, p.position(), HuizeneterMod.KAUWEN.get(), 4F, 0.8F);
            dood(l, p, "gegeten");
        }
        if (t > wacht) {
            if (t % 50 == 15) Hulp.klank(l, eter.position().add(0, 16, 0), HuizeneterMod.KAUWEN.get(), 6F, 0.85F);
            if (t == wacht + 16) drager.vloer(0);
            if (t % 3 == 0 && !drager.eet(l, Math.max(3, gepakt == null ? 6 : gepakt.size() / 55)) || t > wacht + 230) {
                drager.weg();
                drager = null;
                if (gedood) naar(EINDE);
                else {
                    eter.houding(Eter.STIL);
                    naar(JAAGT);
                }
            }
        }
    }

    private static void dood(ServerLevel l, ServerPlayer p, String hoe) {
        if (!p.isCreative() && !p.isSpectator()) p.hurtServer(l, Hulp.schade(l, hoe), 10000F);
        gedood = true;
        LogUtils.getLogger().info("huizeneter: speler {} leeft nog: {}", hoe, p.isAlive());
    }

    private static int trap;

    private static void jaagt(ServerLevel l, ServerPlayer p) {
        if (eter == null || eter.isRemoved()) spawnVer(l, p.position());
        if (t == 1) trap = 0;
        if (t < 24) { // kijkt eerst even naar je
            eter.draai(Hulp.hoek(eter.position(), p.position()));
            if (t == 8) Hulp.klank(l, eter.position().add(0, 17, 0), HuizeneterMod.BRUL.get(), 7F, 1.1F);
            return;
        }
        double ver = p.position().subtract(eter.position()).horizontalDistance();
        if (trap > 0) {
            trap++;
            if (trap == 10) {
                Vec3 k = p.position().subtract(eter.position()).multiply(1, 0, 1);
                if (k.length() > 1.5) eter.setPos(eter.position().add(k.scale(Math.min(1, 4 / k.length()))));
            }
            if (trap == 15) {
                eter.stamp(l, 9F);
                Hulp.klank(l, eter.position(), HuizeneterMod.INSLAG.get(), 5F, 0.8F);
                if (ver < 8) {
                    dood(l, p, "vertrapt");
                    naar(EINDE);
                }
            }
            if (trap > 24) trap = 0;
            return;
        }
        if (ver < 7) {
            trap = 1;
            eter.route.clear();
            eter.houding(Eter.TRAPT);
            return;
        }
        if (eter.houding() != Eter.RENT) eter.houding(Eter.RENT);
        eter.loop(Math.min(1.1, 0.4 + t * 0.0012), true, List.of(p.position())); // altijd sneller dan jij
    }

    private static void einde(MinecraftServer s, ServerLevel l, ServerPlayer p) {
        if (eter != null) {
            if (t == 20) eter.houding(Eter.STIL);
            if (t == 70) {
                Vec3 v = eter.position();
                eter.houding(Eter.LOOPT);
                eter.loop(0.5, true, List.of(v.add(Route.d.getStepX() * 110, 0, Route.d.getStepZ() * 110)));
            }
        }
        if (t < 200) return;
        scene();
        LogUtils.getLogger().info("huizeneter: einde op minuut {}", String.format("%.1f", minuut()));
        fase = KLAAR;
        opslaan(s);
        Proef.einde();
    }

    /** voor /huizeneter verder en voor de test */
    static void verder(ServerLevel l, ServerPlayer p) {
        Vec3 naar = null;
        switch (fase) {
            case AANKOMST -> naar = Route.opGrond(l, 3, 3);
            case DORP -> naar(STAPPEN);
            case SPOOR -> {
                if (!gedaan.contains("huis1")) eersteHuis(l);
                naar = Route.PUNT.get("h1");
            }
            case BINNEN -> naar = Route.opGrond(l, Route.a0 + 62, 0);
            case VELD -> naar = Route.inGrot(9, 0);
            case GROT -> naar = Route.inGrot(80, 0);
            case EETZAAL -> zieMij(l, p);
            case ACHTERNA -> naar = Route.PUNT.get("uitgang");
            case NETHER -> naar = Route.PUNT.get("kist").add(2, 0, 2);
            case BOUWEN -> aanbod(l, p);
            default -> { }
        }
        if (naar != null) p.teleportTo(l, naar.x, naar.y, naar.z, Set.of(), Route.d.toYRot(), 0F, true);
    }

    // ---------------- opslaan ----------------
    private static Path bestand(MinecraftServer s) { return s.getWorldPath(LevelResource.ROOT).resolve("huizeneter.properties"); }

    static void opslaan(MinecraftServer s) {
        if (fase == UIT) return;
        Properties q = new Properties();
        q.setProperty("fase", "" + fase);
        q.setProperty("tijd", "" + tijd);
        q.setProperty("aangekomen", "" + aangekomen);
        if (wie != null) q.setProperty("wie", wie.toString());
        q.setProperty("gedaan", String.join(",", gedaan));
        q.setProperty("route", Route.o.getX() + "," + Route.o.getZ() + "," + Route.d.get2DDataValue() + "," + Route.a0 + "," + Route.mond + "," + Route.f0 + "," + Route.f1);
        q.setProperty("huizen", Route.huizen.stream().map(h -> Arrays.stream(h).mapToObj(String::valueOf).collect(Collectors.joining(","))).collect(Collectors.joining("/")));
        q.setProperty("gebouwd", gebouwd.stream().map(b -> "" + b.asLong()).collect(Collectors.joining(",")));
        Route.PUNT.forEach((k, v) -> q.setProperty("punt." + k, v.x + "," + v.y + "," + v.z));
        try (Writer w = Files.newBufferedWriter(bestand(s))) {
            q.store(w, "De Huizeneter");
        } catch (IOException e) {
            LogUtils.getLogger().warn("huizeneter: opslaan mislukt", e);
        }
    }

    private static boolean laden(MinecraftServer s) {
        if (!Files.exists(bestand(s))) return false;
        Properties q = new Properties();
        try (Reader r = Files.newBufferedReader(bestand(s))) {
            q.load(r);
            int f = Integer.parseInt(q.getProperty("fase"));
            tijd = Long.parseLong(q.getProperty("tijd"));
            aangekomen = Boolean.parseBoolean(q.getProperty("aangekomen"));
            if (q.containsKey("wie")) wie = UUID.fromString(q.getProperty("wie"));
            for (String g : q.getProperty("gedaan", "").split(",")) if (!g.isEmpty()) gedaan.add(g);
            int[] i = Arrays.stream(q.getProperty("route").split(",")).mapToInt(Integer::parseInt).toArray();
            Route.o = new BlockPos(i[0], 0, i[1]);
            Route.d = Direction.from2DDataValue(i[2]);
            Route.a0 = i[3];
            Route.mond = i[4];
            Route.f0 = i[5];
            Route.f1 = i[6];
            for (String h : q.getProperty("huizen", "").split("/")) if (!h.isEmpty()) Route.huizen.add(Arrays.stream(h.split(",")).mapToInt(Integer::parseInt).toArray());
            for (String b : q.getProperty("gebouwd", "").split(",")) if (!b.isEmpty()) gebouwd.add(BlockPos.of(Long.parseLong(b)));
            for (String k : q.stringPropertyNames()) if (k.startsWith("punt.")) {
                double[] v = Arrays.stream(q.getProperty(k).split(",")).mapToDouble(Double::parseDouble).toArray();
                Route.PUNT.put(k.substring(5), new Vec3(v[0], v[1], v[2]));
            }
            // midden in een scene gestopt? dan begint die scene opnieuw
            fase = switch (f) {
                case HAND -> STAPPEN;
                case GEZIEN -> EETZAAL;
                case TILT -> JAAGT;
                case EINDE -> KLAAR;
                default -> f;
            };
            Route.veldNr = 0;
            return true;
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("huizeneter: laden mislukt", e);
            leeg();
            return true;
        }
    }
}
