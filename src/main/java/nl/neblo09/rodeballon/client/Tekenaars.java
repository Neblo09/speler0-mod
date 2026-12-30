package nl.neblo09.rodeballon.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import nl.neblo09.rodeballon.Ballon;
import nl.neblo09.rodeballon.BallonMod;
import nl.neblo09.rodeballon.BallonVillager;
import nl.neblo09.rodeballon.Stalker;

final class Tekenaars {
    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(BallonMod.MODID, "textures/entity/" + name + ".png");
    }

    static final class Jarige extends MobRenderer<BallonVillager, Modellen.JarigeStaat, Modellen.JarigeModel> {
        private static final Identifier SKIN = texture("ballon_villager");
        private static final RenderType OGEN = RenderTypes.eyes(texture("ballon_villager_ogen"));

        Jarige(EntityRendererProvider.Context c) {
            super(c, new Modellen.JarigeModel(c.bakeLayer(Modellen.JARIGE)), 0.5F);
            addLayer(new EyesLayer<>(this) {
                @Override
                public RenderType renderType() { return OGEN; }
            });
        }

        @Override public Modellen.JarigeStaat createRenderState() { return new Modellen.JarigeStaat(); }
        @Override public Identifier getTextureLocation(Modellen.JarigeStaat s) { return SKIN; }

        @Override
        public void extractRenderState(BallonVillager v, Modellen.JarigeStaat s, float partial) {
            super.extractRenderState(v, s, partial);
            s.modus = v.modus();
            s.pitch = Mth.lerp(partial, v.pitch[1], v.pitch[0]);
            s.yaw = Mth.lerp(partial, v.yaw[1], v.yaw[0]);
            s.mond = Mth.lerp(partial, v.mond[1], v.mond[0]);
            s.volg = Mth.lerp(partial, v.volg[1], v.volg[0]);
        }

        @Override
        protected void scale(Modellen.JarigeStaat s, PoseStack pose) {
            if (s.modus == BallonVillager.JAGER) pose.scale(1.2F, 1.3F, 1.2F);
        }
    }

    static final class Volger extends MobRenderer<Stalker, Modellen.VolgerStaat, Modellen.VolgerModel> {
        private static final Map<String, Identifier> SKINS = new HashMap<>();

        Volger(EntityRendererProvider.Context c) {
            super(c, new Modellen.VolgerModel(c.bakeLayer(Modellen.STALKER)), 0.5F);
            SKINS.clear();
        }

        @Override public Modellen.VolgerStaat createRenderState() { return new Modellen.VolgerStaat(); }
        @Override public Identifier getTextureLocation(Modellen.VolgerStaat s) { return SKINS.computeIfAbsent(s.soort, Volger::maak); }

        @Override
        public void extractRenderState(Stalker v, Modellen.VolgerStaat s, float partial) {
            super.extractRenderState(v, s, partial);
            s.soort = v.soort();
        }

        @Override
        protected void scale(Modellen.VolgerStaat s, PoseStack pose) {
            pose.scale(0.9375F, 0.9375F, 0.9375F);
        }

        /** Gewone villager + kleding van het biome + ogen die niet kloppen. */
        private static Identifier maak(String soort) {
            Identifier base = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");
            var resources = Minecraft.getInstance().getResourceManager();
            try (InputStream in = resources.open(base)) {
                NativeImage skin = NativeImage.read(in);
                for (Identifier over : new Identifier[] {
                        Identifier.withDefaultNamespace("textures/entity/villager/type/" + soort + ".png"), texture("stalker_ogen")}) {
                    try (InputStream extra = resources.open(over); NativeImage image = NativeImage.read(extra)) {
                        for (int x = 0; x < 64; x++) {
                            for (int y = 0; y < 64; y++) {
                                int pixel = image.getPixel(x, y);
                                if ((pixel >>> 24) != 0) skin.setPixel(x, y, pixel);
                            }
                        }
                    }
                }
                Identifier id = Identifier.fromNamespaceAndPath(BallonMod.MODID, "stalker_" + soort);
                Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "stalker_" + soort, skin));
                return id;
            } catch (IOException e) {
                return base;
            }
        }
    }

    static final class Zwever extends MobRenderer<Ballon, LivingEntityRenderState, Modellen.BallonModel> {
        private static final Identifier SKIN = texture("ballon");

        Zwever(EntityRendererProvider.Context c) {
            super(c, new Modellen.BallonModel(c.bakeLayer(Modellen.BALLON)), 0.25F);
        }

        @Override public LivingEntityRenderState createRenderState() { return new LivingEntityRenderState(); }
        @Override public Identifier getTextureLocation(LivingEntityRenderState s) { return SKIN; }
    }
}
