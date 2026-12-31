package nl.neblo09.escaperoom;

import java.util.function.Consumer;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(EscapeMod.MODID)
public final class EscapeMod {
    public static final String MODID = "escaperoom";

    public EscapeMod(FMLJavaModLoadingContext context) {
        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> Spel.tick(e.server()));
        Consumer<ServerStartedEvent> start = e -> Spel.serverStart(e.getServer());
        ServerStartedEvent.BUS.addListener(start);
        Consumer<ServerStoppingEvent> stop = e -> Spel.meteenStoppen();
        ServerStoppingEvent.BUS.addListener(stop);
        Consumer<PlayerEvent.PlayerLoggedInEvent> in = e -> { if (e.getEntity() instanceof ServerPlayer p) Spel.erbij(p); };
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(in);
        Consumer<PlayerEvent.PlayerLoggedOutEvent> uit = e -> { if (e.getEntity() instanceof ServerPlayer p) Spel.weg(p); };
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(uit);
        Consumer<RegisterCommandsEvent> commandos = e -> e.getDispatcher().register(Commands.literal("escaperoom")
                .then(Commands.literal("stop").executes(c -> { Spel.meteenStoppen(); return 1; })));
        RegisterCommandsEvent.BUS.addListener(commandos);
        if (Proef.AAN) Proef.init();
    }
}
