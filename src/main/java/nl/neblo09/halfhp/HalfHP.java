package nl.neblo09.halfhp;

import com.mojang.brigadier.Command;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class HalfHP implements ModInitializer {
    /** Spelers met bescherming aan. Na een herstart staat alles weer uit. */
    public static final Set<UUID> PROTECTED = new HashSet<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                Commands.literal("halfhp")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> {
                            toggle(context.getSource().getPlayerOrException());
                            return Command.SINGLE_SUCCESS;
                        })));
        SelfTest.register();
    }

    static void toggle(ServerPlayer player) {
        if (PROTECTED.remove(player.getUUID())) {
            player.sendSystemMessage(Component.literal("§cJe bent niet langer beschermd!"));
        } else {
            PROTECTED.add(player.getUUID());
            player.sendSystemMessage(Component.literal("§aJe kunt niet onder een half hart komen!"));
        }
    }
}
