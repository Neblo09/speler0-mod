package nl.neblo09.poedie.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import nl.neblo09.poedie.Ding;
import nl.neblo09.poedie.PoedieMod;

/** Pakt de echte skin van de speler en vervormt hem: lang, scheef hoofd, lange armen, zwarte ogen. */
public class DingRenderer extends HumanoidMobRenderer<Ding, DingRenderer.State, DingRenderer.Model> {
    public static class State extends HumanoidRenderState {
        public String victim = "";
    }

    public static class Model extends HumanoidModel<State> {
        public Model(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            float twitch = (int) (state.ageInTicks / 3) % 17 == 0 ? 0.5F : 0F;
            head.zRot = 0.45F + twitch;
            rightArm.yScale = 1.6F;
            leftArm.yScale = 1.6F;
            rightArm.xScale = 0.7F;
            leftArm.xScale = 0.7F;
            body.xScale = 0.85F;
        }
    }

    private static final Identifier DEFAULT = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private final Map<Identifier, Identifier> made = new HashMap<>();

    public DingRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Ding entity, State state, float partial) {
        super.extractRenderState(entity, state, partial);
        state.victim = entity.victimName();
    }

    @Override
    protected void scale(State state, PoseStack pose) {
        pose.scale(0.95F, 1.45F, 0.95F);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(state.victim);
        Identifier skin = info == null ? DEFAULT : info.getSkin().body().texturePath();
        Identifier done = made.get(skin);
        if (done == null) {
            done = distort(skin);
            if (done == null) return skin; // nog aan het laden
            made.put(skin, done);
        }
        return done;
    }

    private Identifier distort(Identifier skin) {
        NativeImage copy = copyOf(skin);
        if (copy == null) return null;
        int w = copy.getWidth(), h = copy.getHeight();
        if (w < 64 || h < 64) return null;
        // alles bleker en donkerder
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int c = copy.getPixel(x, y);
                int a = c >>> 24, r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                int grey = (r + g + b) / 3;
                r = (r + grey) * 2 / 5;
                g = (g + grey) * 2 / 6;
                b = (b + grey) * 2 / 6;
                if ((x * 7 + y * 13) % 29 == 0) { r = 70; g = 0; b = 0; }
                copy.setPixel(x, y, a << 24 | r << 16 | g << 8 | b);
            }
        }
        // hoed-laag van het gezicht weg, dan lege ogen en een veel te brede mond
        paint(copy, 40, 8, 8, 8, 0);
        int black = 0xFF050505, white = 0xFFEDE8D8;
        paint(copy, 9, 10, 2, 3, black);
        paint(copy, 13, 10, 2, 3, black);
        paint(copy, 9, 11, 1, 1, white);
        paint(copy, 14, 11, 1, 1, white);
        paint(copy, 8, 13, 8, 3, black);
        for (int x = 8; x < 16; x += 2) paint(copy, x, 13, 1, 1, white);
        for (int x = 9; x < 16; x += 2) paint(copy, x, 15, 1, 1, white);
        Identifier id = Identifier.fromNamespaceAndPath(PoedieMod.MODID, "ding/" + made.size());
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "poedie_ding", copy));
        return id;
    }

    private static void paint(NativeImage image, int x, int y, int w, int h, int colour) {
        for (int i = x; i < x + w; i++) for (int j = y; j < y + h; j++) image.setPixel(i, j, colour);
    }

    private static NativeImage copyOf(Identifier skin) {
        var minecraft = Minecraft.getInstance();
        var resource = minecraft.getResourceManager().getResource(skin);
        if (resource.isPresent()) {
            try (InputStream in = resource.get().open()) {
                return NativeImage.read(in);
            } catch (java.io.IOException e) {
                return null;
            }
        }
        AbstractTexture texture = minecraft.getTextureManager().getTexture(skin);
        if (texture instanceof DynamicTexture dynamic && dynamic.getPixels() != null) {
            NativeImage source = dynamic.getPixels();
            NativeImage copy = new NativeImage(source.getWidth(), source.getHeight(), false);
            copy.copyFrom(source);
            return copy;
        }
        return null;
    }
}
