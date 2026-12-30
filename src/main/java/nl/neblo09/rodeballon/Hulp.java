package nl.neblo09.rodeballon;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class Hulp {
    /** Zetten zonder dat buren meedoen (geen vallend zand, geen drops). */
    static final int STIL = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    static final BlockState LUCHT = Blocks.AIR.defaultBlockState();

    static void zet(ServerLevel level, BlockPos p, BlockState s) { level.setBlock(p, s, STIL); }

    static void geluid(ServerLevel level, BlockPos p, SoundEvent s, float volume, float pitch) {
        level.playSound(null, p, s, SoundSource.HOSTILE, volume, pitch);
    }

    static void effect(ServerPlayer p, Holder<MobEffect> e, int ticks, int sterk) {
        p.addEffect(new MobEffectInstance(e, ticks, sterk, false, false, false));
    }

    static void fluister(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
    }

    static float hoekNaar(Vec3 van, Vec3 naar) {
        return (float) Math.toDegrees(Math.atan2(naar.z - van.z, naar.x - van.x)) - 90F;
    }

    static void draai(Mob m, Entity naar) {
        Vec3 d = naar.getEyePosition().subtract(m.getEyePosition());
        float y = hoekNaar(m.position(), naar.position());
        m.setYRot(y);
        m.setYHeadRot(y);
        m.setYBodyRot(y);
        m.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    static boolean kijktNaar(ServerPlayer p, Entity e, double minDot) {
        Vec3 to = e.getEyePosition().subtract(p.getEyePosition());
        return p.getViewVector(1F).dot(to.normalize()) > minDot && p.hasLineOfSight(e);
    }

    static boolean kijktNaar(ServerPlayer p, BlockPos b, double minDot) {
        return p.getViewVector(1F).dot(Vec3.atCenterOf(b).subtract(p.getEyePosition()).normalize()) > minDot;
    }

    static boolean staanbaar(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && level.getFluidState(pos).isEmpty();
    }

    static BlockPos plek(ServerLevel level, double x, double y, double z) {
        BlockPos base = BlockPos.containing(x, y, z);
        if (level.getChunkSource().getChunkNow(base.getX() >> 4, base.getZ() >> 4) == null) return null;
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3, 4, -4, 5, -5, 6, -6, 7, -7, 8, -8}) {
            if (staanbaar(level, base.above(dy))) return base.above(dy);
        }
        return null;
    }

    /** Plek rond de speler: 0 = recht vooruit, 180 = achter je. */
    static BlockPos rondom(ServerPlayer p, double hoek, double afstand) {
        Vec3 dir = Vec3.directionFromRotation(0F, (float) (p.getYRot() + hoek));
        return plek(p.level(), p.getX() + dir.x * afstand, p.getY(), p.getZ() + dir.z * afstand);
    }

    static boolean dak(ServerLevel level, BlockPos p) {
        for (int i = 2; i < 9; i++) if (!level.getBlockState(p.above(i)).isAir()) return true;
        return false;
    }

    /** Alle lege cellen binnen een huis: dak erboven en muren aan vier kanten. */
    static List<BlockPos> binnen(ServerLevel level, int[] box, boolean alleenVloer) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos b : BlockPos.betweenClosed(box[0], box[1], box[2], box[3], box[4], box[5])) {
            if (!level.getBlockState(b).isAir()) continue;
            if (alleenVloer && !staanbaar(level, b)) continue;
            boolean roof = false;
            for (int y = 1; b.getY() + y <= box[4] + 1 && !roof; y++) roof = !level.getBlockState(b.above(y)).isAir();
            if (!roof) continue;
            boolean dicht = true;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                boolean muur = false;
                BlockPos q = b;
                for (int i = 0; i < 16 && !muur; i++) {
                    q = q.relative(d);
                    if (q.getX() < box[0] || q.getX() > box[3] || q.getZ() < box[2] || q.getZ() > box[5]) break;
                    BlockState s = level.getBlockState(q);
                    muur = !s.isAir() && !s.is(BallonMod.BALLON_BLOK.get());
                }
                dicht &= muur;
                if (!dicht) break;
            }
            if (dicht) out.add(b.immutable());
        }
        return out;
    }

    /** Bordje op de grond dat naar de speler wijst. Regels gescheiden door |. */
    static boolean bord(ServerLevel level, BlockPos at, ServerPlayer naar, String text) {
        if (at == null || !level.getBlockState(at).canBeReplaced() || !level.getFluidState(at).isEmpty()) return false;
        float y = hoekNaar(Vec3.atBottomCenterOf(at), naar.position());
        level.setBlockAndUpdate(at, Blocks.DARK_OAK_SIGN.defaultBlockState()
                .setValue(StandingSignBlock.ROTATION, Math.floorMod(Math.round(y / 22.5F), 16)));
        schrijf(level, at, text);
        return true;
    }

    static void muurbord(ServerLevel level, BlockPos at, Direction kijkt, String text) {
        zet(level, at, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, kijkt));
        schrijf(level, at, text);
    }

    static void schrijf(ServerLevel level, BlockPos at, String text) {
        String[] r = text.split("\\|");
        int start = r.length <= 2 ? 1 : 0;
        if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
            sign.updateText(t -> {
                for (int i = 0; i < 4; i++) {
                    int k = i - start;
                    t = t.setMessage(i, Component.literal(k >= 0 && k < r.length ? r[k] : "").withStyle(ChatFormatting.DARK_RED));
                }
                return t.setHasGlowingText(true);
            }, true);
            sign.setWaxed(true);
        }
    }
}
