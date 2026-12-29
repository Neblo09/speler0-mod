package nl.neblo09.speler0.client;

import net.minecraftforge.client.event.EntityRenderersEvent;
import nl.neblo09.speler0.Speler0Mod;

public final class ClientSetup {
    public static void init() {
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(
                e -> e.registerEntityRenderer(Speler0Mod.PLAYER_ZERO.get(), PlayerZeroRenderer::new));
    }
}
