package nl.neblo09.rodeballon;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** De jarige: zit aan het eind van de gang, kijkt van ver, en komt je aan het eind halen. */
public class BallonVillager extends PathfinderMob {
    public static final int ZIT = 0, KIJKER = 1, JAGER = 2, SCHRIK = 3;
    /** wat zijn gezicht doet */
    public static final int RUST = 0, NAAR_JOU = 1, NAAR_BALLON = 2, ZIELIG = 3, GIL = 4;

    private static final EntityDataAccessor<Integer> MODUS = SynchedEntityData.defineId(BallonVillager.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GEZICHT = SynchedEntityData.defineId(BallonVillager.class, EntityDataSerializers.INT);

    // alleen op de client: langzaam bewegende waarden {nu, vorige tick}
    public final float[] pitch = {25, 25}, yaw = {0, 0}, mond = {0, 0}, volg = {0, 0};

    Runnable bijSlaan;
    /** wordt aangeroepen als de speler hem echt heeft gezien */
    Runnable bijGezien;
    int gezien, leeftijd, maxLeeftijd = 20 * 60;
    double kijkhoek = 0.985;
    int kijktijd = 9;
    double teDichtbij = 5;

    public BallonVillager(EntityType<? extends BallonVillager> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    static BallonVillager maak(ServerLevel level, Vec3 at, float yRot, int modus) {
        BallonVillager v = BallonMod.VILLAGER.get().create(level, EntitySpawnReason.EVENT);
        if (v == null) return null;
        v.snapTo(at.x, at.y, at.z, yRot, 0F);
        v.setYHeadRot(yRot);
        v.setYBodyRot(yRot);
        v.modus(modus);
        v.entityData.set(GEZICHT, modus == ZIT ? RUST : modus == SCHRIK ? GIL : NAAR_JOU);
        level.addFreshEntity(v);
        return v;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODUS, ZIT);
        builder.define(GEZICHT, RUST);
    }

    public int modus() { return entityData.get(MODUS); }
    public int gezicht() { return entityData.get(GEZICHT); }
    void modus(int m) {
        entityData.set(MODUS, m);
        if (m == SCHRIK) setNoGravity(true);
    }
    void gezicht(int g) { entityData.set(GEZICHT, g); }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        int g = gezicht();
        float speed = g == GIL ? 0.5F : g == RUST ? 0.2F : 0.045F; // langzaam, dat is juist eng
        naar(pitch, g == NAAR_BALLON ? -42 : g == ZIELIG ? 42 : g == RUST ? 25 : 0, speed);
        naar(yaw, g == NAAR_BALLON ? 38 : g == ZIELIG ? 22 : 0, speed);
        naar(mond, g == GIL ? 1 : 0, speed);
        naar(volg, g == NAAR_JOU || g == GIL ? 1 : 0, speed);
    }

    private static void naar(float[] v, float doel, float speed) {
        v[1] = v[0];
        v[0] = Mth.lerp(speed, v[0], doel);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        ServerPlayer p = Spel.speler(level.getServer());
        if (p == null || p.level() != level) return;
        leeftijd++;
        int m = modus();
        if (m == ZIT) {
            // romp blijft stil, alleen het hoofd volgt
            float y = Hulp.hoekNaar(position(), p.position());
            setYHeadRot(yBodyRot + Mth.clamp(Mth.wrapDegrees(y - yBodyRot), -60, 60));
            setXRot(8);
            return;
        }
        if (m == SCHRIK) {
            Hulp.draai(this, p);
            return;
        }
        if (m == KIJKER) {
            Hulp.draai(this, p);
            if (Hulp.kijktNaar(p, this, kijkhoek)) gezien++;
            if (gezien >= kijktijd || distanceTo(p) < teDichtbij) {
                Runnable r = bijGezien;
                verdwijn(level);
                if (r != null) r.run();
            } else if (leeftijd > maxLeeftijd) {
                discard();
            }
        }
        // JAGER wordt door Finale bestuurd
    }

    void verdwijn(ServerLevel level) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.1, getZ(), 45, 0.25, 0.7, 0.25, 0.01);
        Ballon.maak(level, position().add(0, 0.6, 0), Ballon.OMHOOG);
        discard();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL)) return super.hurtServer(level, source, amount);
        if (modus() == ZIT && bijSlaan != null) bijSlaan.run();
        if (modus() == KIJKER) gezien = 99;
        return false;
    }

    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity other) { }
    @Override protected void pushEntities() { }
}
