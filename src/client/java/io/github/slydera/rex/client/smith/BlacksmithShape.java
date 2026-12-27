package io.github.slydera.rex.client.smith;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The boxes that the blacksmith is made of. Written by {@code art/build_blacksmith.py}, together with the texture: change them there. */
final class BlacksmithShape {
	private BlacksmithShape() {
	}

	static LayerDefinition create() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition hips = root.addOrReplaceChild("hips", CubeListBuilder.create()
				.texOffs(33, 62).addBox(-5.5F, 0.0F, -3.5F, 11.0F, 3.0F, 7.0F)
				.texOffs(0, 50).addBox(-6.5F, -1.0F, -4.5F, 13.0F, 2.0F, 9.0F, new CubeDeformation(0.15F))
				.texOffs(0, 97).addBox(-1.5F, -1.5F, -5.5F, 3.0F, 3.0F, 1.0F)
				.texOffs(93, 73).addBox(5.0F, 0.5F, -1.5F, 3.0F, 4.0F, 3.5F)
				.texOffs(11, 91).addBox(5.0F, 0.5F, -1.5F, 3.0F, 1.5F, 3.5F, new CubeDeformation(0.3F)), PartPose.offset(0.0F, 13.0F, 0.0F));
		hips.addOrReplaceChild("skirt", CubeListBuilder.create()
				.texOffs(21, 73).addBox(-5.5F, 0.0F, -0.5F, 11.0F, 8.0F, 1.0F)
				.texOffs(99, 91).addBox(-3.0F, 2.0F, -1.0F, 6.0F, 3.5F, 1.0F), PartPose.offset(0.0F, 0.5F, -4.5F));
		hips.addOrReplaceChild("right_flap", CubeListBuilder.create()
				.texOffs(93, 22).addBox(-0.5F, 0.0F, -3.5F, 1.0F, 7.0F, 6.0F), PartPose.offsetAndRotation(-6.0F, 0.5F, -0.5F, 0.0F, 0.0F, 0.087F));
		hips.addOrReplaceChild("left_flap", CubeListBuilder.create()
				.mirror(true).texOffs(93, 22).addBox(-0.5F, 0.0F, -3.5F, 1.0F, 7.0F, 6.0F), PartPose.offsetAndRotation(6.0F, 0.5F, -0.5F, 0.0F, 0.0F, -0.087F));
		root.addOrReplaceChild("right_leg", CubeListBuilder.create()
				.texOffs(93, 37).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 7.0F, 5.0F)
				.texOffs(70, 62).addBox(-2.5F, 5.5F, -2.5F, 5.0F, 4.5F, 5.0F, new CubeDeformation(0.4F))
				.texOffs(0, 83).addBox(-2.5F, 5.0F, -2.5F, 5.0F, 1.5F, 5.0F, new CubeDeformation(0.8F))
				.texOffs(35, 91).addBox(-2.5F, 7.5F, -5.0F, 5.0F, 2.5F, 2.5F, new CubeDeformation(0.4F)), PartPose.offsetAndRotation(-3.0F, 14.0F, 0.0F, 0.0F, 0.122F, 0.0F));
		root.addOrReplaceChild("left_leg", CubeListBuilder.create()
				.mirror(true).texOffs(93, 37).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 7.0F, 5.0F)
				.texOffs(70, 62).addBox(-2.5F, 5.5F, -2.5F, 5.0F, 4.5F, 5.0F, new CubeDeformation(0.4F))
				.texOffs(0, 83).addBox(-2.5F, 5.0F, -2.5F, 5.0F, 1.5F, 5.0F, new CubeDeformation(0.8F))
				.texOffs(35, 91).addBox(-2.5F, 7.5F, -5.0F, 5.0F, 2.5F, 2.5F, new CubeDeformation(0.4F)), PartPose.offsetAndRotation(3.0F, 14.0F, 0.0F, 0.0F, -0.122F, 0.0F));
		PartDefinition torso = root.addOrReplaceChild("torso", CubeListBuilder.create()
				.texOffs(0, 22).addBox(-7.0F, -13.0F, -3.5F, 14.0F, 7.0F, 7.0F)
				.texOffs(87, 0).addBox(-6.0F, -6.5F, -4.0F, 12.0F, 7.0F, 8.0F)
				.texOffs(0, 37).addBox(-5.0F, -10.5F, -5.0F, 10.0F, 11.0F, 1.0F)
				.texOffs(114, 91).addBox(-4.5F, -5.0F, -5.5F, 4.0F, 3.0F, 1.0F)
				.texOffs(9, 97).addBox(-4.0F, -6.5F, -5.4F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.1F))
				.texOffs(55, 97).addBox(-2.5F, -7.0F, -5.4F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.1F)), PartPose.offset(0.0F, 13.0F, 0.0F));
		torso.addOrReplaceChild("right_strap", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-1.0F, 0.0F, -4.0F, 2.0F, 13.0F, 8.0F, new CubeDeformation(0.4F)), PartPose.offset(-4.0F, -13.0F, 0.0F));
		torso.addOrReplaceChild("left_strap", CubeListBuilder.create()
				.mirror(true).texOffs(0, 0).addBox(-1.0F, 0.0F, -4.0F, 2.0F, 13.0F, 8.0F, new CubeDeformation(0.4F)), PartPose.offset(4.0F, -13.0F, 0.0F));
		PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create()
				.texOffs(21, 0).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F)
				.texOffs(91, 62).addBox(-4.0F, -5.5F, -0.5F, 8.0F, 5.0F, 4.5F, new CubeDeformation(0.45F))
				.texOffs(75, 83).addBox(-4.0F, -3.0F, -3.2F, 8.0F, 3.0F, 3.0F, new CubeDeformation(0.3F))
				.texOffs(0, 62).addBox(-4.0F, -9.5F, -4.0F, 8.0F, 2.0F, 8.0F, new CubeDeformation(0.35F)), PartPose.offset(0.0F, -13.0F, -0.5F));
		head.addOrReplaceChild("nose", CubeListBuilder.create()
				.texOffs(116, 73).addBox(-1.0F, 0.0F, -2.5F, 2.0F, 4.5F, 2.5F), PartPose.offsetAndRotation(0.0F, -3.5F, -4.0F, -0.052F, 0.0F, 0.0F));
		head.addOrReplaceChild("goggles", CubeListBuilder.create()
				.texOffs(0, 91).addBox(-3.75F, -1.75F, -1.5F, 3.5F, 3.5F, 1.5F)
				.texOffs(0, 91).addBox(0.25F, -1.75F, -1.5F, 3.5F, 3.5F, 1.5F)
				.texOffs(117, 97).addBox(-0.5F, -0.5F, -1.0F, 1.0F, 1.0F, 1.0F), PartPose.offsetAndRotation(0.0F, -8.3F, -4.3F, -0.157F, 0.0F, 0.0F));
		head.addOrReplaceChild("right_brow", CubeListBuilder.create()
				.texOffs(103, 97).addBox(-2.0F, -0.5F, -0.6F, 3.5F, 1.0F, 1.0F, new CubeDeformation(0.1F)), PartPose.offset(-1.6F, -5.0F, -4.0F));
		head.addOrReplaceChild("left_brow", CubeListBuilder.create()
				.mirror(true).texOffs(103, 97).addBox(-1.5F, -0.5F, -0.6F, 3.5F, 1.0F, 1.0F, new CubeDeformation(0.1F)), PartPose.offset(1.6F, -5.0F, -4.0F));
		head.addOrReplaceChild("right_eye", CubeListBuilder.create()
				.texOffs(113, 97).addBox(-0.5F, -0.75F, 0.0F, 1.0F, 1.5F, 0.5F), PartPose.offset(-2.0F, -3.75F, -4.05F));
		head.addOrReplaceChild("left_eye", CubeListBuilder.create()
				.mirror(true).texOffs(113, 97).addBox(-0.5F, -0.75F, 0.0F, 1.0F, 1.5F, 0.5F), PartPose.offset(2.0F, -3.75F, -4.05F));
		head.addOrReplaceChild("right_lid", CubeListBuilder.create()
				.texOffs(122, 97).addBox(-1.0F, 0.0F, 0.0F, 2.0F, 1.5F, 0.5F), PartPose.offset(-2.5F, -4.5F, -4.1F));
		head.addOrReplaceChild("left_lid", CubeListBuilder.create()
				.mirror(true).texOffs(122, 97).addBox(-1.0F, 0.0F, 0.0F, 2.0F, 1.5F, 0.5F), PartPose.offset(2.5F, -4.5F, -4.1F));
		head.addOrReplaceChild("right_moustache", CubeListBuilder.create()
				.texOffs(77, 97).addBox(-4.0F, -0.75F, -1.2F, 4.0F, 1.5F, 1.5F)
				.texOffs(28, 97).addBox(-5.0F, -0.25F, -1.2F, 1.5F, 2.5F, 1.5F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(0.0F, -0.9F, -4.8F, 0.0F, 0.0F, -0.244F));
		head.addOrReplaceChild("left_moustache", CubeListBuilder.create()
				.mirror(true).texOffs(77, 97).addBox(0.0F, -0.75F, -1.2F, 4.0F, 1.5F, 1.5F)
				.texOffs(28, 97).addBox(3.5F, -0.25F, -1.2F, 1.5F, 2.5F, 1.5F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(0.0F, -0.9F, -4.8F, 0.0F, 0.0F, 0.244F));
		head.addOrReplaceChild("mouth", CubeListBuilder.create()
				.texOffs(35, 97).addBox(-2.5F, -0.5F, -1.0F, 5.0F, 3.0F, 1.0F), PartPose.offset(0.0F, 0.0F, -4.0F));
		PartDefinition beard = head.addOrReplaceChild("beard", CubeListBuilder.create()
				.texOffs(46, 73).addBox(-4.0F, 0.0F, -2.5F, 8.0F, 3.0F, 4.5F, new CubeDeformation(0.5F))
				.texOffs(72, 91).addBox(-3.5F, 3.0F, -3.2F, 7.0F, 2.0F, 2.5F, new CubeDeformation(0.2F)), PartPose.offset(0.0F, -0.4F, -2.5F));
		beard.addOrReplaceChild("braid", CubeListBuilder.create()
				.texOffs(21, 83).addBox(-1.5F, 0.0F, -1.2F, 3.0F, 4.0F, 2.5F)
				.texOffs(113, 83).addBox(-1.5F, 3.5F, -1.5F, 3.0F, 2.0F, 3.0F, new CubeDeformation(0.1F))
				.texOffs(68, 97).addBox(-1.0F, 5.5F, -1.0F, 2.0F, 1.5F, 2.0F, new CubeDeformation(0.2F)), PartPose.offset(0.0F, 4.6F, -2.2F));
		beard.addOrReplaceChild("right_plait", CubeListBuilder.create()
				.texOffs(48, 97).addBox(-0.75F, 0.0F, -0.9F, 1.5F, 2.5F, 1.5F)
				.texOffs(96, 97).addBox(-0.75F, 1.75F, -0.9F, 1.5F, 1.0F, 1.5F, new CubeDeformation(0.12F))
				.texOffs(0, 102).addBox(-0.5F, 3.0F, -0.6F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(-2.4F, 3.9F, -2.0F, 0.0F, 0.0F, 0.14F));
		beard.addOrReplaceChild("left_plait", CubeListBuilder.create()
				.mirror(true).texOffs(48, 97).addBox(-0.75F, 0.0F, -0.9F, 1.5F, 2.5F, 1.5F)
				.texOffs(96, 97).addBox(-0.75F, 1.75F, -0.9F, 1.5F, 1.0F, 1.5F, new CubeDeformation(0.12F))
				.texOffs(0, 102).addBox(-0.5F, 3.0F, -0.6F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(2.4F, 3.9F, -2.0F, 0.0F, 0.0F, -0.14F));
		PartDefinition rightArm = torso.addOrReplaceChild("right_arm", CubeListBuilder.create()
				.texOffs(72, 22).addBox(-2.5F, -2.0F, -2.5F, 5.0F, 9.0F, 5.0F)
				.texOffs(45, 50).addBox(-2.5F, -2.0F, -2.5F, 5.0F, 5.5F, 5.0F, new CubeDeformation(0.35F))
				.texOffs(54, 83).addBox(-2.5F, 2.5F, -2.5F, 5.0F, 1.5F, 5.0F, new CubeDeformation(0.75F)), PartPose.offset(-9.0F, -11.0F, 0.0F));
		PartDefinition leftArm = torso.addOrReplaceChild("left_arm", CubeListBuilder.create()
				.mirror(true).texOffs(72, 22).addBox(-2.5F, -2.0F, -2.5F, 5.0F, 9.0F, 5.0F)
				.texOffs(45, 50).addBox(-2.5F, -2.0F, -2.5F, 5.0F, 5.5F, 5.0F, new CubeDeformation(0.35F))
				.texOffs(54, 83).addBox(-2.5F, 2.5F, -2.5F, 5.0F, 1.5F, 5.0F, new CubeDeformation(0.75F)), PartPose.offset(9.0F, -11.0F, 0.0F));
		PartDefinition rightForearm = rightArm.addOrReplaceChild("right_forearm", CubeListBuilder.create()
				.texOffs(72, 37).addBox(-2.5F, -1.5F, -2.5F, 5.0F, 7.0F, 5.0F, new CubeDeformation(0.2F)), PartPose.offset(0.0F, 5.5F, 0.0F));
		PartDefinition leftForearm = leftArm.addOrReplaceChild("left_forearm", CubeListBuilder.create()
				.mirror(true).texOffs(72, 37).addBox(-2.5F, -1.5F, -2.5F, 5.0F, 7.0F, 5.0F, new CubeDeformation(0.2F)), PartPose.offset(0.0F, 5.5F, 0.0F));
		PartDefinition rightHand = rightForearm.addOrReplaceChild("right_hand", CubeListBuilder.create()
				.texOffs(72, 73).addBox(-2.5F, -4.0F, -2.5F, 5.0F, 2.5F, 5.0F, new CubeDeformation(0.7F)), PartPose.offset(0.0F, 7.5F, 0.0F));
		PartDefinition leftHand = leftForearm.addOrReplaceChild("left_hand", CubeListBuilder.create()
				.mirror(true).texOffs(72, 73).addBox(-2.5F, -4.0F, -2.5F, 5.0F, 2.5F, 5.0F, new CubeDeformation(0.7F)), PartPose.offset(0.0F, 7.5F, 0.0F));
		rightHand.addOrReplaceChild("right_fist", CubeListBuilder.create()
				.texOffs(0, 73).addBox(-2.5F, -2.0F, -2.5F, 5.0F, 4.0F, 5.0F, new CubeDeformation(0.05F))
				.texOffs(25, 91).addBox(1.5F, -1.5F, -3.5F, 1.5F, 2.0F, 3.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		leftHand.addOrReplaceChild("left_fist", CubeListBuilder.create()
				.mirror(true).texOffs(0, 73).addBox(-2.5F, -2.0F, -2.5F, 5.0F, 4.0F, 5.0F, new CubeDeformation(0.05F))
				.texOffs(25, 91).addBox(-3.0F, -1.5F, -3.5F, 1.5F, 2.0F, 3.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		rightHand.addOrReplaceChild("right_palm", CubeListBuilder.create()
				.texOffs(98, 83).addBox(-2.5F, -2.0F, -1.0F, 5.0F, 3.5F, 2.0F)
				.texOffs(14, 97).addBox(-2.5F, 1.5F, -1.0F, 5.0F, 2.5F, 1.5F)
				.texOffs(92, 91).addBox(2.0F, -1.5F, -1.5F, 1.5F, 3.0F, 1.5F), PartPose.offset(0.0F, 0.0F, 0.0F));
		leftHand.addOrReplaceChild("left_palm", CubeListBuilder.create()
				.mirror(true).texOffs(98, 83).addBox(-2.5F, -2.0F, -1.0F, 5.0F, 3.5F, 2.0F)
				.texOffs(14, 97).addBox(-2.5F, 1.5F, -1.0F, 5.0F, 2.5F, 1.5F)
				.texOffs(92, 91).addBox(-3.5F, -1.5F, -1.5F, 1.5F, 3.0F, 1.5F), PartPose.offset(0.0F, 0.0F, 0.0F));
		leftHand.addOrReplaceChild("finger", CubeListBuilder.create()
				.texOffs(107, 73).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offset(0.5F, 1.5F, -1.2F));
		root.addOrReplaceChild("hammer", CubeListBuilder.create()
				.texOffs(54, 0).addBox(-1.0F, -1.0F, -11.0F, 2.0F, 2.0F, 14.0F, new CubeDeformation(-0.2F))
				.texOffs(60, 97).addBox(-1.0F, -1.0F, 2.5F, 2.0F, 2.0F, 1.5F, new CubeDeformation(0.15F))
				.texOffs(87, 50).addBox(-2.5F, -2.5F, -13.0F, 5.0F, 5.0F, 5.0F)
				.texOffs(33, 83).addBox(-2.5F, 2.0F, -13.0F, 5.0F, 1.5F, 5.0F, new CubeDeformation(0.25F))
				.texOffs(33, 83).addBox(-2.5F, -3.5F, -13.0F, 5.0F, 1.5F, 5.0F, new CubeDeformation(0.25F)), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("tongs", CubeListBuilder.create()
				.texOffs(43, 22).addBox(-1.2F, -0.5F, -10.0F, 1.0F, 1.0F, 13.0F, new CubeDeformation(-0.1F))
				.mirror(true).texOffs(43, 22).addBox(0.2F, -0.5F, -10.0F, 1.0F, 1.0F, 13.0F, new CubeDeformation(-0.1F))
				.mirror(false).texOffs(89, 97).addBox(-1.0F, -1.0F, -6.5F, 2.0F, 2.0F, 1.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("bar", CubeListBuilder.create()
				.texOffs(51, 91).addBox(-3.5F, -1.5F, -1.5F, 7.0F, 1.5F, 3.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("flash", CubeListBuilder.create()
				.texOffs(66, 50).addBox(-5.0F, -5.0F, 0.0F, 10.0F, 10.0F, 0.0F)
				.texOffs(23, 37).addBox(-6.0F, -0.2F, -6.0F, 12.0F, 0.0F, 12.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 128, 128);
	}
}
