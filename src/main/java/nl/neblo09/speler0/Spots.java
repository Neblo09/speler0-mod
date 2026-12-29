package nl.neblo09.speler0;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Zoekt een plek waar iemand echt kan staan. */
final class Spots {
    static boolean standable(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && level.getFluidState(pos).isEmpty();
    }

    static BlockPos near(ServerLevel level, double x, double y, double z) {
        BlockPos base = BlockPos.containing(x, y, z);
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3, 4, -4}) {
            BlockPos p = base.above(dy);
            if (standable(level, p)) return p;
        }
        return null;
    }

    /** Schuin voor de speler, zodat je hem ziet verschijnen. */
    static BlockPos beside(ServerLevel level, ServerPlayer player, double distance) {
        for (int angle : new int[] {35, -35, 60, -60, 0, 90, -90, 180}) {
            Vec3 dir = Vec3.directionFromRotation(0F, player.getYRot() + angle);
            BlockPos p = near(level, player.getX() + dir.x * distance, player.getY(), player.getZ() + dir.z * distance);
            if (p != null) return p;
        }
        return player.blockPosition();
    }
}
