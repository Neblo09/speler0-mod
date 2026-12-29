package nl.neblo09.speler0.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import nl.neblo09.speler0.PlayerZero;
import nl.neblo09.speler0.Speler0Mod;

/** Spelermodel met de standaardskin van het spel, met tanden en bloed eroverheen. */
public class PlayerZeroRenderer extends HumanoidMobRenderer<PlayerZero, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private static final Identifier BASE = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final Identifier OVERLAY = Identifier.fromNamespaceAndPath(Speler0Mod.MODID, "textures/entity/player0_overlay.png");
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath(Speler0Mod.MODID, "player0_skin");
    private static boolean made;

    public PlayerZeroRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        made = false;
    }

    @Override
    public HumanoidRenderState createRenderState() {
        return new HumanoidRenderState();
    }

    @Override
    public Identifier getTextureLocation(HumanoidRenderState state) {
        if (!made) {
            made = makeSkin();
        }
        return made ? SKIN : BASE;
    }

    private static boolean makeSkin() {
        var resources = Minecraft.getInstance().getResourceManager();
        try (InputStream a = resources.open(BASE); InputStream b = resources.open(OVERLAY)) {
            NativeImage skin = NativeImage.read(a);
            try (NativeImage overlay = NativeImage.read(b)) {
                for (int x = 0; x < 64; x++) {
                    for (int y = 0; y < 64; y++) {
                        int pixel = overlay.getPixel(x, y);
                        if ((pixel >>> 24) != 0) skin.setPixel(x, y, pixel);
                    }
                }
            }
            Minecraft.getInstance().getTextureManager().register(SKIN, new DynamicTexture(() -> "player0_skin", skin));
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }
}
