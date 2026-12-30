package nl.neblo09.rodeballon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Lijkt op een gewone villager, maar volgt je. Beweegt alleen als je niet kijkt. */
public class Stalker extends PathfinderMob {
    private static final EntityDataAccessor<String> SOORT = SynchedEntityData.defineId(Stalker.class, EntityDataSerializers.STRING);

    /** decor = hoort bij een scene en doet zelf niks */
    boolean decor;
    private int vlucht;
    private int vast;
    private Vec3 vorige = Vec3.ZERO;

    public Stalker(EntityType<? extends Stalker> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1);
    }

    static Stalker maak(ServerLevel level, Vec3 at, float yRot, String soort, boolean decor) {
        Stalker s = BallonMod.STALKER.get().create(level, EntitySpawnReason.EVENT);
        if (s == null) return null;
        s.snapTo(at.x, at.y, at.z, yRot, 0F);
        s.setYHeadRot(yRot);
        s.setYBodyRot(yRot);
        s.decor = decor;
        s.entityData.set(SOORT, soort);
        level.addFreshEntity(s);
        return s;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SOORT, "plains");
    }

    public String soort() { return entityData.get(SOORT); }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        ServerPlayer p = Spel.speler(level.getServer());
        if (p == null || p.level() != level) return;
        if (vlucht > 0) {
            vluchten(level, p);
            return;
        }
        Hulp.draai(this, p);
        if (decor) return;
        double dist = distanceTo(p);
        double afstand = Math.max(3.5, 15 - Spel.niveau() * 2.3); // hoe later, hoe dichterbij
        boolean gezien = Hulp.kijktNaar(p, this, 0.8);
        if (gezien || dist < afstand) {
            getNavigation().stop();
        } else if (tickCount % 10 == 0) {
            getNavigation().moveTo(p, 1.15);
            vast = vorige.distanceTo(position()) < 0.3 ? vast + 1 : 0;
            vorige = position();
        }
        if (!gezien && (dist > 38 || vast > 12)) {
            vast = 0;
            BlockPos at = Hulp.rondom(p, 150 + random.nextInt(60), 14 + random.nextInt(6));
            if (at != null) teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        }
        if (random.nextInt(400) == 0) Hulp.geluid(level, blockPosition(), SoundEvents.VILLAGER_AMBIENT, 0.8F, 0.5F);
    }

    private void vluchten(ServerLevel level, ServerPlayer p) {
        if (vlucht % 8 == 0) {
            Vec3 away = position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(14);
            getNavigation().moveTo(getX() + away.x, getY(), getZ() + away.z, 2.1);
        }
        if (--vlucht > 0) return;
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1, getZ(), 30, 0.3, 0.6, 0.3, 0.02);
        Hulp.geluid(level, blockPosition(), BallonMod.GIECHEL.get(), 1.4F, 1F);
        for (int i = 0; i < 9; i++) {
            Vec3 at = position().add(random.nextDouble() * 5 - 2.5, 0.2, random.nextDouble() * 5 - 2.5);
            if (i < 4) Ballon.maak(level, at, Ballon.OMHOOG);
            else {
                BlockPos spot = Hulp.plek(level, at.x, at.y, at.z);
                if (spot != null && level.getBlockState(spot).isAir()) level.setBlockAndUpdate(spot, BallonBlok.staand());
            }
        }
        discard();
        Spel.stalkerWeg();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL)) return super.hurtServer(level, source, amount);
        if (!decor && vlucht == 0) {
            vlucht = 55;
            Hulp.geluid(level, blockPosition(), SoundEvents.VILLAGER_HURT, 1.2F, 0.5F);
        }
        return false;
    }
}
