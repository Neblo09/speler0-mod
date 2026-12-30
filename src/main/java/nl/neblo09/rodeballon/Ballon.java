package nl.neblo09.rodeballon;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Een zwevende ballon. Slaan of klikken = knal. */
public class Ballon extends Mob {
    static final int VAST = 0, OMHOOG = 1, VOLGEN = 2, OMLAAG = 3;

    int soort = OMHOOG;
    private int leeftijd;
    Runnable bijKnal;

    public Ballon(EntityType<? extends Ballon> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes();
    }

    static Ballon maak(ServerLevel level, Vec3 at, int soort) {
        Ballon b = BallonMod.BALLON.get().create(level, EntitySpawnReason.EVENT);
        if (b == null) return null;
        b.snapTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360F, 0F);
        b.soort = soort;
        level.addFreshEntity(b);
        return b;
    }

    @Override
    public void travel(Vec3 input) {
        move(MoverType.SELF, getDeltaMovement());
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || soort == VAST) return;
        leeftijd++;
        double sway = Math.sin((leeftijd + getId() * 13) * 0.06) * 0.02, sway2 = Math.cos((leeftijd + getId() * 7) * 0.05) * 0.02;
        switch (soort) {
            case OMHOOG -> {
                setDeltaMovement(sway, 0.05 + Math.min(0.07, leeftijd * 0.0008), sway2);
                if (leeftijd > 20 * 22) discard();
            }
            case OMLAAG -> {
                setDeltaMovement(sway, -0.06, sway2);
                if (onGround() || leeftijd > 20 * 40) knal(level);
            }
            default -> {
                ServerPlayer p = Spel.speler(level.getServer());
                if (p == null || leeftijd > 20 * 45) {
                    knal(level);
                    return;
                }
                Vec3 to = p.position().add(0, 0.3, 0).subtract(position());
                Vec3 step = to.normalize().scale(0.09);
                setDeltaMovement(step.x + sway, step.y * 0.6 + 0.01, step.z + sway2);
                if (to.length() < 1.7) {
                    knal(level);
                    Hulp.fluister(p, "boe.");
                }
            }
        }
    }

    void knal(ServerLevel level) {
        if (isRemoved()) return;
        Vec3 c = position().add(0, 1.8, 0);
        level.sendParticles(new DustParticleOptions(0xC41216, 1.6F), c.x, c.y, c.z, 40, 0.3, 0.35, 0.3, 0.02);
        level.playSound(null, c.x, c.y, c.z, BallonMod.KNAL.get(), getSoundSource(), 1.3F, 0.9F + random.nextFloat() * 0.2F);
        Runnable r = bijKnal;
        bijKnal = null;
        discard();
        if (r != null) r.run();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        knal(level);
        return true;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level() instanceof ServerLevel level) knal(level);
        return InteractionResult.SUCCESS;
    }

    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity other) { }
    @Override protected void pushEntities() { }
}
