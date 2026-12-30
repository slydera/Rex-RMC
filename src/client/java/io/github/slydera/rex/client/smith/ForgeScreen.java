package io.github.slydera.rex.client.smith;

import java.util.Locale;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.pickaxes.PickaxesKey;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Shopkeeper;
import io.github.slydera.rex.smith.Shopkeeper.Gesture;
import io.github.slydera.rex.smith.Ware;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** After the player has paid: some blows on the anvil or turns of the wrench, a flash, and what they have now turns in a beam of light. */
final class ForgeScreen extends SceneScreen {
	/** In ticks, as the hammer falls in {@link Gesture#FORGE}. The last blow finishes it. */
	private static final int[] BLOWS = {12, 26, 40, 54};
	private static final int DONE = BLOWS[BLOWS.length - 1];
	/** After this the scene ends by itself. */
	private static final int END = DONE + 150;
	/** So that a click meant for the blows doesn't end the scene. */
	private static final int LOOK = 14;
	private static final Style TITLE = Style.EMPTY.withFont(new FontDescription.Resource(RexMod.id("title")));
	private static final float SPARK_TICKS = 16.0F;

	private final RandomSource random = RandomSource.create();
	private final Ware ware;
	private final SmithText text;
	/** Of everything that shines. */
	private final int light;
	private final ItemStackRenderState item = new ItemStackRenderState();
	private final Typing words;
	/** Of the latest blow. */
	private int blowAt = -100;
	private float blowStrength;
	/** Of the last blow. A click skips to it. */
	private int doneAt = -1;

	ForgeScreen(Shopkeeper smith, LocalPlayer player, Ware ware) {
		super(ware.displayName(), smith, player, true);
		this.ware = ware;
		this.text = SmithText.of(smith.shop());
		this.light = this.look.tone(0xFFC98A);
		String own = "forged." + ware.id();
		this.words = new Typing(this.font, this.text.line(this.text.exists(own) ? own : "forged"));
		this.film(Shot.BLOWS);
		smith.gesture(Gesture.FORGE);
	}

	private Vec3 at(double forward, double up) {
		return this.smith.position().add(Vec3.directionFromRotation(0.0F, this.smith.getYRot()).scale(forward)).add(0.0, up, 0.0);
	}

	@Override
	protected float lift() {
		return this.doneAt < 0 ? 0.0F : 0.12F;
	}

	@Override
	protected void ended() {
	}

	@Override
	protected void sceneTick() {
		if (this.doneAt < 0) {
			for (int blow : BLOWS) {
				if (blow == this.ticks()) {
					this.blow(blow == DONE);
				}
			}

			if (this.ticks() == BLOWS[1] + 6) {
				this.film(Shot.HEAT);
			}
		} else {
			if (this.ticks() > this.doneAt + END - DONE) {
				this.close();
			}
		}
	}

