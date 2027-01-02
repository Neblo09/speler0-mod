package nl.neblo09.huizeneter.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import nl.neblo09.huizeneter.Arm;
import nl.neblo09.huizeneter.Dode;
import nl.neblo09.huizeneter.Eter;
import nl.neblo09.huizeneter.HuizeneterMod;

public final class ClientDingen {
    private static float tril, trilOud, rood, roodOud, zwart, zwartOud;

    private static Identifier plaat(String n) { return Identifier.fromNamespaceAndPath(HuizeneterMod.MODID, "textures/entity/" + n + ".png"); }

    private static net.minecraftforge.eventbus.api.bus.BusGroup BUSGROEP;

    /** Bloed krijgt dezelfde tekenlaag als gras, zodat de muur erachter zichtbaar blijft. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void doorzichtig() {
        var bloed = HuizeneterMod.BLOED.get();
        var gras = net.minecraft.world.level.block.Blocks.SHORT_GRASS;
        int n = 0;
        for (var f : net.minecraft.client.renderer.ItemBlockRenderTypes.class.getDeclaredFields()) {
            if (!java.util.Map.class.isAssignableFrom(f.getType())) continue;
            try {
                f.setAccessible(true);
                java.util.Map m = (java.util.Map) f.get(null);
                Object a = m.get(gras), b = m.get(gras.builtInRegistryHolder());
                if (a == null && b == null) continue;
                try {
                    if (a != null) m.put(bloed, a);
                    if (b != null) m.put(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getHolder(bloed).get(), b);
                } catch (UnsupportedOperationException vast) {
                    java.util.Map k = new java.util.HashMap(m);
                    if (a != null) k.put(bloed, a);
                    if (b != null) k.put(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getHolder(bloed).get(), b);
                    f.set(null, k);
                }
                n++;
            } catch (ReflectiveOperationException | RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("huizeneter: tekenlaag {}", f.getName(), e);
            }
        }
        com.mojang.logging.LogUtils.getLogger().info("huizeneter: bloed doorzichtig via {} lijsten", n);
    }

    public static void init(net.minecraftforge.eventbus.api.bus.BusGroup groep) {
        BUSGROEP = groep;
        EntityRenderersEvent.RegisterLayerDefinitions.BUS.addListener(e -> {
            e.registerLayerDefinition(Modellen.ETER, Modellen::eter);
            e.registerLayerDefinition(Modellen.ARM, Modellen::arm);
            e.registerLayerDefinition(Modellen.DODE, Modellen::dode);
        });
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(e -> {
            e.registerEntityRenderer(HuizeneterMod.ETER.get(), EterTekenaar::new);
            e.registerEntityRenderer(HuizeneterMod.ARM.get(), ArmTekenaar::new);
            e.registerEntityRenderer(HuizeneterMod.DODE.get(), DodeTekenaar::new);
            e.registerEntityRenderer(HuizeneterMod.DRAGER.get(), NoopRenderer::new);
        });
        net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent.getBus(BUSGROEP).addListener(e -> e.enqueueWork(ClientDingen::doorzichtig));
        // de wereld trilt bij elke zware klap: hoe dichterbij en harder, hoe erger
        PlaySoundEvent.BUS.addListener((PlaySoundEvent e) -> {
            var s = e.getOriginalSound();
            var p = Minecraft.getInstance().player;
            if (p == null || s == null || !s.getIdentifier().getNamespace().equals(HuizeneterMod.MODID)) return;
            float kracht = switch (s.getIdentifier().getPath()) { case "stap" -> 1.5F; case "inslag" -> 2.4F; case "losrukken" -> 1.9F; case "brul" -> 1.1F; default -> 0; };
            if (kracht == 0) return;
            double ver = Math.sqrt(p.distanceToSqr(s.getX(), s.getY(), s.getZ()));
            tril = Math.min(3.2F, tril + kracht * (float) Math.max(0.25, 1 - ver / 110));
        });
        ViewportEvent.ComputeCameraAngles.BUS.addListener((ViewportEvent.ComputeCameraAngles e) -> {
            var p = Minecraft.getInstance().player;
            if (p == null || tril < 0.01F && trilOud < 0.01F) return;
            float t = p.tickCount + e.getPartialTick(), k = Mth.lerp(e.getPartialTick(), trilOud, tril);
            e.setPitch(e.getPitch() + k * 0.9F * Mth.sin(t * 2.7F));
            e.setYaw(e.getYaw() + k * 0.6F * Mth.sin(t * 3.4F + 1));
            e.setRoll(e.getRoll() + k * 0.8F * Mth.sin(t * 2.1F + 2));
        });
        TickEvent.ClientTickEvent.Post.BUS.addListener((TickEvent.ClientTickEvent.Post e) -> {
            trilOud = tril;
            tril *= 0.87F;
            roodOud = rood;
            zwartOud = zwart;
            var p = Minecraft.getInstance().player;
            boolean over = p != null && p.level().dimension() == Level.OVERWORLD;
            var b = over ? p.level().getBiome(p.blockPosition()) : null;
            rood += ((b != null && b.is(Biomes.CRIMSON_FOREST) ? 1 : 0) - rood) * 0.03F;
            zwart += ((b != null && b.is(Biomes.NETHER_WASTES) ? 1 : 0) - zwart) * 0.04F;
        });
        ViewportEvent.RenderFog.BUS.addListener((ViewportEvent.RenderFog e) -> {
            float r = Mth.lerp(e.getPartialTick(), roodOud, rood), z = Mth.lerp(e.getPartialTick(), zwartOud, zwart), k = Math.max(r, z);
            if (k < 0.01F) return;
            var d = e.getData();
            float begin = z > r ? 26 : 16, eind = z > r ? 100 : 96;
            d.environmentalStart = Mth.lerp(k, Math.min(d.environmentalStart, 200), begin);
            d.environmentalEnd = Mth.lerp(k, Math.min(d.environmentalEnd, 400), eind);
            d.skyEnd = Mth.lerp(k, d.skyEnd, eind);
            d.cloudEnd = Mth.lerp(k, d.cloudEnd, eind);
            var c = e.getColor();
            c.x = Mth.lerp(k, c.x, z > r ? 0.02F : 0.24F);
            c.y = Mth.lerp(k, c.y, z > r ? 0.012F : 0.035F);
            c.z = Mth.lerp(k, c.z, z > r ? 0.015F : 0.045F);
        });
    }

    static final class EterTekenaar extends MobRenderer<Eter, Modellen.EterStaat, Modellen.EterModel> {
        private static final Identifier HUID = plaat("eter");
        private static final RenderType GLOED = RenderTypes.eyes(plaat("eter_gloed"));

        EterTekenaar(EntityRendererProvider.Context c) {
            super(c, new Modellen.EterModel(c.bakeLayer(Modellen.ETER)), 0F);
            addLayer(new EyesLayer<>(this) {
                @Override public RenderType renderType() { return GLOED; }
            });
        }

        @Override public Modellen.EterStaat createRenderState() { return new Modellen.EterStaat(); }
        @Override public Identifier getTextureLocation(Modellen.EterStaat s) { return HUID; }
        @Override protected boolean affectedByCulling(Eter e) { return false; }
        @Override protected int getBlockLightLevel(Eter e, net.minecraft.core.BlockPos p) { return Math.max(8, super.getBlockLightLevel(e, p)); }

        @Override
        public void extractRenderState(Eter e, Modellen.EterStaat s, float deel) {
            super.extractRenderState(e, s, deel);
            for (int i = 0; i < Eter.AANTAL; i++) s.w[i] = Mth.lerp(deel, e.gewichtOud[i], e.gewicht[i]);
            s.loop = Mth.lerp(deel, e.loopOud, e.loop);
            s.kop = Mth.lerp(deel, e.kopOud, e.kop);
            s.sinds = e.sinds + deel;
        }

        @Override protected void scale(Modellen.EterStaat s, PoseStack pose) { pose.scale(6F, 6F, 6F); }
    }

    static final class ArmTekenaar extends MobRenderer<Arm, Modellen.ArmStaat, Modellen.ArmModel> {
        private static final Identifier HUID = plaat("eter");

        ArmTekenaar(EntityRendererProvider.Context c) { super(c, new Modellen.ArmModel(c.bakeLayer(Modellen.ARM)), 0F); }

        @Override public Modellen.ArmStaat createRenderState() { return new Modellen.ArmStaat(); }
        @Override public Identifier getTextureLocation(Modellen.ArmStaat s) { return HUID; }
        @Override protected boolean affectedByCulling(Arm e) { return false; }
        @Override protected int getBlockLightLevel(Arm e, net.minecraft.core.BlockPos p) { return Math.max(8, super.getBlockLightLevel(e, p)); }

        @Override
        public void extractRenderState(Arm e, Modellen.ArmStaat s, float deel) {
            super.extractRenderState(e, s, deel);
            s.greep = Mth.lerp(deel, e.greepOud, e.greep);
            s.maat = e.maat();
        }

        @Override protected void scale(Modellen.ArmStaat s, PoseStack pose) { pose.scale(s.maat, s.maat, s.maat); }
    }

    static final class DodeTekenaar extends MobRenderer<Dode, LivingEntityRenderState, Modellen.DodeModel> {
        private static Identifier huid;

        DodeTekenaar(EntityRendererProvider.Context c) {
            super(c, new Modellen.DodeModel(c.bakeLayer(Modellen.DODE)), 0.3F);
            huid = null;
        }

        @Override public LivingEntityRenderState createRenderState() { return new LivingEntityRenderState(); }
        @Override public Identifier getTextureLocation(LivingEntityRenderState s) { return huid == null ? huid = maak() : huid; }

        @Override
        protected void setupRotations(LivingEntityRenderState s, PoseStack pose, float lijf, float maat) { // plat op zijn rug
            pose.mulPose(Axis.YP.rotationDegrees(180 - lijf));
            pose.translate(0, 0.2, -0.9);
            pose.mulPose(Axis.XP.rotationDegrees(90));
        }

        @Override protected void scale(LivingEntityRenderState s, PoseStack pose) { pose.scale(0.9375F, 0.9375F, 0.9375F); }

        /** gewone villager + kleding + bloed */
        private static Identifier maak() {
            Identifier basis = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");
            var res = Minecraft.getInstance().getResourceManager();
            try (InputStream in = res.open(basis)) {
                NativeImage b = NativeImage.read(in);
                for (Identifier over : new Identifier[] {Identifier.withDefaultNamespace("textures/entity/villager/type/plains.png"), plaat("bloed")}) {
                    try (InputStream ex = res.open(over); NativeImage im = NativeImage.read(ex)) {
                        for (int x = 0; x < 64; x++) for (int y = 0; y < 64; y++) {
                            int px = im.getPixel(x, y);
                            if ((px >>> 24) != 0) b.setPixel(x, y, px);
                        }
                    }
                }
                Identifier id = Identifier.fromNamespaceAndPath(HuizeneterMod.MODID, "dode_villager");
                Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "dode_villager", b));
                return id;
            } catch (IOException e) {
                return basis;
            }
        }
    }
}
