package nl.neblo09.poedie;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

final class Spots {
    static boolean standable(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && level.getFluidState(pos).isEmpty();
    }

    /** Plek rond de speler: hoek 0 = recht vooruit, 180 = achter. null als er niks is. */
    static BlockPos around(ServerPlayer player, double angle, double distance) {
        ServerLevel level = player.level();
        Vec3 dir = Vec3.directionFromRotation(0F, (float) (player.getYRot() + angle));
        BlockPos base = BlockPos.containing(player.getX() + dir.x * distance, player.getY(), player.getZ() + dir.z * distance);
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3, 4, -4, 5, -5, 6, -6}) {
            if (standable(level, base.above(dy))) return base.above(dy);
        }
        return null;
    }
}
