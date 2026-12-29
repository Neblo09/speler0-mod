package nl.neblo09.speler0;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.level.BlockEvent;

/** Bedrockpilaar van 3 -> 10 seconden wachten -> Player 0 komt binnen. */
public final class Summoning {
    private record Pending(ServerLevel level, BlockPos pos, UUID player, int[] ticks) {}

    private static final List<Pending> PENDING = new ArrayList<>();

    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!event.getPlacedBlock().is(Blocks.BEDROCK)) return;
        BlockPos pos = event.getPos().immutable();
        if (!isPillar(level, pos) || find(level.getServer()) != null || !PENDING.isEmpty()) return;
        PENDING.add(new Pending(level, pos, player.getUUID(), new int[] {200}));
    }

    private static boolean isPillar(ServerLevel level, BlockPos pos) {
        int height = 1;
        for (BlockPos p = pos.below(); level.getBlockState(p).is(Blocks.BEDROCK) && height < 3; p = p.below()) height++;
        for (BlockPos p = pos.above(); level.getBlockState(p).is(Blocks.BEDROCK) && height < 3; p = p.above()) height++;
        return height >= 3;
    }

    static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) return;
        Pending p = PENDING.get(0);
        if (--p.ticks()[0] > 0) return;
        PENDING.clear();
        ServerPlayer player = server.getPlayerList().getPlayer(p.player());
        if (player == null || !isPillar(p.level(), p.pos())) return;
        spawn(player);
    }

    private static void spawn(ServerPlayer player) {
        ServerLevel level = player.level();
        PlayerZero zero = Speler0Mod.PLAYER_ZERO.get().create(level, EntitySpawnReason.EVENT);
        if (zero == null) return;
        BlockPos spot = Spots.beside(level, player, 4);
        zero.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYRot() + 180F, 0F);
        zero.arrive(player);
        level.addFreshEntity(zero);
        broadcast(level.getServer(), Component.literal("Player 0 joined the game").withStyle(ChatFormatting.YELLOW));
    }

    static void broadcast(MinecraftServer server, Component message) {
        server.getPlayerList().broadcastSystemMessage(message, false);
    }

    static PlayerZero find(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof PlayerZero zero && zero.isAlive()) return zero;
            }
        }
        return null;
    }

    static void remove(MinecraftServer server) {
        PENDING.clear();
        Chaos.stop();
        PlayerZero zero = find(server);
        if (zero != null) {
            zero.discard();
            broadcast(server, Component.literal("Player 0 left the game").withStyle(ChatFormatting.YELLOW));
        }
    }
}
