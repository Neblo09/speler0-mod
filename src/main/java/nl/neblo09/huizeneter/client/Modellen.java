package nl.neblo09.huizeneter.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import nl.neblo09.huizeneter.Eter;
import nl.neblo09.huizeneter.HuizeneterMod;

final class Modellen {
    static final ModelLayerLocation ETER = laag("eter"), ARM = laag("arm"), DODE = laag("dode");

    private static ModelLayerLocation laag(String n) { return new ModelLayerLocation(Identifier.fromNamespaceAndPath(HuizeneterMod.MODID, n), "main"); }
    private static CubeListBuilder uv(int u, int v) { return CubeListBuilder.create().texOffs(u, v); }
    private static PartPose om(float x, float y, float z, float rx, float ry, float rz) { return PartPose.offsetAndRotation(x, y, z, rx, ry, rz); }

    private static final int NAGEL = 192, TAND_V = 24, MOND_V = 48, KAS_V = 88, OOG_V = 112, PLANK_V = 128, STEEN_V = 168;

    /** Vinger van drie kootjes met een bleke nagel, hangt naar beneden. */
    private static void vinger(PartDefinition aan, String naam, float x, float y, float z, float dik, float len, float draai, int u) {
        float h = dik / 2;
        PartDefinition a = aan.addOrReplaceChild(naam, uv(u, 200).addBox(-h, -0.5F, -h, dik, len, dik), om(x, y, z, 0, draai, 0));
        PartDefinition b = a.addOrReplaceChild("b", uv(u + 20, 200).addBox(-h * 0.92F, -0.6F, -h * 0.92F, dik * 0.92F, len, dik * 0.92F), PartPose.offset(0, len - 0.6F, 0));
        PartDefinition c = b.addOrReplaceChild("c", uv(u + 40, 200).addBox(-h * 0.8F, -0.5F, -h * 0.8F, dik * 0.8F, len * 0.7F, dik * 0.8F), PartPose.offset(0, len - 0.6F, 0));
        c.addOrReplaceChild("nagel", uv(NAGEL, 0).addBox(-h * 0.5F, 0, -h * 0.5F, dik * 0.5F, len * 0.55F, dik * 0.5F), PartPose.offset(0, len * 0.66F, 0));
    }

