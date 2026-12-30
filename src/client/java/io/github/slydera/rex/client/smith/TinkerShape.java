package io.github.slydera.rex.client.smith;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The boxes that the tinker is made of. Written by {@code art/build_tinker.py}, together with the texture: change them there. */
final class TinkerShape {
	private TinkerShape() {
	}

	static LayerDefinition create() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition hips = root.addOrReplaceChild("hips", CubeListBuilder.create()
				.texOffs(0, 48).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 2.5F, 6.0F)
				.texOffs(31, 27).addBox(-4.5F, -1.0F, -3.5F, 9.0F, 2.0F, 7.0F, new CubeDeformation(0.15F))
				.texOffs(85, 80).addBox(-1.25F, -1.25F, -4.25F, 2.5F, 2.5F, 1.0F)
				.texOffs(29, 48).addBox(3.8F, 0.2F, -2.5F, 2.5F, 4.0F, 4.0F)
				.texOffs(0, 73).addBox(3.8F, 0.2F, -2.5F, 2.5F, 1.5F, 4.0F, new CubeDeformation(0.3F)), PartPose.offset(0.0F, 13.0F, 0.0F));
		hips.addOrReplaceChild("skirt", CubeListBuilder.create()
				.texOffs(62, 58).addBox(-4.0F, 0.0F, -0.5F, 8.0F, 5.5F, 1.0F)
				.texOffs(33, 80).addBox(-3.0F, 1.5F, -1.0F, 6.0F, 3.0F, 1.0F)
				.texOffs(102, 80).addBox(-2.2F, 0.0F, -0.9F, 1.0F, 3.0F, 0.5F)
				.texOffs(106, 80).addBox(0.6F, -0.5F, -0.9F, 1.5F, 3.0F, 0.5F), PartPose.offset(0.0F, 0.5F, -3.4F));
		hips.addOrReplaceChild("tail", CubeListBuilder.create()
				.texOffs(77, 27).addBox(-3.0F, 0.0F, 0.0F, 6.0F, 8.0F, 1.0F)
				.texOffs(64, 14).addBox(-2.0F, 1.0F, -0.6F, 4.0F, 10.0F, 1.0F), PartPose.offset(0.0F, -0.5F, 2.8F));
		root.addOrReplaceChild("right_leg", CubeListBuilder.create()
				.texOffs(83, 38).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 4.5F, 4.0F, new CubeDeformation(0.2F))
				.texOffs(32, 73).addBox(-2.0F, 3.5F, -2.0F, 4.0F, 1.5F, 4.0F, new CubeDeformation(0.5F))
				.texOffs(55, 58).addBox(-0.75F, 4.5F, -0.75F, 1.5F, 5.0F, 1.5F)
				.texOffs(93, 80).addBox(-1.0F, 6.5F, -1.0F, 2.0F, 1.5F, 2.0F)
				.texOffs(0, 66).addBox(-1.5F, 9.0F, -4.0F, 3.0F, 1.0F, 5.0F)
				.texOffs(106, 73).addBox(-2.5F, 9.0F, -4.5F, 1.0F, 1.0F, 3.5F)
				.texOffs(106, 73).addBox(1.5F, 9.0F, -4.5F, 1.0F, 1.0F, 3.5F)
				.texOffs(111, 80).addBox(-0.5F, 9.0F, 1.0F, 1.0F, 1.0F, 2.0F), PartPose.offsetAndRotation(-2.2F, 14.0F, 0.0F, 0.0F, 0.122F, 0.0F));
		root.addOrReplaceChild("left_leg", CubeListBuilder.create()
				.mirror(true).texOffs(83, 38).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 4.5F, 4.0F, new CubeDeformation(0.2F))
				.texOffs(32, 73).addBox(-2.0F, 3.5F, -2.0F, 4.0F, 1.5F, 4.0F, new CubeDeformation(0.5F))
				.texOffs(55, 58).addBox(-0.75F, 4.5F, -0.75F, 1.5F, 5.0F, 1.5F)
				.texOffs(93, 80).addBox(-1.0F, 6.5F, -1.0F, 2.0F, 1.5F, 2.0F)
				.texOffs(0, 66).addBox(-1.5F, 9.0F, -4.0F, 3.0F, 1.0F, 5.0F)
				.texOffs(106, 73).addBox(1.5F, 9.0F, -4.5F, 1.0F, 1.0F, 3.5F)
				.texOffs(106, 73).addBox(-2.5F, 9.0F, -4.5F, 1.0F, 1.0F, 3.5F)
				.texOffs(111, 80).addBox(-0.5F, 9.0F, 1.0F, 1.0F, 1.0F, 2.0F), PartPose.offsetAndRotation(2.2F, 14.0F, 0.0F, 0.0F, -0.122F, 0.0F));
		PartDefinition torso = root.addOrReplaceChild("torso", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-5.0F, -12.0F, -3.0F, 10.0F, 7.0F, 6.0F)
				.texOffs(62, 0).addBox(-4.0F, -5.5F, -3.0F, 8.0F, 6.0F, 6.0F)
				.texOffs(0, 38).addBox(-4.0F, -2.5F, -3.0F, 8.0F, 2.5F, 6.0F, new CubeDeformation(0.45F))
				.texOffs(98, 14).addBox(-1.75F, -18.0F, -2.0F, 3.5F, 7.0F, 3.5F)
				.texOffs(29, 38).addBox(-3.0F, -13.5F, -3.2F, 6.0F, 2.5F, 6.0F, new CubeDeformation(0.2F))
				.texOffs(24, 80).addBox(-2.8F, -12.4F, -4.4F, 2.5F, 2.5F, 1.5F), PartPose.offset(0.0F, 13.0F, 0.0F));
		torso.addOrReplaceChild("scarf_end", CubeListBuilder.create()
				.texOffs(14, 73).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 5.0F, 0.5F), PartPose.offsetAndRotation(-1.6F, -10.4F, -3.9F, -0.105F, 0.0F, 0.14F));
		torso.addOrReplaceChild("streamer", CubeListBuilder.create()
				.texOffs(113, 14).addBox(-1.25F, 0.0F, 0.0F, 2.5F, 10.0F, 0.5F), PartPose.offsetAndRotation(1.6F, -12.4F, 3.0F, 0.419F, 0.0F, -0.175F));
		torso.addOrReplaceChild("right_lapel", CubeListBuilder.create()
				.texOffs(25, 58).addBox(-2.5F, 0.0F, -0.5F, 2.5F, 6.0F, 0.5F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(-1.4F, -12.0F, -3.1F, 0.0F, 0.0F, 0.175F));
		torso.addOrReplaceChild("left_lapel", CubeListBuilder.create()
				.mirror(true).texOffs(25, 58).addBox(0.0F, 0.0F, -0.5F, 2.5F, 6.0F, 0.5F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(1.4F, -12.0F, -3.1F, 0.0F, 0.0F, -0.175F));
		PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create()
				.texOffs(33, 0).addBox(-3.5F, -6.0F, -4.0F, 7.0F, 6.0F, 7.0F)
				.texOffs(17, 66).addBox(-2.5F, -4.5F, 2.5F, 5.0F, 4.5F, 1.5F)
				.texOffs(54, 38).addBox(-3.5F, -5.6F, -4.0F, 7.0F, 1.5F, 7.0F, new CubeDeformation(0.3F)), PartPose.offset(0.0F, -17.0F, -0.5F));
		head.addOrReplaceChild("beak", CubeListBuilder.create()
				.texOffs(97, 58).addBox(-1.25F, -1.0F, -4.5F, 2.5F, 1.5F, 4.5F)
				.texOffs(14, 80).addBox(-0.75F, -1.5F, -3.0F, 1.5F, 1.0F, 3.0F)
				.texOffs(73, 66).addBox(-0.75F, -0.7F, -9.0F, 1.5F, 1.0F, 4.5F), PartPose.offset(0.0F, -2.2F, -4.0F));
		head.addOrReplaceChild("jaw", CubeListBuilder.create()
				.texOffs(108, 66).addBox(-1.0F, 0.0F, -4.5F, 2.0F, 1.0F, 4.5F)
				.texOffs(71, 73).addBox(-0.5F, 0.0F, -8.3F, 1.0F, 0.6F, 4.0F)
				.texOffs(48, 80).addBox(-0.8F, -0.2F, -3.5F, 1.6F, 0.4F, 3.5F), PartPose.offset(0.0F, -1.7F, -3.6F));
		head.addOrReplaceChild("goggles", CubeListBuilder.create()
				.texOffs(49, 73).addBox(-3.6F, -1.75F, -1.5F, 3.5F, 3.5F, 1.5F)
				.texOffs(49, 73).addBox(0.1F, -1.75F, -1.5F, 3.5F, 3.5F, 1.5F)
				.texOffs(6, 86).addBox(-0.5F, -0.5F, -1.2F, 1.0F, 1.0F, 1.0F), PartPose.offsetAndRotation(0.0F, -5.6F, -4.1F, -0.244F, 0.0F, 0.0F));
		head.addOrReplaceChild("right_brow", CubeListBuilder.create()
				.texOffs(27, 86).addBox(-1.4F, -0.5F, -0.5F, 2.8F, 0.75F, 0.75F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(-2.2F, -3.8F, -4.0F, 0.0F, 0.0F, 0.0F));
		head.addOrReplaceChild("left_brow", CubeListBuilder.create()
				.mirror(true).texOffs(27, 86).addBox(-1.4F, -0.5F, -0.5F, 2.8F, 0.75F, 0.75F, new CubeDeformation(0.05F)), PartPose.offsetAndRotation(2.2F, -3.8F, -4.0F, 0.0F, 0.0F, 0.0F));
		head.addOrReplaceChild("right_eye", CubeListBuilder.create()
				.texOffs(36, 86).addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 0.5F), PartPose.offset(-2.4F, -2.6F, -4.05F));
		head.addOrReplaceChild("left_eye", CubeListBuilder.create()
				.mirror(true).texOffs(36, 86).addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 0.5F), PartPose.offset(2.4F, -2.6F, -4.05F));
		head.addOrReplaceChild("right_lid", CubeListBuilder.create()
				.texOffs(0, 86).addBox(-1.0F, 0.0F, 0.0F, 2.0F, 1.75F, 0.5F), PartPose.offset(-2.4F, -3.5F, -4.1F));
		head.addOrReplaceChild("left_lid", CubeListBuilder.create()
				.mirror(true).texOffs(0, 86).addBox(-1.0F, 0.0F, 0.0F, 2.0F, 1.75F, 0.5F), PartPose.offset(2.4F, -3.5F, -4.1F));
		head.addOrReplaceChild("crest", CubeListBuilder.create()
				.texOffs(78, 48).addBox(-1.0F, -0.6F, -1.0F, 2.0F, 1.2F, 6.0F)
				.texOffs(46, 66).addBox(-0.75F, -0.2F, 4.0F, 1.5F, 0.8F, 5.0F), PartPose.offsetAndRotation(0.0F, -5.0F, 2.6F, -0.244F, 0.0F, 0.0F));
		head.addOrReplaceChild("right_side_plume", CubeListBuilder.create()
				.texOffs(62, 48).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 6.5F), PartPose.offsetAndRotation(-1.6F, -4.4F, 3.0F, -0.454F, -0.175F, 0.0F));
		head.addOrReplaceChild("left_side_plume", CubeListBuilder.create()
				.mirror(true).texOffs(62, 48).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 6.5F), PartPose.offsetAndRotation(1.6F, -4.4F, 3.0F, -0.454F, 0.175F, 0.0F));
		PartDefinition rightArm = torso.addOrReplaceChild("right_arm", CubeListBuilder.create()
				.texOffs(49, 14).addBox(-1.75F, -1.5F, -1.75F, 3.5F, 7.5F, 3.5F, new CubeDeformation(0.15F))
				.texOffs(31, 66).addBox(-1.75F, -1.5F, -1.75F, 3.5F, 2.5F, 3.5F, new CubeDeformation(0.45F)), PartPose.offset(-6.48F, -11.0F, 0.0F));
		PartDefinition leftArm = torso.addOrReplaceChild("left_arm", CubeListBuilder.create()
				.mirror(true).texOffs(49, 14).addBox(-1.75F, -1.5F, -1.75F, 3.5F, 7.5F, 3.5F, new CubeDeformation(0.15F))
				.texOffs(31, 66).addBox(-1.75F, -1.5F, -1.75F, 3.5F, 2.5F, 3.5F, new CubeDeformation(0.45F)), PartPose.offset(6.48F, -11.0F, 0.0F));
		PartDefinition rightForearm = rightArm.addOrReplaceChild("right_forearm", CubeListBuilder.create()
				.texOffs(64, 27).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 6.0F, 3.0F, new CubeDeformation(0.1F))
				.texOffs(93, 73).addBox(-1.5F, -1.2F, -1.5F, 3.0F, 1.5F, 3.0F, new CubeDeformation(0.5F))
				.texOffs(21, 27).addBox(-0.5F, -1.0F, 1.0F, 1.0F, 6.0F, 3.5F)
				.texOffs(92, 27).addBox(-0.25F, 0.5F, 3.0F, 0.5F, 6.0F, 3.0F), PartPose.offset(0.0F, 5.5F, 0.0F));
		PartDefinition leftForearm = leftArm.addOrReplaceChild("left_forearm", CubeListBuilder.create()
				.mirror(true).texOffs(64, 27).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 6.0F, 3.0F, new CubeDeformation(0.1F))
				.texOffs(93, 73).addBox(-1.5F, -1.2F, -1.5F, 3.0F, 1.5F, 3.0F, new CubeDeformation(0.5F))
				.texOffs(21, 27).addBox(-0.5F, -1.0F, 1.0F, 1.0F, 6.0F, 3.5F)
				.texOffs(92, 27).addBox(-0.25F, 0.5F, 3.0F, 0.5F, 6.0F, 3.0F), PartPose.offset(0.0F, 5.5F, 0.0F));
		PartDefinition rightHand = rightForearm.addOrReplaceChild("right_hand", CubeListBuilder.create()
				.texOffs(86, 66).addBox(-1.75F, -3.5F, -1.75F, 3.5F, 2.0F, 3.5F, new CubeDeformation(0.4F)), PartPose.offset(0.0F, 7.5F, 0.0F));
		PartDefinition leftHand = leftForearm.addOrReplaceChild("left_hand", CubeListBuilder.create()
				.mirror(true).texOffs(86, 66).addBox(-1.75F, -3.5F, -1.75F, 3.5F, 2.0F, 3.5F, new CubeDeformation(0.4F)), PartPose.offset(0.0F, 7.5F, 0.0F));
		rightHand.addOrReplaceChild("right_fist", CubeListBuilder.create()
				.texOffs(95, 48).addBox(-1.75F, -1.75F, -1.75F, 3.5F, 3.5F, 3.5F, new CubeDeformation(0.05F))
				.texOffs(77, 80).addBox(0.8F, -1.2F, -2.6F, 1.2F, 1.6F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		leftHand.addOrReplaceChild("left_fist", CubeListBuilder.create()
				.mirror(true).texOffs(95, 48).addBox(-1.75F, -1.75F, -1.75F, 3.5F, 3.5F, 3.5F, new CubeDeformation(0.05F))
				.texOffs(77, 80).addBox(-2.0F, -1.2F, -2.6F, 1.2F, 1.6F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		rightHand.addOrReplaceChild("right_palm", CubeListBuilder.create()
				.texOffs(82, 73).addBox(-1.75F, -1.75F, -0.75F, 3.5F, 3.0F, 1.5F)
				.texOffs(60, 80).addBox(-1.75F, 1.25F, -0.75F, 3.5F, 2.5F, 1.2F)
				.texOffs(71, 80).addBox(1.4F, -1.2F, -1.0F, 1.2F, 2.5F, 1.2F), PartPose.offset(0.0F, 0.0F, 0.0F));
		leftHand.addOrReplaceChild("left_palm", CubeListBuilder.create()
				.mirror(true).texOffs(82, 73).addBox(-1.75F, -1.75F, -0.75F, 3.5F, 3.0F, 1.5F)
				.texOffs(60, 80).addBox(-1.75F, 1.25F, -0.75F, 3.5F, 2.5F, 1.2F)
				.texOffs(71, 80).addBox(-2.6F, -1.2F, -1.0F, 1.2F, 2.5F, 1.2F), PartPose.offset(0.0F, 0.0F, 0.0F));
		leftHand.addOrReplaceChild("finger", CubeListBuilder.create()
				.texOffs(101, 66).addBox(-0.75F, 0.0F, -0.75F, 1.5F, 4.0F, 1.5F), PartPose.offset(0.3F, 1.3F, -0.9F));
		root.addOrReplaceChild("hammer", CubeListBuilder.create()
				.texOffs(75, 14).addBox(-0.75F, -0.6F, -6.5F, 1.5F, 1.2F, 9.5F)
				.texOffs(60, 66).addBox(-0.75F, -0.6F, -1.5F, 1.5F, 1.2F, 4.5F, new CubeDeformation(0.25F))
				.texOffs(0, 80).addBox(-2.0F, -0.9F, -8.5F, 4.0F, 1.8F, 2.5F)
				.texOffs(116, 73).addBox(-2.25F, -0.9F, -10.8F, 1.25F, 1.8F, 2.5F)
				.mirror(true).texOffs(116, 73).addBox(1.0F, -0.9F, -10.8F, 1.25F, 1.8F, 2.5F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("tongs", CubeListBuilder.create()
				.texOffs(20, 73).addBox(-0.75F, -0.75F, -1.0F, 1.5F, 1.5F, 4.0F)
				.texOffs(60, 73).addBox(-0.35F, -0.35F, -5.0F, 0.7F, 0.7F, 4.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		PartDefinition bar = root.addOrReplaceChild("bar", CubeListBuilder.create()
				.texOffs(0, 58).addBox(-3.0F, -0.75F, -3.0F, 6.0F, 0.75F, 6.0F)
				.texOffs(43, 48).addBox(-2.25F, -3.5F, -2.25F, 4.5F, 3.0F, 4.5F)
				.texOffs(32, 58).addBox(-2.75F, -2.75F, -2.75F, 5.5F, 1.0F, 5.5F), PartPose.offset(0.0F, 0.0F, 0.0F));
		bar.addOrReplaceChild("fan", CubeListBuilder.create()
				.texOffs(118, 80).addBox(-0.75F, -1.2F, -0.75F, 1.5F, 1.2F, 1.5F)
				.texOffs(11, 86).addBox(-3.0F, -0.6F, -0.75F, 6.0F, 0.4F, 1.5F)
				.texOffs(81, 58).addBox(-0.75F, -0.6F, -3.0F, 1.5F, 0.4F, 6.0F), PartPose.offset(0.0F, -3.6F, 0.0F));
		root.addOrReplaceChild("flash", CubeListBuilder.create()
				.texOffs(0, 27).addBox(-5.0F, -5.0F, 0.0F, 10.0F, 10.0F, 0.0F)
				.texOffs(0, 14).addBox(-6.0F, -0.2F, -6.0F, 12.0F, 0.0F, 12.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 128, 128);
	}
}
