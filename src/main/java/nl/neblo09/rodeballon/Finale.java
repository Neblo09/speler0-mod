package nl.neblo09.rodeballon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Kaars, taart en ballon staan naast elkaar. */
final class Finale {
    private static final ResourceKey<DamageType> FEEST = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(BallonMod.MODID, "feest"));
    /** het liedje duurt ruim 17 seconden */
    static final int DONKER = 380, LICHT = 540, SCHEUR = 760, JACHT = 900;

    final BlockPos taart;
    private final Huis huis;
    int t;
    private final List<Villager> gasten = new ArrayList<>();
    private final Deque<BlockPos> vullen = new ArrayDeque<>();
    private final Deque<BlockPos> scheuren = new ArrayDeque<>();
    private final List<BlockPos> losseStukken = new ArrayList<>();
    BallonVillager jager;
    private int gevangen, dood;
    private Vec3 vorige = Vec3.ZERO;

    Finale(ServerLevel level, Huis huis, BlockPos taart) {
        this.taart = taart;
        this.huis = huis;
    }

    void tick(ServerLevel level, ServerPlayer p) {
        if (dood > 0) {
            naDood(level, p);
            return;
        }
        if (!p.isAlive()) {
            if (t < SCHEUR) return; // eerst weer opstaan
            dood = 1;
            return;
        }
        t++;
        if (level.getDayTime() % 24000 != 18000) level.setDayTime(level.getDayTime() - level.getDayTime() % 24000 + 18000);
        RandomSource r = level.getRandom();
        if (t < DONKER) liedje(level, p);
        else if (t == DONKER) donker(level, p);
        if (t > DONKER && t < LICHT) {
            for (int i = 0; i < 40 && !vullen.isEmpty(); i++) {
                BlockPos b = vullen.poll();
                if (b.distSqr(p.blockPosition()) > 6 && level.getBlockState(b).isAir()) Hulp.zet(level, b, BallonBlok.los());
            }
            if ((t - DONKER) % 30 == 5) Hulp.geluid(level, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, 2F, 0.8F);
        }
        if (t == LICHT) {
            p.removeEffect(MobEffects.BLINDNESS);
            p.removeEffect(MobEffects.DARKNESS);
            Hulp.effect(p, MobEffects.NIGHT_VISION, 20 * 200, 0);
            Hulp.geluid(level, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, 3F, 0.8F);
            Hulp.geluid(level, p.blockPosition(), BallonMod.GIECHEL.get(), 2F, 0.8F);
        }
        if (t == LICHT + 60) Hulp.fluister(p, "kijk. iedereen is gekomen.");
        if (t == SCHEUR - 60) Hulp.fluister(p, "maar jij gaat niet meer weg");
        if (t >= SCHEUR) scheur(level, p, r);
        if (t >= JACHT) jacht(level, p);
    }

    // ---------------- het liedje ----------------
    private void liedje(ServerLevel level, ServerPlayer p) {
        if (t == 1) {
            for (BlockPos b : BlockPos.betweenClosed(taart.offset(-2, -1, -2), taart.offset(2, 1, 2))) {
                BlockState s = level.getBlockState(b);
                if (s.getBlock() instanceof CandleBlock || s.getBlock() instanceof CandleCakeBlock) {
                    level.setBlockAndUpdate(b, s.setValue(BlockStateProperties.LIT, true));
                }
            }
            Hulp.geluid(level, taart, SoundEvents.FLINTANDSTEEL_USE, 1.5F, 0.7F);
            level.playSound(null, taart, BallonMod.LIEDJE.get(), SoundSource.RECORDS, 3.5F, 1F);
            // de hele village komt zingen
            List<Villager> l = level.getEntitiesOfClass(Villager.class, new AABB(taart).inflate(90, 40, 90));
            l.sort(Comparator.comparingDouble(v -> v.distanceToSqr(Vec3.atCenterOf(taart))));
            gasten.addAll(l.subList(0, Math.min(14, l.size())));
        }
        if (t == 30) {
            for (int i = 0; i < gasten.size(); i++) {
                double a = Math.PI * 2 * i / gasten.size();
                BlockPos at = Hulp.plek(level, taart.getX() + 0.5 + Math.cos(a) * 5, taart.getY(), taart.getZ() + 0.5 + Math.sin(a) * 5);
                Villager v = gasten.get(i);
                if (v.isSleeping()) v.stopSleeping();
                if (at != null) v.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                v.setNoAi(true);
            }
        }
        if (t > 30) {
            for (Villager v : gasten) if (t < 220) kijkNaarTaart(v); else Hulp.draai(v, p);
            if (t % 20 == 0 && !gasten.isEmpty()) {
                Hulp.geluid(level, gasten.get(t / 20 % gasten.size()).blockPosition(), SoundEvents.VILLAGER_AMBIENT, 0.7F, 0.5F + (t / 20 % 4) * 0.08F);
            }
        }
        if (t == 340) Hulp.fluister(p, "doe een wens");
    }

    private void kijkNaarTaart(Villager v) {
        float y = Hulp.hoekNaar(v.position(), Vec3.atCenterOf(taart));
        v.setYRot(y);
        v.setYHeadRot(y);
        v.setYBodyRot(y);
    }

    private void donker(ServerLevel level, ServerPlayer p) {
        Hulp.geluid(level, taart, SoundEvents.CANDLE_EXTINGUISH, 3F, 0.6F);
        Hulp.geluid(level, p.blockPosition(), SoundEvents.CONDUIT_DEACTIVATE, 2F, 0.5F);
        Hulp.effect(p, MobEffects.BLINDNESS, LICHT - DONKER + 20, 0);
        Hulp.effect(p, MobEffects.DARKNESS, LICHT - DONKER + 20, 0);
        for (BlockPos b : BlockPos.betweenClosed(taart.offset(-2, -1, -2), taart.offset(2, 1, 2))) {
            BlockState s = level.getBlockState(b);
            if (s.hasProperty(BlockStateProperties.LIT)) level.setBlockAndUpdate(b, s.setValue(BlockStateProperties.LIT, false));
        }
        // iedereen weg
        for (Villager v : level.getEntitiesOfClass(Villager.class, new AABB(taart).inflate(100, 60, 100))) v.discard();
        for (var golem : level.getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new AABB(taart).inflate(100, 60, 100))) golem.discard();
        gasten.clear();
        List<BlockPos> cellen = new ArrayList<>();
        for (int[] b : huis.gebouwen) cellen.addAll(Hulp.binnen(level, b, false));
        Frame d = huis.deur;
        for (int u = 1; u <= 4; u++) {
            for (int v = -2; v <= 2; v++) for (int h = 0; h < 3; h++) if (level.getBlockState(d.at(u, v, h)).isAir() && Hulp.dak(level, d.at(u, v, h).below())) cellen.add(d.at(u, v, h));
        }
        cellen.sort(Comparator.comparingDouble(b -> b.distSqr(taart)));
        vullen.addAll(cellen);
        scheurenMaken(level, p);
    }

    // ---------------- de village scheurt ----------------
    private void scheurenMaken(ServerLevel level, ServerPlayer p) {
        RandomSource r = level.getRandom();
        List<double[]> stralen = new ArrayList<>(); // dx, dz, lengte
        List<int[]> g = new ArrayList<>(huis.gebouwen);
        g.sort(Comparator.comparingDouble(b -> taart.distSqr(new BlockPos((b[0] + b[3]) / 2, taart.getY(), (b[2] + b[5]) / 2))));
        for (int[] b : g) { // scheuren lopen dwars door de huizen
            double a = Math.atan2((b[2] + b[5]) / 2.0 - taart.getZ(), (b[0] + b[3]) / 2.0 - taart.getX());
            if (stralen.size() < 8 && stralen.stream().allMatch(s -> Math.cos(Math.atan2(s[1], s[0]) - a) < 0.88)) stralen.add(new double[] {Math.cos(a), Math.sin(a)});
        }
        for (int i = 0; stralen.size() < 5; i++) stralen.add(new double[] {Math.cos(i * 1.3), Math.sin(i * 1.3)});
        double[] x = new double[stralen.size()], z = new double[stralen.size()];
        for (int stap = 0; stap < 62; stap++) {
            for (int i = 0; i < stralen.size(); i++) {
                double[] s = stralen.get(i);
                x[i] += s[0] + (r.nextDouble() - 0.5) * 1.3;
                z[i] += s[1] + (r.nextDouble() - 0.5) * 1.3;
                if (stap < 4) continue;
                int breed = stap < 50 ? 1 : 0;
                for (int a = -breed; a <= breed; a++) {
                    for (int b = -breed; b <= breed; b++) {
                        BlockPos c = new BlockPos((int) Math.floor(taart.getX() + x[i]) + a, taart.getY(), (int) Math.floor(taart.getZ() + z[i]) + b);
                        if (scheuren.size() < 4000) scheuren.add(c);
                    }
                }
            }
        }
        for (int[] b : g) {
            for (BlockPos c : BlockPos.betweenClosed(b[0], b[1] + 1, b[2], b[3], b[4], b[5])) {
                BlockState s = level.getBlockState(c);
                if (!s.isAir() && s.getFluidState().isEmpty()) losseStukken.add(c.immutable());
            }
        }
        Collections.shuffle(losseStukken);
    }

    private void scheur(ServerLevel level, ServerPlayer p, RandomSource r) {
        int nu = t - SCHEUR;
        if (scheuren.isEmpty() && losseStukken.isEmpty() && nu == 0) scheurenMaken(level, p); // na opnieuw laden
        if (nu % 110 == 0 && nu < 700) {
            Hulp.geluid(level, p.blockPosition(), BallonMod.SCHEUR.get(), 3F, 0.9F + r.nextFloat() * 0.2F);
            Hulp.effect(p, MobEffects.NAUSEA, 60, 0);
        }
        if (nu % 45 == 0 && nu < 700) Hulp.geluid(level, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), 2F, 0.5F);
        if (nu == 0) { // alle ballonnen schieten naar buiten
            for (int i = 0; i < Math.min(45, losseStukken.size()); i++) {
                Ballon.maak(level, Vec3.atCenterOf(losseStukken.get(r.nextInt(losseStukken.size()))).add(0, 5, 0), Ballon.OMHOOG);
            }
        }
        for (int i = 0; i < 7 && !scheuren.isEmpty(); i++) kolom(level, p, scheuren.poll(), r);
        // huizen vallen omhoog uit elkaar
        for (int i = 0; i < 4 && !losseStukken.isEmpty(); i++) {
            BlockPos b = losseStukken.remove(losseStukken.size() - 1);
            if (b.distSqr(p.blockPosition()) > 9) gooi(level, b, r, 0.55 + r.nextDouble() * 0.5);
        }
    }

    private void kolom(ServerLevel level, ServerPlayer p, BlockPos c, RandomSource r) {
        if (level.getChunkSource().getChunkNow(c.getX() >> 4, c.getZ() >> 4) == null) return;
        double dx = c.getX() + 0.5 - p.getX(), dz = c.getZ() + 0.5 - p.getZ();
        if (dx * dx + dz * dz < 7) return; // niet recht onder je voeten
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, c.getX(), c.getZ());
        int grond = Math.min(top, Math.max(taart.getY() - 6, Math.min(taart.getY() + 6, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ()))));
        int bodem = Math.min(grond, taart.getY() + 1) - 9 - r.nextInt(3);
        for (int y = top; y >= bodem; y--) {
            BlockPos b = c.atY(y);
            BlockState s = level.getBlockState(b);
            if (s.isAir()) continue;
            if (!s.getFluidState().isEmpty()) return;
            if (s.getDestroySpeed(level, b) < 0) return;
            if (y > bodem + 5 && r.nextInt(9) == 0) gooi(level, b, r, 0.4 + r.nextDouble() * 0.6);
            else Hulp.zet(level, b, Hulp.LUCHT);
        }
        if (r.nextInt(7) == 0) Hulp.zet(level, c.atY(bodem), BallonBlok.los());
        if (r.nextInt(3) == 0) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, c.getX() + 0.5, grond, c.getZ() + 0.5, 3, 0.5, 0.3, 0.5, 0.02);
    }

    private static void gooi(ServerLevel level, BlockPos b, RandomSource r, double kracht) {
        BlockState s = level.getBlockState(b);
        if (s.isAir() || !s.getFluidState().isEmpty()) return;
        if (s.getBlock() instanceof EntityBlock || s.getBlock() instanceof DoorBlock || !s.isCollisionShapeFullBlock(level, b)) {
            Hulp.zet(level, b, Hulp.LUCHT);
            return;
        }
        FallingBlockEntity f = FallingBlockEntity.fall(level, b, s);
        f.disableDrop();
        f.setDeltaMovement((r.nextDouble() - 0.5) * 0.7, kracht, (r.nextDouble() - 0.5) * 0.7);
        f.hurtMarked = true;
    }

    // ---------------- hij komt je halen ----------------
    private void jacht(ServerLevel level, ServerPlayer p) {
        int nu = t - JACHT;
        if (jager == null || jager.isRemoved()) {
            BlockPos at = null;
            for (double a : new double[] {24, 18, 12, 7, 4}) {
                for (int h : new int[] {0, 20, -20, 45, -45, 90, -90, 180}) if (at == null) at = Hulp.rondom(p, h, a);
            }
            if (at == null) at = p.blockPosition();
            jager = BallonVillager.maak(level, at.getBottomCenter(), 0, BallonVillager.JAGER);
            if (jager == null) return;
            Hulp.geluid(level, p.blockPosition(), BallonMod.SCHREEUW.get(), 2F, 0.6F);
            Hulp.effect(p, MobEffects.DARKNESS, 60, 0);
        }
        Hulp.draai(jager, p);
        if (gevangen > 0) {
            Vec3 voor = p.position().add(Vec3.directionFromRotation(0F, p.getYRot()).scale(1.1));
            jager.teleportTo(voor.x, p.getY() - 0.1, voor.z);
            if (++gevangen < 26) return;
            var type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(FEEST);
            p.hurtServer(level, new DamageSource(type, jager), Float.MAX_VALUE);
            if (p.isAlive()) p.kill(level); // creative of totem helpt niet
            jager.discard();
            dood = 1;
            return;
        }
        double dist = jager.distanceTo(p);
        if (nu < 90) return; // eerst staat hij alleen te kijken
        if (nu == 90) {
            jager.gezicht(BallonVillager.GIL);
            Hulp.fluister(p, "nu ben jij jarig");
        }
        if (nu % 22 == 0) Hulp.geluid(level, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, 2F, 1.1F);
        if (nu % 7 == 0) {
            jager.getNavigation().moveTo(p, Math.min(1.75, 0.95 + nu / 900.0));
            Hulp.geluid(level, jager.blockPosition(), SoundEvents.WOOD_STEP, 1.2F, 0.5F);
        }
        // scheur in de weg of te ver? dan schokt hij vooruit
        if (nu % 30 == 0) {
            if (jager.position().distanceTo(vorige) < 2 || dist > 26) {
                double stap = Math.min(dist - 1.5, 5 + nu / 90.0 + Math.max(0, dist - 24));
                Vec3 naar = jager.position().add(p.position().subtract(jager.position()).normalize().scale(Math.max(0, stap)));
                BlockPos at = Hulp.plek(level, naar.x, p.getY(), naar.z);
                if (at != null) jager.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                else if (nu > 500) jager.teleportTo(naar.x, naar.y, naar.z);
                Hulp.geluid(level, jager.blockPosition(), SoundEvents.BONE_BLOCK_BREAK, 2F, 0.5F);
            }
            vorige = jager.position();
        }
        if (dist < 1.9 || nu > 20 * 75) {
            gevangen = 1;
            jager.getNavigation().stop();
            jager.modus(BallonVillager.SCHRIK);
            jager.gezicht(BallonVillager.GIL);
            Hulp.effect(p, MobEffects.SLOWNESS, 60, 6);
            Hulp.geluid(level, p.blockPosition(), BallonMod.SCHREEUW.get(), 2F, 1F);
        }
    }

    private void naDood(ServerLevel level, ServerPlayer p) {
        dood++;
        if (!p.isAlive() || dood < 100) return; // wacht tot je weer opstaat
        level.setDayTime(level.getDayTime() - level.getDayTime() % 24000 + 24000 + 500);
        Spel.bericht(level.getServer(), "<Jarige> bedankt voor het komen.");
        BlockPos at = Hulp.rondom(p, 0, 3);
        if (at != null && level.getBlockState(at).isAir()) level.setBlockAndUpdate(at, BallonBlok.staand());
        Hulp.bord(level, Hulp.rondom(p, 25, 3), p, "tot|volgend jaar");
        Hulp.geluid(level, p.blockPosition(), BallonMod.LIEDJE_VER.get(), 1F, 1F);
        Spel.stop(level.getServer());
    }
}
