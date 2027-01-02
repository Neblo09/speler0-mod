package nl.neblo09.huizeneter;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** De Huizeneter, 24 blokken hoog. Het verhaal bestuurt hem. */
public class Eter extends Mob {
    public static final int STIL = 0, LOOPT = 1, RENT = 2, EET = 3, KIJKT = 4, GRIJPT = 5, HOUDT = 6, HAPT = 7, TRAPT = 8, STAART = 9, AANTAL = 10;
    private static final EntityDataAccessor<Integer> HOUDING = SynchedEntityData.defineId(Eter.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> KOP = SynchedEntityData.defineId(Eter.class, EntityDataSerializers.FLOAT);

    /** voor de animatie (client) */
    public final float[] gewicht = new float[AANTAL], gewichtOud = new float[AANTAL];
    public float loop, loopOud, kop, kopOud;
    public int sinds;
    private int vorige = -1;

    /** server: route om te volgen */
    final List<Vec3> route = new ArrayList<>();
    double snelheid;
    boolean opGrond = true;
    private double tred;
    int leeft = 20 * 60 * 10;

    public Eter(EntityType<? extends Eter> t, Level l) {
        super(t, l);
        setNoGravity(true);
        setNoAi(true);
        setPersistenceRequired();
        noPhysics = true;
    }

    public static AttributeSupplier.Builder attributes() { return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1000); }

    static Eter maak(ServerLevel l, Vec3 at, float draai, int houding) {
        Eter e = HuizeneterMod.ETER.get().create(l, EntitySpawnReason.EVENT);
        e.snapTo(at.x, at.y, at.z, draai, 0);
        e.draai(draai);
        e.houding(houding);
        l.addFreshEntity(e);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(HOUDING, STIL);
        b.define(KOP, 0F);
    }

    public int houding() { return entityData.get(HOUDING); }
    void houding(int h) { entityData.set(HOUDING, h); }
    /** hoek van de kop ten opzichte van het lijf, in graden */
    void kop(float graden) { entityData.set(KOP, Mth.clamp(Mth.wrapDegrees(graden), -130F, 130F)); }

    void draai(float y) {
        setYRot(y);
        setYHeadRot(y);
        setYBodyRot(y);
    }

    Vec3 voor(double afstand) {
        Vec3 v = Vec3.directionFromRotation(0, getYRot());
        return position().add(v.x * afstand, 0, v.z * afstand);
    }

    void loop(double v, boolean grond, List<Vec3> r) {
        route.clear();
        route.addAll(r);
        snelheid = v;
        opGrond = grond;
    }

    @Override public void travel(Vec3 v) { }

    @Override
    public void tick() {
        noPhysics = true;
        super.tick();
        if (!(level() instanceof ServerLevel l)) {
            animeer();
            return;
        }
        if (--leeft < 0) {
            discard();
            return;
        }
        if (route.isEmpty()) {
            if (opGrond && snelheid > 0) zak(l, position());
            return;
        }
        double rest = snelheid;
        Vec3 p = position();
        while (rest > 0 && !route.isEmpty()) {
            Vec3 naar = route.get(0).subtract(p);
            double ver = naar.horizontalDistance();
            if (ver <= rest + 0.01) {
                p = route.remove(0);
                rest -= ver;
                continue;
            }
            p = p.add(naar.x / ver * rest, opGrond ? 0 : naar.y / ver * rest, naar.z / ver * rest);
            float doel = (float) Math.toDegrees(Math.atan2(naar.z, naar.x)) - 90F;
            draai(getYRot() + Mth.clamp(Mth.wrapDegrees(doel - getYRot()), -14F, 14F));
            rest = 0;
        }
        if (opGrond) zak(l, p);
        else setPos(p);
        tred += snelheid;
        if (tred > (houding() == RENT ? 11 : 7)) {
            tred = 0;
            stamp(l, houding() == RENT ? 5F : 4F);
        }
    }

    private void zak(ServerLevel l, Vec3 p) {
        double y = getY();
        if (l.getChunkSource().getChunkNow(Mth.floor(p.x) >> 4, Mth.floor(p.z) >> 4) != null) y += Mth.clamp(Blokken.grond(l, Mth.floor(p.x), Mth.floor(p.z)) + 1 - y, -2.2, 2.2);
        setPos(p.x, y, p.z);
    }

    void stamp(ServerLevel l, float hard) {
        Hulp.klank(l, position(), HuizeneterMod.STAP.get(), hard, 0.85F + getRandom().nextFloat() * 0.2F);
        BlockPos onder = BlockPos.containing(getX(), getY() - 0.6, getZ());
        if (!l.getBlockState(onder).isAir()) l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, l.getBlockState(onder)), true, true, getX(), getY() + 0.3, getZ(), 60, 2.5, 0.3, 2.5, 0.2);
    }

    private void animeer() {
        int h = houding();
        if (h != vorige) {
            vorige = h;
            sinds = 0;
        } else sinds++;
        float tempo = h == KIJKT || h == RENT || h == TRAPT ? 0.45F : 0.16F;
        for (int i = 0; i < AANTAL; i++) {
            gewichtOud[i] = gewicht[i];
            gewicht[i] += ((i == h ? 1 : 0) - gewicht[i]) * tempo;
        }
        if (tickCount < 3) for (int i = 0; i < AANTAL; i++) gewicht[i] = gewichtOud[i] = i == h ? 1 : 0;
        kopOud = kop;
        float doel = entityData.get(KOP);
        kop += Mth.clamp(doel - kop, -45F, 45F) * (h == KIJKT ? 1F : 0.15F);
        loopOud = loop;
        double dx = getX() - xo, dz = getZ() - zo;
        loop += (float) Math.sqrt(dx * dx + dz * dz);
    }

    @Override public boolean hurtServer(ServerLevel l, DamageSource s, float f) { return s.is(DamageTypes.GENERIC_KILL) && super.hurtServer(l, s, f); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public void push(Entity e) { }
    @Override protected void pushEntities() { }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return true; }
}
