package nl.neblo09.huizeneter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class Hulp {
    static void klank(ServerLevel l, Vec3 at, SoundEvent s, float hard, float toon) { l.playSound(null, at.x, at.y, at.z, s, SoundSource.HOSTILE, hard, toon); }

    static void effect(ServerPlayer p, Holder<MobEffect> e, int ticks, int sterk) { p.addEffect(new MobEffectInstance(e, ticks, sterk, false, false, false)); }

    static float hoek(Vec3 van, Vec3 naar) { return (float) Math.toDegrees(Math.atan2(naar.z - van.z, naar.x - van.x)) - 90F; }

    static boolean kijktNaar(ServerPlayer p, Vec3 punt, double minDot) { return p.getViewVector(1F).dot(punt.subtract(p.getEyePosition()).normalize()) > minDot; }

    static boolean vrijZicht(ServerPlayer p, Vec3 punt) {
        return p.level().clip(new ClipContext(p.getEyePosition(), punt, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    static void blokjes(ServerLevel l, String blok, Vec3 at, int n, double r, double v) {
        l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blokken.blok(l, blok)), true, true, at.x, at.y, at.z, n, r, r * 0.5, r, v);
    }

    static void commando(MinecraftServer s, String c) { s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), c); }

    static DamageSource schade(ServerLevel l, String soort) {
        return new DamageSource(l.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, HuizeneterMod.id(soort))));
    }

    static boolean geladen(ServerLevel l, BlockPos b) { return l.getChunkSource().getChunkNow(b.getX() >> 4, b.getZ() >> 4) != null; }

    /** Dak boven je hoofd? */
    static boolean dak(ServerLevel l, BlockPos b) {
        for (int i = 2; i < 12; i++) if (!l.getBlockState(b.above(i)).getCollisionShape(l, b.above(i)).isEmpty()) return true;
        return false;
    }
}
