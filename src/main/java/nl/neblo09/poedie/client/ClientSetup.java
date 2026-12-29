package nl.neblo09.poedie.client;

import net.minecraftforge.client.event.EntityRenderersEvent;
import nl.neblo09.poedie.PoedieMod;

public final class ClientSetup {
    public static void init() {
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(
                e -> e.registerEntityRenderer(PoedieMod.DING.get(), DingRenderer::new));
    }
}
