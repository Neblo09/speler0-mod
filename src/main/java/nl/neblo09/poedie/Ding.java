package nl.neblo09.poedie;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Het monster. Het draagt de (vervormde) skin van poedie en jaagt op één speler. */
public class Ding extends PathfinderMob {
    private static final EntityDataAccessor<String> VICTIM = SynchedEntityData.defineId(Ding.class, EntityDataSerializers.STRING);
    static final int STALK = 0, BEHIND = 1, ATTACK = 2;

    private int mode = STALK;
    private int age;
    private int seen;
    private int caught;
    private String target = "";

    public Ding(EntityType<? extends Ding> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.FOLLOW_RANGE, 64.0).add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VICTIM, "");
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    public String victimName() {
        return entityData.get(VICTIM);
    }

    String targetName() {
        return target;
    }

    void setup(ServerPlayer hunted, ServerPlayer skin, int newMode) {
        target = hunted.getGameProfile().name();
        entityData.set(VICTIM, skin.getGameProfile().name());
        mode = newMode;
    }

    boolean isSeenBy(ServerPlayer p) {
        Vec3 to = position().add(0, 1.9, 0).subtract(p.getEyePosition());
        return p.getViewVector(1F).dot(to.normalize()) > 0.95 && p.hasLineOfSight(this);
    }

    private void vanish() {
        if (level() instanceof ServerLevel level) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.3, getZ(), 40, 0.25, 0.8, 0.25, 0.01);
        }
        discard();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(target);
        if (p == null || p.level() != level) {
            discard();
            return;
        }
        step(level, p);
    }

    void step(ServerLevel level, ServerPlayer p) {
        age++;
        getLookControl().setLookAt(p, 60F, 60F);
        double dist = distanceTo(p);
        if (mode != ATTACK) {
            // wie er ook kijkt, hij verdwijnt
            if (isSeenBy(p) || level.players().stream().anyMatch(o -> !o.isSpectator() && isSeenBy(o))) seen++;
            // recht aankijken, te dichtbij komen of te lang blijven = weg
            if (seen > (mode == BEHIND ? 2 : 8) || dist < (mode == BEHIND ? 1.2 : 14) || age > 20 * 45) vanish();
            return;
        }
        if (caught > 0) { // gevangen: vlak voor je gezicht
            Vec3 front = p.position().add(Vec3.directionFromRotation(0F, p.getYRot()).scale(1.0));
            teleportTo(front.x, p.getY() - 0.7, front.z);
            if (++caught > 50) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
                discard();
                Horror.afterEnd(p);
            }
            return;
        }
        if (age < 60) return; // eerst staat het alleen te kijken
        if (dist > 28) {
            BlockPos at = Spots.around(p, 180, 12);
            if (at != null) teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        }
        if (age % 8 == 0) getNavigation().moveTo(p, 1.4);
        if (age % 25 == 0) Horror.sound(p, SoundEvents.WARDEN_HEARTBEAT, 2F, 1F);
        if (dist < 2.2 || age > 20 * 60) {
            caught = 1;
            getNavigation().stop();
            p.setHealth(Math.min(p.getHealth(), 1F)); // hij houdt zijn spullen
            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 6));
            Horror.sound(p, SoundEvents.WARDEN_ROAR, 2F, 1.6F);
            Horror.sound(p, SoundEvents.GHAST_SCREAM, 2F, 0.5F);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL)) return super.hurtServer(level, source, amount);
        if (mode != ATTACK) vanish();
        return false;
    }
}
