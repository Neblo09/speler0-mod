package nl.neblo09.huizeneter;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Een villager die het niet gehaald heeft. */
public class Dode extends Mob {
    public Dode(EntityType<? extends Dode> t, Level l) {
        super(t, l);
        setNoAi(true);
        setPersistenceRequired();
        setSilent(true);
    }

    static Dode leg(ServerLevel l, Vec3 at, float draai) {
        Dode d = HuizeneterMod.DODE.get().create(l, EntitySpawnReason.EVENT);
        d.snapTo(at.x, at.y, at.z, draai, 0);
        d.setYBodyRot(draai);
        d.setYHeadRot(draai);
        l.addFreshEntity(d);
        for (int i = 0; i < 5; i++) { // bloed eromheen
            BlockPos b = BlockPos.containing(at).offset(l.getRandom().nextInt(3) - 1, 0, l.getRandom().nextInt(3) - 1);
            if (l.getBlockState(b).canBeReplaced() && l.getBlockState(b.below()).isSolidRender()) l.setBlock(b, net.minecraft.world.level.block.Blocks.REDSTONE_WIRE.defaultBlockState(), Blokken.STIL);
        }
        return d;
    }

    @Override public boolean hurtServer(ServerLevel l, DamageSource s, float f) { return s.is(DamageTypes.GENERIC_KILL) && super.hurtServer(l, s, f); }
    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity e) { }
    @Override protected void pushEntities() { }
    @Override public boolean removeWhenFarAway(double d) { return false; }
}
