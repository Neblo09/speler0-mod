package nl.neblo09.rodeballon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Assenstelsel vanaf een deur: u = naar binnen, v = opzij (rechts), h = omhoog. */
record Frame(BlockPos o, Direction in) {
    BlockPos at(int u, int v, int h) {
        return o.relative(in, u).relative(in.getClockWise(), v).above(h);
    }

    Vec3 vec(double u, double v, double h) {
        Direction r = in.getClockWise();
        return new Vec3(o.getX() + 0.5 + in.getStepX() * u + r.getStepX() * v, o.getY() + h,
                o.getZ() + 0.5 + in.getStepZ() * u + r.getStepZ() * v);
    }

    double u(Vec3 p) { return (p.x - o.getX() - 0.5) * in.getStepX() + (p.z - o.getZ() - 0.5) * in.getStepZ(); }

    double v(Vec3 p) {
        Direction r = in.getClockWise();
        return (p.x - o.getX() - 0.5) * r.getStepX() + (p.z - o.getZ() - 0.5) * r.getStepZ();
    }

    double h(Vec3 p) { return p.y - o.getY(); }
}
