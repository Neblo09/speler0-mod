package nl.neblo09.huizeneter;

import com.mojang.logging.LogUtils;
import com.mojang.math.Transformation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Onzichtbaar; alle blokken van een opgetild huis hangen hieraan. Je kunt op de vloer blijven staan terwijl hij stijgt. */
public class Drager extends Entity {
    private static final EntityDataAccessor<Float> HALF = SynchedEntityData.defineId(Drager.class, EntityDataSerializers.FLOAT);
    record Deel(Display.BlockDisplay e, Vector3f plek, BlockState blok) {}
    final List<Deel> delen = new ArrayList<>();
    private int leeftijd;
    int helderheid = 15;

    public Drager(EntityType<?> t, Level l) {
        super(t, l);
        noPhysics = true;
        setNoGravity(true);
    }

    private static Method zoek(Class<?> c, String n, Class<?>... a) {
        try {
            Method m = c.getDeclaredMethod(n, a);
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException e) {
            LogUtils.getLogger().error("huizeneter: {} ontbreekt", n, e);
            Proef.fout();
            return null;
        }
    }

    private static final Method VORM = zoek(Display.class, "setTransformation", Transformation.class), DUUR = zoek(Display.class, "setTransformationInterpolationDuration", int.class),
            BEGIN = zoek(Display.class, "setTransformationInterpolationDelay", int.class), LICHT = zoek(Display.class, "setBrightnessOverride", Brightness.class),
            ZICHT = zoek(Display.class, "setViewRange", float.class), BLOK = zoek(Display.BlockDisplay.class, "setBlockState", BlockState.class);

    private static void roep(Method m, Object o, Object a) {
        try {
            m.invoke(o, a);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** blokken: wereldplek -> blok. Het midden wordt de plek waar de drager staat. */
    static Drager maak(ServerLevel l, Vec3 midden, Map<BlockPos, BlockState> blokken, int licht) {
        Drager g = HuizeneterMod.DRAGER.get().create(l, EntitySpawnReason.EVENT);
        g.setPos(midden);
        g.helderheid = licht;
        for (var e : blokken.entrySet()) {
            boolean dicht = true;
            for (Direction d : Direction.values()) {
                BlockState n = blokken.get(e.getKey().relative(d));
                if (n == null || !n.canOcclude() || !n.isCollisionShapeFullBlock(l, e.getKey())) { dicht = false; break; }
            }
            if (dicht || e.getValue().is(HuizeneterMod.BLOED.get())) continue;
            Display.BlockDisplay b = EntityType.BLOCK_DISPLAY.create(l, EntitySpawnReason.EVENT);
            b.setPos(midden);
            Vector3f p = new Vector3f((float) (e.getKey().getX() - midden.x), (float) (e.getKey().getY() - midden.y), (float) (e.getKey().getZ() - midden.z));
            roep(BLOK, b, e.getValue());
            roep(VORM, b, new Transformation(p, new Quaternionf(), new Vector3f(1, 1, 1), new Quaternionf()));
            roep(LICHT, b, new Brightness(licht > 10 ? 0 : licht, licht > 10 ? 15 : 0));
            roep(ZICHT, b, 6F);
            b.addTag("huizeneter");
            g.delen.add(new Deel(b, p, e.getValue()));
        }
        l.addFreshEntity(g);
        for (Deel d : g.delen) l.addFreshEntity(d.e);
        return g;
    }

    /** Alles samen laten hellen, vloeiend in n ticks. */
    void hel(Quaternionf q, int n) {
        for (Deel d : delen) {
            if (d.e.isRemoved()) continue;
            roep(BEGIN, d.e, 0);
            roep(DUUR, d.e, n);
            roep(VORM, d.e, new Transformation(q.transform(new Vector3f(d.plek)), new Quaternionf(q), new Vector3f(1, 1, 1), new Quaternionf()));
        }
    }

    /** n blokken opeten, van boven naar beneden. false = op */
    boolean eet(ServerLevel l, int n) {
        delen.removeIf(d -> d.e.isRemoved());
        delen.sort(java.util.Comparator.comparingDouble(d -> -d.plek.y - d.plek.x * 0.3));
        for (int i = 0; i < n && !delen.isEmpty(); i++) {
            Deel d = delen.remove(0);
            if (i % 2 == 0) l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, d.blok), true, true, getX() + d.plek.x, getY() + d.plek.y, getZ() + d.plek.z, 8, 0.5, 0.4, 0.5, 0.1);
            d.e.discard();
        }
        return !delen.isEmpty();
    }

    void weg() {
        for (Deel d : delen) d.e.discard();
        delen.clear();
        discard();
    }

    void vloer(float half) { entityData.set(HALF, half); }
    float half() { return entityData.get(HALF); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(HALF, 0F); }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (++leeftijd == 2) for (Deel d : delen) d.e.startRiding(this, true, false);
            return;
        }
        setBoundingBox(makeBoundingBox(position()));
        float r = half();
        if (r <= 0) return;
        for (Player p : level().players()) { // de speler zelf staat op de vloer en gaat mee omhoog
            if (!p.isLocalPlayer() || p.isSpectator() || Math.abs(p.getX() - getX()) > r + 0.2 || Math.abs(p.getZ() - getZ()) > r + 0.2) continue;
            double onder = p.getY() - getY();
            if (onder > 0.02 || onder < -2.2) continue;
            p.setPos(p.getX(), getY(), p.getZ());
            if (p.getDeltaMovement().y < 0) p.setDeltaMovement(p.getDeltaMovement().multiply(1, 0, 1));
            p.setOnGround(true);
            p.resetFallDistance();
        }
    }

    @Override
    protected AABB makeBoundingBox(Vec3 p) {
        float r = entityData == null ? 0 : half();
        return r <= 0 ? super.makeBoundingBox(p) : new AABB(p.x - r, p.y - 1, p.z - r, p.x + r, p.y, p.z + r);
    }

    @Override public boolean canBeCollidedWith(Entity e) { return level().isClientSide() && half() > 0; }
    @Override protected boolean canAddPassenger(Entity e) { return true; }
    @Override public boolean hurtServer(ServerLevel l, DamageSource s, float f) { return false; }
    @Override protected void readAdditionalSaveData(ValueInput in) { }
    @Override protected void addAdditionalSaveData(ValueOutput out) { }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return true; }
}
