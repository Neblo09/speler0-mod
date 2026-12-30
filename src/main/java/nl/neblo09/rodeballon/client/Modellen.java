package nl.neblo09.rodeballon.client;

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
import nl.neblo09.rodeballon.BallonMod;
import nl.neblo09.rodeballon.BallonVillager;

final class Modellen {
    static final ModelLayerLocation JARIGE = laag("ballon_villager"), STALKER = laag("stalker"), BALLON = laag("ballon");
    private static final float RAD = Mth.DEG_TO_RAD;

    private static ModelLayerLocation laag(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(BallonMod.MODID, name), "main");
    }

    private static CubeListBuilder uv(int u, int v) {
        return CubeListBuilder.create().texOffs(u, v);
    }

    static LayerDefinition jarige() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", uv(0, 0).addBox(-4, -10, -4, 8, 7, 8)
                .texOffs(24, 0).addBox(-1, -5.5F, -6, 2, 4, 2)
                .texOffs(80, 0).addBox(-4, -3, -3.9F, 8, 2, 0), PartPose.ZERO);
        head.addOrReplaceChild("jaw", uv(0, 16).addBox(-4, 0, -8, 8, 3, 8)
                .texOffs(80, 4).addBox(-4, -2, -7.9F, 8, 2, 0), PartPose.offset(0, -3, 4));
        head.addOrReplaceChild("hat", uv(32, 0).addBox(-3, -2, -3, 6, 2, 6)
                .texOffs(32, 8).addBox(-2, -5, -2, 4, 3, 4)
                .texOffs(48, 8).addBox(-1, -8, -1, 2, 3, 2)
                .texOffs(56, 8).addBox(-1, -10, -1, 2, 2, 2), PartPose.offsetAndRotation(1.5F, -9.7F, 0, -0.08F, 0, 0.26F));
        root.addOrReplaceChild("body", uv(0, 28).addBox(-4, 0, -3, 8, 12, 6)
                .texOffs(28, 28).addBox(-4, 0, -3, 8, 12, 6, new CubeDeformation(0.4F))
                .texOffs(64, 0).addBox(-2, 0.3F, -4.2F, 4, 2, 1), PartPose.ZERO);
        PartDefinition arm = root.addOrReplaceChild("right_arm", uv(56, 28).addBox(-2.5F, -1, -1.5F, 3, 14, 3), PartPose.offset(-4.5F, 1.5F, 0));
        root.addOrReplaceChild("left_arm", uv(70, 28).addBox(-0.5F, -1, -1.5F, 3, 14, 3), PartPose.offset(4.5F, 1.5F, 0));
        root.addOrReplaceChild("right_leg", uv(0, 48).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(-2, 12, 0));
        root.addOrReplaceChild("left_leg", uv(16, 48).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(2, 12, 0));
        arm.addOrReplaceChild("balloon", uv(72, 88).addBox(-0.5F, -22, -0.5F, 1, 22, 1)
                .texOffs(64, 88).addBox(-1, -23, -1, 2, 2, 2)
                .texOffs(64, 64).addBox(-5, -35, -5, 10, 12, 10), PartPose.offset(-1, 12.5F, 0));
        return LayerDefinition.create(mesh, 128, 128);
    }

    /** Zelfde vorm als de gewone villager, zodat de gewone texture past. */
    static LayerDefinition stalker() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", uv(0, 0).addBox(-4, -10, -4, 8, 10, 8)
                .texOffs(32, 0).addBox(-4, -10, -4, 8, 10, 8, new CubeDeformation(0.51F))
                .texOffs(24, 0).addBox(-1, -3, -6, 2, 4, 2), PartPose.ZERO);
        root.addOrReplaceChild("body", uv(16, 20).addBox(-4, 0, -3, 8, 12, 6)
                .texOffs(0, 38).addBox(-4, 0, -3, 8, 20, 6, new CubeDeformation(0.5F)), PartPose.ZERO);
        root.addOrReplaceChild("arms", uv(44, 22).addBox(-8, -2, -2, 4, 8, 4)
                .texOffs(44, 22).mirror().addBox(4, -2, -2, 4, 8, 4).mirror(false)
                .texOffs(40, 38).addBox(-4, 2, -2, 8, 4, 4), PartPose.offsetAndRotation(0, 3, -1, -0.75F, 0, 0));
        root.addOrReplaceChild("right_leg", uv(0, 22).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(-2, 12, 0));
        root.addOrReplaceChild("left_leg", uv(0, 22).mirror().addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(2, 12, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    static LayerDefinition ballon() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("balloon", uv(8, 24).addBox(-0.5F, -22, -0.5F, 1, 22, 1)
                .texOffs(0, 24).addBox(-1, -23, -1, 2, 2, 2)
                .texOffs(0, 0).addBox(-5, -35, -5, 10, 12, 10), PartPose.offset(0, 24, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    static final class JarigeStaat extends LivingEntityRenderState {
        int modus;
        float pitch, yaw, mond, volg;
    }

    static final class VolgerStaat extends LivingEntityRenderState {
        String soort = "plains";
    }

    static final class JarigeModel extends EntityModel<JarigeStaat> {
        private final ModelPart head, jaw, rightArm, leftArm, rightLeg, leftLeg, balloon;

        JarigeModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            jaw = head.getChild("jaw");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
            balloon = rightArm.getChild("balloon");
        }

        @Override
        public void setupAnim(JarigeStaat s) {
            super.setupAnim(s);
            float t = s.ageInTicks;
            head.xRot = (s.pitch + s.xRot * s.volg) * RAD;
            head.yRot = (s.yaw + s.yRot * s.volg) * RAD;
            head.zRot = 0.06F * Mth.sin(t * 0.04F);
            if (s.mond > 0.1F) { // trillen als hij schreeuwt
                head.xRot += Mth.sin(t * 3.1F) * 0.07F * s.mond - 0.15F * s.mond;
                head.zRot += Mth.sin(t * 4.3F) * 0.12F * s.mond;
            }
            jaw.xRot = s.mond * 0.95F;
            balloon.visible = s.modus == BallonVillager.KIJKER || s.modus == BallonVillager.JAGER;
            if (s.modus == BallonVillager.ZIT) {
                root().y += 10;
                rightLeg.xRot = leftLeg.xRot = -1.5F;
                rightLeg.yRot = 0.28F;
                leftLeg.yRot = -0.22F;
                rightArm.xRot = -0.75F;
                leftArm.xRot = -0.3F;
                leftArm.zRot = -0.18F;
            } else {
                float swing = Mth.cos(s.walkAnimationPos * 0.66F) * 1.2F * s.walkAnimationSpeed;
                rightLeg.xRot = swing;
                leftLeg.xRot = -swing;
                rightArm.xRot = -0.55F;
                leftArm.xRot = s.modus == BallonVillager.JAGER ? -1.35F + 0.1F * Mth.sin(t * 0.3F)
                        : s.modus == BallonVillager.SCHRIK ? -1.5F : 0.04F * Mth.sin(t * 0.07F);
                if (s.modus == BallonVillager.SCHRIK) rightArm.xRot = -1.6F;
            }
            balloon.xRot = -rightArm.xRot + 0.05F * Mth.sin(t * 0.06F);
            balloon.zRot = 0.06F * Mth.cos(t * 0.05F);
        }
    }

    static final class VolgerModel extends EntityModel<VolgerStaat> {
        VolgerModel(ModelPart root) { super(root); }

        @Override
        public void setupAnim(VolgerStaat s) {
            super.setupAnim(s);
            ModelPart head = root().getChild("head");
            head.xRot = s.xRot * RAD;
            head.yRot = s.yRot * RAD;
            head.zRot = 0.14F; // net iets te scheef
            float swing = Mth.cos(s.walkAnimationPos * 0.66F) * 0.7F * s.walkAnimationSpeed;
            root().getChild("right_leg").xRot = swing;
            root().getChild("left_leg").xRot = -swing;
        }
    }

    static final class BallonModel extends EntityModel<LivingEntityRenderState> {
        BallonModel(ModelPart root) { super(root); }

        @Override
        public void setupAnim(LivingEntityRenderState s) {
            super.setupAnim(s);
            ModelPart b = root().getChild("balloon");
            b.xRot = 0.06F * Mth.sin(s.ageInTicks * 0.06F);
            b.zRot = 0.06F * Mth.cos(s.ageInTicks * 0.05F);
        }
    }
}
