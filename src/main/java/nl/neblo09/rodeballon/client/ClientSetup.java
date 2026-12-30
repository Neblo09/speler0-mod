package nl.neblo09.rodeballon.client;

import net.minecraftforge.client.event.EntityRenderersEvent;
import nl.neblo09.rodeballon.BallonMod;

public final class ClientSetup {
    public static void init() {
        EntityRenderersEvent.RegisterLayerDefinitions.BUS.addListener(e -> {
            e.registerLayerDefinition(Modellen.JARIGE, Modellen::jarige);
            e.registerLayerDefinition(Modellen.STALKER, Modellen::stalker);
            e.registerLayerDefinition(Modellen.BALLON, Modellen::ballon);
        });
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(e -> {
            e.registerEntityRenderer(BallonMod.VILLAGER.get(), Tekenaars.Jarige::new);
            e.registerEntityRenderer(BallonMod.STALKER.get(), Tekenaars.Volger::new);
            e.registerEntityRenderer(BallonMod.BALLON.get(), Tekenaars.Zwever::new);
        });
    }
}
