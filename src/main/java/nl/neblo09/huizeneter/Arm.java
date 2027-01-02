package nl.neblo09.huizeneter;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** De hand uit de lucht. Zijn plek is de onderkant van de handpalm; de arm gaat daarboven eindeloos door. */
public class Arm extends Mob {
    private static final EntityDataAccessor<Float> GREEP = SynchedEntityData.defineId(Arm.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MAAT = SynchedEntityData.defineId(Arm.class, EntityDataSerializers.FLOAT);
    public float greep, greepOud;
    private int leeft = 20 * 60;

    public Arm(EntityType<? extends Arm> t, Level l) {
        super(t, l);
        setNoGravity(true);
        setNoAi(true);
        noPhysics = true;
    }

    static Arm maak(ServerLevel l, Vec3 at, float draai, float maat) {
        Arm a = HuizeneterMod.ARM.get().create(l, EntitySpawnReason.EVENT);
        a.snapTo(at.x, at.y, at.z, draai, 0);
        a.setYBodyRot(draai);
        a.setYHeadRot(draai);
        a.entityData.set(MAAT, maat);
        l.addFreshEntity(a);
        return a;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(GREEP, 0F);
        b.define(MAAT, 10F);
    }

    void greep(float g) { entityData.set(GREEP, g); }
    public float maat() { return entityData.get(MAAT); }

    @Override
    public void tick() {
        noPhysics = true;
        super.tick();
        greepOud = greep;
        greep += (entityData.get(GREEP) - greep) * 0.35F;
        if (!level().isClientSide() && --leeft < 0) discard();
    }

    @Override public void travel(Vec3 v) { }
    @Override public boolean hurtServer(ServerLevel l, DamageSource s, float f) { return s.is(DamageTypes.GENERIC_KILL) && super.hurtServer(l, s, f); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public void push(Entity e) { }
    @Override protected void pushEntities() { }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return true; }
}
