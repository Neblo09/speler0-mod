package nl.neblo09.halfhp;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.slf4j.LoggerFactory;

/** Alleen actief op de testserver (-Dhalfhp.test). */
final class SelfTest {
    static void register() {
        if (System.getProperty("halfhp.test") == null) return;
        ServerLifecycleEvents.SERVER_STARTED.register(SelfTest::run);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel level, String name) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(profile, false));
        player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        return player;
    }

    private static void run(MinecraftServer server) {
        ServerLevel level = server.overworld();
        ServerPlayer on = player(server, level, "aan");
        ServerPlayer off = player(server, level, "uit");
        HalfHP.toggle(on);
        var sources = level.damageSources();
        for (var source : new net.minecraft.world.damagesource.DamageSource[] {sources.lava(), sources.playerAttack(off), sources.fall()}) {
            boolean hurt = on.hurtServer(level, source, 1000F);
            LoggerFactory.getLogger("halfhp").info("TEST aan {} geraakt={} hp={} dood={}", source.getMsgId(), hurt, on.getHealth(), on.isDeadOrDying());
        }
        off.hurtServer(level, sources.lava(), 1000F);
        LoggerFactory.getLogger("halfhp").info("TEST uit hp={} dood={}", off.getHealth(), off.isDeadOrDying());
    }
}
