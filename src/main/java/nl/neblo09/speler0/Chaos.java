package nl.neblo09.speler0;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Het "nee"-einde: bomen en hout vliegen in de fik en het gras glitcht. */
final class Chaos {
    private static ServerLevel level;
    private static int ticks;
    private static final List<BlockPos> burn = new ArrayList<>();
    private static final List<BlockPos> grass = new ArrayList<>();
    private static final Map<BlockPos, BlockState> original = new LinkedHashMap<>();

    static void start(ServerLevel where, BlockPos center) {
        if (level != null) return;
        level = where;
        ticks = 0;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-24, -6, -24), center.offset(24, 16, 24))) {
            BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.PLANKS)) burn.add(p.immutable());
            else if (s.is(Blocks.GRASS_BLOCK) && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) {
                grass.add(p.immutable());
            }
        }
        Collections.shuffle(burn);
        Collections.shuffle(grass);
    }

    static void tick() {
        if (level == null) return;
        ticks++;
        // vuur, verspreid over een paar seconden
        for (int i = 0; i < 12 && !burn.isEmpty(); i++) ignite(burn.remove(burn.size() - 1));
        if (ticks % 4 == 0 && !grass.isEmpty()) glitch();
        if (ticks > 20 * 75) stop();
    }

    private static void ignite(BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (level.getBlockState(n).isAir() && BaseFireBlock.canBePlacedAt(level, n, Direction.UP)) {
                level.setBlockAndUpdate(n, BaseFireBlock.getState(level, n));
                return;
            }
        }
    }

    private static void glitch() {
        BlockState[] looks = {
                Blocks.MAGENTA_CONCRETE.defaultBlockState(), Blocks.BLACK_CONCRETE.defaultBlockState(),
                Blocks.NETHERRACK.defaultBlockState(), Blocks.CRYING_OBSIDIAN.defaultBlockState(),
                Blocks.BEDROCK.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState()
        };
        var random = level.getRandom();
        for (int i = 0; i < 45; i++) {
            BlockPos p = grass.get(random.nextInt(grass.size()));
            original.putIfAbsent(p, level.getBlockState(p));
            level.setBlock(p, looks[random.nextInt(looks.length)], Block.UPDATE_CLIENTS);
        }
        if (ticks % 16 == 0) {
            level.playSound(null, grass.get(random.nextInt(grass.size())), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1F, 0.3F);
        }
    }

    /** Zet het gras weer terug. */
    static void stop() {
        if (level == null) return;
        original.forEach((p, s) -> level.setBlock(p, s, Block.UPDATE_CLIENTS));
        original.clear();
        burn.clear();
        grass.clear();
        level = null;
    }
}