    // ---------------- de hand uit de lucht ----------------
    static LayerDefinition arm() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition hand = root.addOrReplaceChild("hand", uv(0, 0).addBox(-7.5F, -5, -5, 15, 5, 10).texOffs(0, 20).addBox(-5.5F, -8, -4, 11, 4, 8), PartPose.offset(0, 24, 0));
        for (int i = 0; i < 4; i++) vinger(hand, "v" + i, -5.7F + i * 3.8F, -2.5F, 4, 3.3F, i == 0 || i == 3 ? 6.2F : 7.2F, 0, i * 9);
        vinger(hand, "duim", 1.5F, -2.5F, -4, 4, 6.5F, Mth.PI, 50);
        PartDefinition vorig = root.addOrReplaceChild("pols", uv(40, 40).addBox(-4, -13, -3.5F, 8, 14, 7), PartPose.offset(0, 17, 0));
        float dik = 8.5F;
        for (int i = 0; i < 9; i++) { // elleboog, onderarm, bovenarm ... de wolken in
            vorig = vorig.addOrReplaceChild("s" + i, uv((i * 37) % 120, 60 + (i * 23) % 70).addBox(-dik / 2, -23, -dik / 2, dik, 24, dik), om(0, i == 0 ? -12 : -22, 0, (i % 3 - 1) * 0.07F, i * 0.5F, (i % 2 == 0 ? 0.06F : -0.07F)));
            dik += i < 4 ? 1.1F : 0.6F;
        }
        return LayerDefinition.create(mesh, 256, 256);
    }

    static final class ArmStaat extends LivingEntityRenderState { float greep, maat = 10; }

    static final class ArmModel extends EntityModel<ArmStaat> {
        private final ModelPart[] v = new ModelPart[5];
        private final ModelPart pols, hand;

        ArmModel(ModelPart root) {
            super(root);
            hand = root.getChild("hand");
            pols = root.getChild("pols");
            for (int i = 0; i < 4; i++) v[i] = hand.getChild("v" + i);
            v[4] = hand.getChild("duim");
        }

        @Override
        public void setupAnim(ArmStaat s) {
            super.setupAnim(s);
            float g = s.greep, t = s.ageInTicks;
            for (int i = 0; i < 5; i++) {
                float w = 0.07F * Mth.sin(t * 0.17F + i * 1.3F) * (1 - g * 0.7F);
                v[i].xRot = Mth.lerp(g, 1.35F, 0.78F) + w;
                v[i].getChild("b").xRot = Mth.lerp(g, -0.55F, -0.86F) + w;
                v[i].getChild("b").getChild("c").xRot = Mth.lerp(g, -0.45F, -0.6F) + w;
                if (i < 4) v[i].zRot = (i - 1.5F) * Mth.lerp(g, -0.16F, -0.03F);
            }
            pols.zRot = 0.04F * Mth.sin(t * 0.06F);
            pols.xRot = 0.04F * Mth.cos(t * 0.05F);
        }
    }

    // ---------------- het hele monster: 64 pixels hoog ----------------
    static LayerDefinition eter() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot().addOrReplaceChild("lijf", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition romp = root.addOrReplaceChild("romp", uv(0, 0).addBox(-6, -11, -4, 12, 13, 8).texOffs(0, 24).addBox(-9.5F, -24, -6, 19, 15, 12)
                .texOffs(70, 0).addBox(-7, -27, -4.5F, 14, 4, 9), PartPose.offset(0, -2, 0));
        // ruggengraat en resten van huizen die in zijn rug zijn blijven steken
        for (int i = 0; i < 6; i++) romp.addOrReplaceChild("rug" + i, uv(NAGEL, 4).addBox(-0.8F, -1, 0, 1.6F, 2, 3.2F), om(0, -3 - i * 3.8F, i < 2 ? 3 : 5, -0.5F, 0, 0));
        romp.addOrReplaceChild("plank1", uv(NAGEL, PLANK_V).addBox(-1.5F, -11, -0.5F, 3, 13, 1), om(5.5F, -21, 5, -0.7F, 0.4F, 0.35F));
        romp.addOrReplaceChild("plank2", uv(NAGEL + 10, PLANK_V).addBox(-1.5F, -8, -0.5F, 3, 10, 1), om(-6, -18, 5.5F, -0.9F, -0.3F, -0.4F));
        romp.addOrReplaceChild("plank3", uv(NAGEL + 20, PLANK_V).addBox(-1, -7, -0.5F, 2, 9, 1), om(-2.5F, -11, 4, -1.1F, 0.2F, -0.15F));
        romp.addOrReplaceChild("schoorsteen", uv(NAGEL, STEEN_V).addBox(-2, -8, -2, 4, 10, 4), om(-4.5F, -24, 2.5F, -0.35F, 0.3F, -0.3F));
        // ribben
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 4; i++)
            romp.addOrReplaceChild("rib" + k + i, uv(110, 60 + i * 8).addBox(k < 0 ? -7 : 0, -0.6F, -0.6F, 7, 1.3F, 1.3F), om(k * 1.2F, -21 + i * 2.9F, -6.1F, 0, k * 0.18F, k * 0.24F));

        PartDefinition nek = romp.addOrReplaceChild("nek", uv(70, 20).addBox(-3.5F, -7, -3.5F, 7, 9, 7), PartPose.offset(0, -25, -2));
        PartDefinition kop = nek.addOrReplaceChild("kop", uv(0, 60).addBox(-8.5F, -11, -12, 17, 11, 16).texOffs(70, 40).addBox(-7, -13, -9, 14, 3, 12)
                .texOffs(NAGEL, MOND_V).addBox(-7.5F, -0.6F, -11, 15, 1, 14), PartPose.offset(0, -6, -1));
        // diepe ogen: twee grote, vier kleine
        float[][] o = {{-4.6F, -6.4F, 3.6F}, {4.6F, -6.4F, 3.6F}, {-1.5F, -8.6F, 1.5F}, {1.9F, -9, 1.3F}, {-7, -3, 1.3F}, {7, -3.4F, 1.5F}};
        for (int i = 0; i < o.length; i++) {
            float q = o[i][2];
            kop.addOrReplaceChild("kas" + i, uv(NAGEL, KAS_V).addBox(-q / 2, -q / 2, -0.2F, q, q, 1), PartPose.offset(o[i][0], o[i][1], -12.1F));
            float p = i < 2 ? 1.3F : q * 0.55F;
            kop.addOrReplaceChild("oog" + i, uv(NAGEL, OOG_V).addBox(-p / 2, -p / 2, -0.2F, p, p, 0.6F), PartPose.offset(o[i][0], o[i][1], -12.4F));
        }
        kop.addOrReplaceChild("wenkbrauw_r", uv(120, 20).addBox(-3.4F, -1, -1, 6.8F, 2, 2), om(-4.8F, -9, -12, 0, 0, 0.3F));
        kop.addOrReplaceChild("wenkbrauw_l", uv(120, 26).addBox(-3.4F, -1, -1, 6.8F, 2, 2), om(4.8F, -9, -12, 0, 0, -0.3F));
        kop.addOrReplaceChild("hoorn_r", uv(130, 100).addBox(-1.2F, -7, -1.2F, 2.4F, 8, 2.4F), om(-7, -11, 0, -0.5F, 0, -0.5F));
        kop.addOrReplaceChild("hoorn_l", uv(130, 100).addBox(-1.2F, -5, -1.2F, 2.4F, 6, 2.4F), om(7, -11, 0, -0.4F, 0, 0.6F));
        PartDefinition kaak = kop.addOrReplaceChild("kaak", uv(0, 90).addBox(-8, 0, -13, 16, 4, 15).texOffs(NAGEL, MOND_V + 16).addBox(-7, -0.3F, -12, 14, 1, 13)
                .texOffs(60, 110).addBox(-5, 3.5F, -11, 10, 2.5F, 11), PartPose.offset(0, 0.4F, 1));
        for (int i = 0; i < 7; i++) {
            float x = -6.6F + i * 2.2F, h = 2.2F + (i * 7 % 3) * 0.9F;
            kop.addOrReplaceChild("tand" + i, uv(NAGEL + i * 6, TAND_V).addBox(-0.75F, 0, -0.75F, 1.5F, h, 1.5F), om(x, -0.3F, -11.2F, 0, 0, (i % 2 - 0.5F) * 0.2F));
            kaak.addOrReplaceChild("tand" + i, uv(NAGEL + i * 6, TAND_V).addBox(-0.7F, -h, -0.7F, 1.4F, h, 1.4F), om(x + 0.9F, 0.3F, -12.2F, 0, 0, (i % 2 - 0.5F) * -0.24F));
        }
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 3; i++) kop.addOrReplaceChild("zij" + k + i, uv(NAGEL + i * 6, TAND_V).addBox(-0.7F, 0, -0.7F, 1.4F, 2.3F, 1.4F), PartPose.offset(k * 7.4F, -0.3F, -8 + i * 3));
        kaak.addOrReplaceChild("hap", uv(NAGEL + 30, PLANK_V).addBox(-3, -0.5F, -0.5F, 6, 1, 1), om(3, -0.6F, -10, 0, 0.5F, 0.3F));

        for (int k = -1; k <= 1; k += 2) {
            String z = k < 0 ? "r" : "l";
            PartDefinition boven = romp.addOrReplaceChild("arm_" + z, uv(0, 115).addBox(-3.2F, -2.5F, -3.2F, 6.4F, 19, 6.4F).texOffs(90, 90).addBox(-4, -4, -4, 8, 7, 8), PartPose.offset(k * 12, -22, 0));
            PartDefinition onder = boven.addOrReplaceChild("onder", uv(30, 115).addBox(-3.6F, -1, -3.6F, 7.2F, 21, 7.2F), PartPose.offset(0, 15.5F, 0));
            PartDefinition hand = onder.addOrReplaceChild("hand", uv(90, 110).addBox(-4.5F, -0.5F, -2.2F, 9, 6, 4.4F), PartPose.offset(0, 19.5F, 0));
            for (int i = 0; i < 4; i++) vinger(hand, "v" + i, -3.5F + i * 2.3F, 5, 0, 1.9F, i == 0 || i == 3 ? 3.8F : 4.5F, Mth.PI, i * 9);
            vinger(hand, "duim", -k * 4.4F, 1.5F, 0, 2.2F, 3.4F, Mth.PI / 2 * k, 50);

            PartDefinition dij = root.addOrReplaceChild("been_" + z, uv(60, 130).addBox(-4, -2, -4, 8, 15, 8), PartPose.offset(k * 5.5F, -2, 0));
            PartDefinition scheen = dij.addOrReplaceChild("scheen", uv(100, 130).addBox(-3.2F, -1, -3.2F, 6.4F, 14, 6.4F), PartPose.offset(0, 12, 0));
            PartDefinition voet = scheen.addOrReplaceChild("voet", uv(0, 150).addBox(-4, -0.5F, -8, 8, 3.2F, 11), PartPose.offset(0, 12, 0));
            for (int i = 0; i < 4; i++) {
                voet.addOrReplaceChild("teen" + i, uv(40 + i * 9, 160).addBox(-0.9F, -1, -3.6F, 1.8F, 2.2F, 4), PartPose.offset(-3 + i * 2, 1.5F, -7.6F));
                voet.addOrReplaceChild("nagel" + i, uv(NAGEL, 8).addBox(-0.5F, -0.4F, -2, 1, 1.2F, 2), PartPose.offset(-3 + i * 2, 1.5F, -11));
            }
        }
        return LayerDefinition.create(mesh, 256, 256);
    }

    static final class EterStaat extends LivingEntityRenderState {
        final float[] w = new float[Eter.AANTAL];
        float loop, kop, sinds;
    }

    private static final int ROMP = 0, NEK = 1, KOPX = 2, KAAK = 3, ARX = 4, ARZ = 5, ORX = 6, ALX = 7, ALZ = 8, OLX = 9, BRX = 10, SRX = 11, BLX = 12, SLX = 13, Y = 14, GREEP = 15, KOPZ = 16, KOPY = 17, N = 18;

    /** Alle gewrichtshoeken voor één houding. Armen: negatief = naar voren. */
    private static void houding(int h, EterStaat s, float[] p) {
        float t = s.ageInTicks, adem = Mth.sin(t * 0.07F);
        java.util.Arrays.fill(p, 0);
        p[ROMP] = 0.5F + adem * 0.03F; // gebogen rug
        p[NEK] = 0.25F;
        p[KOPX] = -0.7F - adem * 0.02F;
        p[KAAK] = 0.18F + adem * 0.06F;
        p[ARX] = p[ALX] = -0.65F + adem * 0.04F;
        p[ARZ] = 0.22F;
        p[ALZ] = -0.22F;
        p[ORX] = p[OLX] = -0.3F;
        p[BRX] = p[BLX] = -0.45F;
        p[SRX] = p[SLX] = 0.75F;
        p[GREEP] = 0.35F + adem * 0.1F;
        switch (h) {
            case Eter.LOOPT -> {
                float f = s.loop * 0.28F, k = Mth.sin(f);
                p[BRX] = -0.45F + k * 0.55F;
                p[BLX] = -0.45F - k * 0.55F;
                p[SRX] = 0.75F + Math.max(0, Mth.cos(f)) * 0.5F;
                p[SLX] = 0.75F + Math.max(0, -Mth.cos(f)) * 0.5F;
                p[ARX] -= k * 0.45F;
                p[ALX] += k * 0.45F;
                p[Y] = Math.abs(Mth.cos(f)) * 1.2F;
            }
            case Eter.RENT -> { // op handen en voeten
                float f = s.loop * 0.2F, k = Mth.sin(f), c = Mth.cos(f);
                p[ROMP] = 1.15F + c * 0.1F;
                p[NEK] = -0.3F;
                p[KOPX] = -0.75F - c * 0.1F;
                p[KAAK] = 0.55F + 0.1F * Mth.sin(t * 0.9F);
                p[ARX] = -1.25F + k * 0.95F;
                p[ALX] = -1.25F - k * 0.75F;
                p[ORX] = -0.15F - Math.max(0, c) * 0.9F;
                p[OLX] = -0.15F - Math.max(0, -c) * 0.9F;
                p[BRX] = -0.75F - k * 0.8F;
                p[BLX] = -0.75F + k * 0.8F;
                p[SRX] = 1.05F + Math.max(0, c) * 0.5F;
                p[SLX] = 1.05F + Math.max(0, -c) * 0.5F;
                p[Y] = 1.5F - Math.abs(c) * 2.4F;
                p[GREEP] = 0.15F;
            }
            case Eter.EET, Eter.KIJKT -> { // zit op de grond, huis in zijn handen
                float k = h == Eter.EET ? Math.abs(Mth.sin(t * 0.1F)) : 0.35F + 0.05F * Mth.sin(t * 0.5F);
                p[Y] = 17;
                p[BRX] = p[BLX] = -1.45F;
                p[SRX] = p[SLX] = 1.1F;
                p[ROMP] = h == Eter.EET ? 0.42F + 0.08F * Mth.sin(t * 0.1F) : 0.3F;
                p[NEK] = h == Eter.EET ? 0.35F : 0.1F;
                p[KOPX] = h == Eter.EET ? -0.25F - k * 0.25F : -0.3F;
                p[KAAK] = k * 0.8F;
                p[ARX] = p[ALX] = -1.15F;
                p[ARZ] = -0.12F;
                p[ALZ] = 0.12F;
                p[ORX] = p[OLX] = -1.05F;
                p[GREEP] = 0.5F;
                if (h == Eter.KIJKT) p[KOPZ] = 0.3F;
            }
            case Eter.GRIJPT -> {
                p[ROMP] = 1.05F;
                p[NEK] = 0;
                p[KOPX] = -0.6F;
                p[KAAK] = 0.7F;
                p[ARX] = p[ALX] = -1.75F;
                p[ARZ] = -0.1F;
                p[ALZ] = 0.1F;
                p[ORX] = p[OLX] = -0.15F;
                p[GREEP] = 0.6F;
            }
            case Eter.HOUDT, Eter.HAPT -> {
                p[ROMP] = h == Eter.HAPT ? 0.55F + 0.06F * Mth.sin(t * 0.25F) : 0.35F;
                p[NEK] = h == Eter.HAPT ? 0.35F : 0.3F;
                p[KOPX] = h == Eter.HAPT ? -0.45F : -0.1F;
                p[KAAK] = h == Eter.HAPT ? 0.15F + 0.85F * Math.abs(Mth.sin(t * 0.13F)) : 0.3F;
                p[ARX] = p[ALX] = -1.35F;
                p[ARZ] = -0.05F;
                p[ALZ] = 0.05F;
                p[ORX] = p[OLX] = -0.55F;
                p[GREEP] = 0.5F;
            }
            case Eter.TRAPT -> {
                float q = s.sinds;
                p[BRX] = q < 12 ? Mth.lerp(Math.min(1, q / 9F), -0.45F, -2.0F) : -0.55F;
                p[SRX] = q < 12 ? 1.5F : 0.6F;
                p[ROMP] = q < 12 ? 0.15F : 0.75F;
                p[ARX] = p[ALX] = q < 12 ? 0.2F : -0.8F;
                p[ARZ] = 0.9F;
                p[ALZ] = -0.9F;
                p[KAAK] = 0.7F;
            }
            case Eter.STAART -> {
                p[ROMP] = 0.3F;
                p[KOPX] = -0.45F;
                p[KOPZ] = 0.42F + 0.04F * Mth.sin(t * 0.05F);
                p[ARX] = p[ALX] = -0.35F;
                p[ORX] = p[OLX] = -0.1F;
                p[ARZ] = 0.1F;
                p[ALZ] = -0.1F;
                p[KAAK] = 0.3F;
                float f = s.loop * 0.28F, k = Mth.sin(f); // langzaam achteruit
                p[BRX] -= k * 0.3F;
                p[BLX] += k * 0.3F;
            }
            default -> { }
        }
    }

    static final class EterModel extends EntityModel<EterStaat> {
        private final ModelPart lijf, romp, nek, kop, kaak, armR, armL, beenR, beenL;
        private final float[] p = new float[N], som = new float[N];

        EterModel(ModelPart root) {
            super(root);
            lijf = root.getChild("lijf");
            romp = lijf.getChild("romp");
            nek = romp.getChild("nek");
            kop = nek.getChild("kop");
            kaak = kop.getChild("kaak");
            armR = romp.getChild("arm_r");
            armL = romp.getChild("arm_l");
            beenR = lijf.getChild("been_r");
            beenL = lijf.getChild("been_l");
        }

        @Override
        public void setupAnim(EterStaat s) {
            super.setupAnim(s);
            java.util.Arrays.fill(som, 0);
            float w = 0;
            for (int i = 0; i < Eter.AANTAL; i++) {
                if (s.w[i] < 0.005F) continue;
                houding(i, s, p);
                for (int j = 0; j < N; j++) som[j] += p[j] * s.w[i];
                w += s.w[i];
            }
            if (w == 0) {
                houding(0, s, som);
                w = 1;
            }
            for (int j = 0; j < N; j++) som[j] /= w;
            lijf.y += som[Y];
            romp.xRot = som[ROMP];
            nek.xRot = som[NEK];
            kop.xRot = som[KOPX];
            kop.zRot = som[KOPZ];
            float y = s.kop * Mth.DEG_TO_RAD; // kop draait los van het lijf, verder dan kan
            nek.yRot = y * 0.35F;
            kop.yRot = y * 0.65F;
            kaak.xRot = som[KAAK];
            armR.xRot = som[ARX] - som[ROMP] * 0.6F;
            armL.xRot = som[ALX] - som[ROMP] * 0.6F;
            armR.zRot = som[ARZ];
            armL.zRot = som[ALZ];
            armR.getChild("onder").xRot = som[ORX];
            armL.getChild("onder").xRot = som[OLX];
            beenR.xRot = som[BRX];
            beenL.xRot = som[BLX];
            been(beenR, som[BRX], som[SRX]);
            been(beenL, som[BLX], som[SLX]);
            float t = s.ageInTicks;
            for (ModelPart a : new ModelPart[] {armR, armL}) {
                ModelPart h = a.getChild("onder").getChild("hand");
                for (int i = 0; i < 5; i++) {
                    ModelPart v = i == 4 ? h.getChild("duim") : h.getChild("v" + i);
                    float g = som[GREEP] + 0.06F * Mth.sin(t * 0.13F + i);
                    v.xRot = g * (i == 4 ? -0.3F : 0.5F);
                    v.getChild("b").xRot = -g;
                    v.getChild("b").getChild("c").xRot = -g;
                    if (i < 4) v.zRot = (i - 1.5F) * 0.12F;
                }
            }
        }

        private static void been(ModelPart b, float dij, float scheen) {
            b.getChild("scheen").xRot = scheen;
            b.getChild("scheen").getChild("voet").xRot = -(dij + scheen); // voet plat
        }
    }

    // ---------------- dode villager ----------------
    static LayerDefinition dode() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", uv(0, 0).addBox(-4, -10, -4, 8, 10, 8).texOffs(32, 0).addBox(-4, -10, -4, 8, 10, 8, new CubeDeformation(0.51F))
                .texOffs(24, 0).addBox(-1, -3, -6, 2, 4, 2), om(0, 0, 0, 0.1F, 0.75F, 0.2F));
        root.addOrReplaceChild("body", uv(16, 20).addBox(-4, 0, -3, 8, 12, 6).texOffs(0, 38).addBox(-4, 0, -3, 8, 20, 6, new CubeDeformation(0.5F)), PartPose.ZERO);
        root.addOrReplaceChild("arm_r", uv(44, 22).addBox(-4, -2, -2, 4, 11, 4), om(-4, 2, 0, 0, 0, 1.25F));
        root.addOrReplaceChild("arm_l", uv(44, 22).mirror().addBox(0, -2, -2, 4, 11, 4).mirror(false), om(4, 2, 0, 0, 0, -0.6F));
        root.addOrReplaceChild("been_r", uv(0, 22).addBox(-2, 0, -2, 4, 12, 4), om(-2, 12, 0, 0, 0, 0.12F));
        root.addOrReplaceChild("been_l", uv(0, 22).mirror().addBox(-2, 0, -2, 4, 12, 4), om(2, 12, 0, 0, 0, -0.35F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    static final class DodeModel extends EntityModel<LivingEntityRenderState> {
        DodeModel(ModelPart root) { super(root); }
    }
}