	private void blow(boolean last) {
		this.shake(last ? 2.2F : 1.1F);
		float vary = 0.2F * this.random.nextFloat();

		if (this.smith.shop() == Shop.SMITH) {
			this.look.play(SoundEvents.ANVIL_LAND, last ? 1.05F : 1.45F + vary, last ? 0.4F : 0.22F);
		} else {
			// Higher with each turn, as when something is wound up
			this.look.play(SoundEvents.CRAFTER_CRAFT, last ? 0.8F : 0.95F + 0.012F * this.ticks() + vary, 0.7F);
			this.look.play(last ? SoundEvents.BREEZE_SHOOT : SoundEvents.CHAIN_PLACE, last ? 1.15F : 1.2F + vary, last ? 0.7F : 0.6F);
		}

		this.blowAt = this.ticks();
		this.blowStrength = last ? 1.0F : 0.55F;

		if (last) {
			this.doneAt = this.ticks();
			this.film(Shot.REVEAL);
			this.smith.gesture(Gesture.GIVE);
			this.look.play(SoundEvents.BEACON_POWER_SELECT, 1.3F, 0.4F);
			this.look.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 0.9F);
			this.triggerImmediateNarration(false);
		}
	}

	private void next() {
		if (this.doneAt < 0) {
			if (this.ticks() > 5) {
				this.blow(true);
			}
		} else if (this.ticks() > this.doneAt + LOOK) {
			this.close();
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape()) {
			this.close();
		} else if (!this.isClosing() && (event.isConfirmation() || event.isSelection())) {
			this.next();
		}

		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!this.isClosing()) {
			this.next();
		}

		return true;
	}

	/** What was made itself, in the world. */
	void draw(LevelRenderContext context) {
		float partialTick = this.partialTick();
		float blown = this.now(partialTick) - this.blowAt;
		CameraRenderState camera = context.levelState().cameraRenderState;
		PoseStack pose = context.poseStack();

		if (blown < SPARK_TICKS) {
			Vec3 iron = this.at(1.0, 1.1).subtract(camera.pos);
			pose.pushPose();
			pose.translate(iron.x, iron.y, iron.z);
			Vector3f look = iron.toVector3f();
			int seed = this.blowAt;
			float strength = this.blowStrength;
			context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.lightning(), (last, buffer) -> sparks(last, buffer, look, seed, strength, blown, this.look));
			pose.popPose();
		}

		if (this.doneAt < 0) {
			return;
		}

		float since = this.now(partialTick) - this.doneAt;
		float grown = 1.0F - (float) Math.pow(1.0F - Mth.clamp(since / 12.0F, 0.0F, 1.0F), 3.0);
		Vec3 middle = this.at(1.0, 1.84 + 0.03 * Mth.sin(since * 0.12F)).subtract(camera.pos);
		float light = this.isClosing() ? 0.0F : grown;

		pose.pushPose();
		pose.translate(middle.x, middle.y, middle.z);
		Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F).rotate(camera.orientation);
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(camera.orientation);
		// Behind it, as seen from the camera
		Vector3f back = middle.toVector3f().normalize(0.55F);
		context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.lightning(), (last, buffer) -> {
			beam(last, buffer, right, light, this.light);
			rays(last, buffer, right, up, back, since, light, this.light);
			motes(last, buffer, right, up, since, light, this.light);

			if (this.smith.shop() == Shop.GEAR) {
				wind(last, buffer, since, light, this.light);
			}
		});

		this.minecraft.getItemModelResolver().updateForTopItem(this.item, this.ware.stack(), ItemDisplayContext.NONE, this.player.level(), this.player, 0);
		AABB box = this.item.getModelBoundingBox();
		float scale = (float) (0.98 / Math.max(0.1, Math.max(box.getYsize(), Math.hypot(box.getXsize(), box.getZsize())))) * (0.25F + 0.75F * grown);
		// It spins in, and then turns from side to side, so that nobody has to look at its narrow edge
		float facing = (float) Mth.atan2(-right.z, right.x) * Mth.RAD_TO_DEG;
		pose.rotateDegrees(Axis.YP, facing + 48.0F * Mth.sin(since * 0.055F) - (1.0F - grown) * 500.0F);
		pose.scale(scale, scale, scale);
		pose.translate(-box.getCenter().x, -box.getCenter().y, -box.getCenter().z);
		this.item.submit(pose, context.submitNodeCollector(), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}

	/** From the anvil up to the roof, brightest in its middle. */
	private static void beam(PoseStack.Pose pose, VertexConsumer buffer, Vector3f right, float light, int rgb) {
		float[] widths = {0.1F, 0.3F, 0.62F};

		for (float width : widths) {
			int color = ARGB.color(0.34F * light, rgb);

			for (int side = -1; side <= 1; side += 2) {
				float x = right.x * width * side;
				float z = right.z * width * side;
				int inner = color;
				int outer = ARGB.color(0.0F, rgb);
				// Counterclockwise for the camera on both sides
				vertex(pose, buffer, side > 0 ? 0.0F : x, -0.74F, side > 0 ? 0.0F : z, side > 0 ? inner : outer);
				vertex(pose, buffer, side > 0 ? x : 0.0F, -0.74F, side > 0 ? z : 0.0F, side > 0 ? outer : inner);
				vertex(pose, buffer, side > 0 ? x : 0.0F, 2.4F, side > 0 ? z : 0.0F, outer);
				vertex(pose, buffer, side > 0 ? 0.0F : x, 2.4F, side > 0 ? 0.0F : z, outer);
			}
		}
	}

	/** They turn slowly behind what was made. */
	private static void rays(PoseStack.Pose pose, VertexConsumer buffer, Vector3f right, Vector3f up, Vector3f back, float since, float light, int rgb) {
		int count = 14;

		for (int i = 0; i < count; i++) {
			float angle = Mth.TWO_PI * i / count + since * (i % 2 == 0 ? 0.012F : -0.008F);
			float length = (i % 2 == 0 ? 1.45F : 1.05F) * light;
			float half = i % 2 == 0 ? 0.085F : 0.06F;
			int inner = ARGB.color(0.34F * light, rgb);
			int outer = ARGB.color(0.0F, rgb);
			vertex(pose, buffer, right, up, back, 0.0F, 0.0F, inner);
			vertex(pose, buffer, right, up, back, Mth.cos(angle - half) * length, Mth.sin(angle - half) * length, outer);
			vertex(pose, buffer, right, up, back, Mth.cos(angle) * length * 1.05F, Mth.sin(angle) * length * 1.05F, outer);
			vertex(pose, buffer, right, up, back, Mth.cos(angle + half) * length, Mth.sin(angle + half) * length, outer);
		}
	}

	/** Glowing splinters that fly off the iron in an arc. @param look from the camera to the iron */
	private static void sparks(PoseStack.Pose pose, VertexConsumer buffer, Vector3f look, int seed, float strength, float since, ShopLook shop) {
		RandomSource random = RandomSource.create(seed);

		for (int i = 0; i < 70 * strength; i++) {
			float angle = random.nextFloat() * Mth.TWO_PI;
			float fast = (0.03F + 0.14F * random.nextFloat()) * (0.7F + 0.5F * strength);
			float rise = 0.05F + 0.17F * random.nextFloat() * (0.6F + 0.5F * strength);
			float life = SPARK_TICKS * (0.4F + 0.6F * random.nextFloat());
			float size = 0.007F + 0.008F * random.nextFloat();
			float old = since / life;

			if (old >= 1.0F) {
				continue;
			}

			Vector3f head = flight(angle, fast, rise, since);
			Vector3f tail = flight(angle, fast, rise, Math.max(0.0F, since - 1.1F));
			// As wide to the camera as it is long along its way
			Vector3f wide = head.sub(tail, new Vector3f()).cross(look.add(head, new Vector3f()));

			if (wide.lengthSquared() < 1.0E-9F) {
				continue;
			}

			wide.normalize(size * (1.0F - old * old));
			int hot = ARGB.color(1.0F - old * old, ARGB.srgbLerp(old, shop.tone(0xFFFFF0C0), shop.tone(0xFFFF6A1A)));
			int cool = ARGB.color(0.0F, shop.tone(0xFF7A20));
			vertex(pose, buffer, head.x - wide.x, head.y - wide.y, head.z - wide.z, hot);
			vertex(pose, buffer, head.x + wide.x, head.y + wide.y, head.z + wide.z, hot);
			vertex(pose, buffer, tail.x + wide.x, tail.y + wide.y, tail.z + wide.z, cool);
			vertex(pose, buffer, tail.x - wide.x, tail.y - wide.y, tail.z - wide.z, cool);
		}
	}

	/** Streaks of wind that circle around it, each at its own height. Seen from both sides, so that nobody has to look for the front. */
	private static void wind(PoseStack.Pose pose, VertexConsumer buffer, float since, float light, int rgb) {
		int parts = 14;

		for (int streak = 0; streak < 7; streak++) {
			float height = -0.55F + 0.19F * streak;
			float away = 0.5F + 0.16F * Mth.sin(streak * 2.1F + 0.6F);
			float from = streak * 2.4F + since * (0.13F + 0.02F * (streak % 3));
			float length = 1.7F + 0.5F * (streak % 2);

			for (int i = 0; i < parts; i++) {
				float a = (float) i / parts;
				float b = (float) (i + 1) / parts;
				windPart(pose, buffer, from + length * a, from + length * b, away, height, 0.016F * Mth.sin(a * Mth.PI), 0.016F * Mth.sin(b * Mth.PI), ARGB.color(0.75F * light * a, rgb), ARGB.color(0.75F * light * b, rgb));
			}
		}
	}

	private static void windPart(PoseStack.Pose pose, VertexConsumer buffer, float a, float b, float away, float y, float halfA, float halfB, int colorA, int colorB) {
		float ax = Mth.cos(a) * away;
		float az = Mth.sin(a) * away;
		float bx = Mth.cos(b) * away;
		float bz = Mth.sin(b) * away;
		vertex(pose, buffer, ax, y - halfA, az, colorA);
		vertex(pose, buffer, bx, y - halfB, bz, colorB);
		vertex(pose, buffer, bx, y + halfB, bz, colorB);
		vertex(pose, buffer, ax, y + halfA, az, colorA);
		vertex(pose, buffer, ax, y + halfA, az, colorA);
		vertex(pose, buffer, bx, y + halfB, bz, colorB);
		vertex(pose, buffer, bx, y - halfB, bz, colorB);
		vertex(pose, buffer, ax, y - halfA, az, colorA);
	}

	private static Vector3f flight(float angle, float fast, float rise, float ticks) {
		return new Vector3f(Mth.cos(angle) * fast * ticks, rise * ticks - 0.011F * ticks * ticks, Mth.sin(angle) * fast * ticks);
	}

	/** Glowing dust that rises in the beam. */
	private static void motes(PoseStack.Pose pose, VertexConsumer buffer, Vector3f right, Vector3f up, float since, float light, int rgb) {
		for (int i = 0; i < 34; i++) {
			// Always the same for each of them, but without a pattern that shows
			float way = Mth.frac(i * 0.618F + since * (0.006F + 0.005F * Mth.frac(i * 0.37F)));
			float angle = i * 2.4F + since * 0.02F;
			float away = 0.12F + 0.42F * Mth.frac(i * 0.755F);
			float size = 0.008F + 0.011F * Mth.frac(i * 0.29F);
			int color = ARGB.color(0.95F * light * Mth.sin(way * Mth.PI), rgb);
			Vector3f at = new Vector3f(Mth.cos(angle) * away, -0.74F + 1.9F * way, Mth.sin(angle) * away);
			vertex(pose, buffer, right, up, at, -size, -size, color);
			vertex(pose, buffer, right, up, at, size, -size, color);
			vertex(pose, buffer, right, up, at, size, size, color);
			vertex(pose, buffer, right, up, at, -size, size, color);
		}
	}

	/** @param x to the right of the place, as the camera sees it, and y above it */
	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vector3f right, Vector3f up, Vector3f place, float x, float y, int color) {
		vertex(pose, buffer, place.x + right.x * x + up.x * y, place.y + right.y * x + up.y * y, place.z + right.z * x + up.z * y, color);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, int color) {
		buffer.addVertex(pose, x, y, z).setColor(color);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		if (this.doneAt < 0) {
			return;
		}

		float partialTick = this.partialTick();
		float since = this.now(partialTick) - this.doneAt;
		float shown = this.shown(partialTick);
		float flash = 1.0F - smooth(since / 11.0F);

		this.extractTitle(graphics, since, shown);
		this.extractWords(graphics, since, shown);

		if (flash > 0.0F) {
			graphics.fill(0, 0, this.width, this.height, ARGB.color(flash, this.look.tone(0xFFF6E8)));
		}
	}

	private void extractTitle(GuiGraphicsExtractor graphics, float since, float shown) {
		String name = this.ware.displayName().getString().toUpperCase(Locale.ROOT);
		int gap = 2;
		int width = -gap;

		for (int letter : name.codePoints().toArray()) {
			width += this.font.width(big(letter)) + gap;
		}

		float scale = Math.min(this.height / 270.0F, (this.width - 30.0F) / width);
		float y = this.height * 0.565F;
		graphics.fillGradient(0, Math.round(this.height * 0.42F), this.width, Math.round(this.height * 0.72F), 0x00000000, ARGB.color(shown * 0.8F * smooth(since / 10.0F), 0x000000));
		graphics.fill(0, Math.round(this.height * 0.72F), this.width, this.height - this.bar(), ARGB.color(shown * 0.8F * smooth(since / 10.0F), 0x000000));
		graphics.pose().pushMatrix();
		graphics.pose().translate((this.width - width * scale) / 2.0F, y);
		graphics.pose().scale(scale, scale);
		int x = 0;
		int number = 0;

		for (int letter : name.codePoints().toArray()) {
			// Each one drops in after the one before
			float in = smooth((since - 5.0F - number++ * 0.8F) / 7.0F) * shown;
			Component one = big(letter);

			if (in > 0.02F) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(0.0F, (1.0F - in) * -9.0F);
				graphics.text(this.font, one, x, 19, ARGB.color(in, this.look.tone(0x7A3A0C)), false);
				graphics.text(this.font, one, x, 17, ARGB.color(in, this.look.tone(0xFFF3E2)), false);
				graphics.pose().popMatrix();
			}

			x += this.font.width(one) + gap;
		}

		graphics.pose().popMatrix();
		float later = smooth((since - 18.0F) / 8.0F) * shown;

		if (later > 0.02F) {
			Component by = this.text.line("forged_by");
			float small = Math.max(1.0F, scale * 1.15F);
			float half = this.font.width(by) * small / 2.0F;
			float lineY = y + 39.0F * scale;
			int line = Math.round(34 * scale * later);
			int middle = this.width / 2;
			graphics.fill(Math.round(middle - half - 7) - line, Math.round(lineY + 4 * small), Math.round(middle - half - 7), Math.round(lineY + 4 * small) + 1, ARGB.color(later, this.look.accent));
			graphics.fill(Math.round(middle + half + 7), Math.round(lineY + 4 * small), Math.round(middle + half + 7) + line, Math.round(lineY + 4 * small) + 1, ARGB.color(later, this.look.accent));
			TalkScreen.small(graphics, by, middle - half, lineY, small, ARGB.color(later, this.look.tone(0xF0D9C0)), this.font);
		}
	}

	private void extractWords(GuiGraphicsExtractor graphics, float since, float shown) {
		float in = smooth((since - 26.0F) / 8.0F) * shown;

		if (in <= 0.02F) {
			return;
		}

		float scale = this.height >= 440 && this.width >= 700 ? 1.5F : this.height >= 330 ? 1.25F : 1.0F;
		int width = Math.min(380, (int) (this.width / scale) - 24);
		this.words.fit(width);
		int rows = this.words.rows();
		int bottom = (int) ((this.height - this.bar()) / scale);
		int y = bottom - 13 * rows - 5;
		graphics.pose().pushMatrix();
		graphics.pose().scale(scale, scale);
		int middle = (int) (this.width / scale / 2.0F);
		this.words.extractCentered(graphics, middle, y, 13, this.words.typed(since - 28.0F), ARGB.color(in, 0xF4EFE9));

		// In the black bar, where nothing else is
		Component hint = Component.empty().append(this.text.line("forged_hint.before")).append(RexStyle.styled((this.ware instanceof Gear ? this.minecraft.options.keyInventory : PickaxesKey.KEY).getTranslatedKeyMessage()).withColor(this.look.accent)).append(this.text.line("forged_hint.after"));
		float later = smooth((since - 40.0F) / 8.0F) * shown;
		TalkScreen.small(graphics, hint, middle - this.font.width(hint) * 0.425F, bottom + this.bar() / scale / 2.0F - 3.5F, 0.85F, ARGB.color(later, 0xD8CEC4), this.font);
		graphics.pose().popMatrix();
	}

	private static MutableComponent big(int letter) {
		return Component.literal(Character.toString(letter)).withStyle(TITLE);
	}

	@Override
	public Component getNarrationMessage() {
		return this.doneAt < 0 ? Component.empty() : Component.empty().append(this.title).append(". ").append(this.text.line("forged_by")).append(". ").append(this.words.text());
	}

	@Override
	protected boolean shouldNarrateNavigation() {
		return false;
	}
}
