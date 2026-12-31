package nl.neblo09.escaperoom;

import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Alleen voor de test: ziet de speler zelf ook de oude wereld terug? */
final class ProefClient {
    static int anders(Map<BlockPos, BlockState> eerst) {
        var w = Minecraft.getInstance().level;
        int n = 0;
        for (var e : eerst.entrySet()) if (!w.getBlockState(e.getKey()).equals(e.getValue())) n++;
        return n;
    }
}
