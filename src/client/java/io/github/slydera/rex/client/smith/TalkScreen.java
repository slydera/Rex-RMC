package io.github.slydera.rex.client.smith;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.smith.Shopkeeper;
import io.github.slydera.rex.smith.Shopkeeper.Gesture;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.SmithPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** A talk: what the shopkeeper says at the bottom of the screen, letter by letter, and what the player can answer. */
final class TalkScreen extends SceneScreen {
	/** When the box comes in, after the camera has set out. */
	private static final int BOX_AT = 11;
	private static final float BOX_TICKS = 7.0F;
	/** Clicks before this don't count, as they are often still meant for something else. */
	private static final int ANSWERS_CLICKABLE = 3;
	/** Ticks after his last words until a talk without a next part ends by itself. */
	private static final int GOODBYE = 26;
	/** Letters between two sounds of the voice. */
	private static final int VOICE_LETTERS = 4;
	private static final float VOLUME = 0.32F;
	/** Ticks until it is clear that the server won't answer. */
	private static final float LONGEST_WAIT = 60.0F;

	private final RandomSource random = RandomSource.create();
	private final boolean first;
	private final ShopScript script;
	private final SmithText text;
	private final SoundEvent voice;
	private ShopScript.Part part;
	private int line;
	private Typing typing;
	private int typedAt;
	private int voiced;
	/** The tick in which everything was there, or -1. */
	private int completeAt = -1;
	private int picked = -1;
	private double lastMouseX = -1.0;
	private double lastMouseY = -1.0;
	private boolean recipes;

	TalkScreen(Shopkeeper smith, LocalPlayer player) {
		super(smith.getType().getDescription(), smith, player, false);
		this.first = !Smith.state(player).hasMet(smith.shop());
		this.script = ShopScript.of(smith.shop());
		this.text = SmithText.of(smith.shop());
		this.voice = SoundEvent.createVariableRangeEvent(RexMod.id(smith.shop().id + ".voice"));
		this.part = this.first ? this.script.part("first") : this.script.greeting(player, this.random);
		this.show(0);
		this.typedAt = BOX_AT + 4;
	}

	// --- the talk ---

	private void show(int line) {
		ShopScript.Line said = this.part.lines().get(line);
		this.line = line;
		this.typing = new Typing(this.font, this.text.line(this.text.fitting(said.key())));
		this.typedAt = this.ticks();
		this.voiced = 0;
		this.completeAt = -1;
		this.picked = -1;
		this.film(said.shot());
		this.smith.gesture(said.gesture());
		this.triggerImmediateNarration(false);
	}

	private void enter(String next) {
		switch (next) {
			case ShopScript.RECIPES -> this.end(true);
			case ShopScript.LEAVE -> this.end(false);
			default -> {
				this.part = this.script.part(next);
				this.show(0);
			}
		}
	}

	/** A click, or a key. */
	private void next() {
		if (this.ticks() < BOX_AT) {
			return;
		}

		if (this.completeAt < 0) {
			this.complete();
		} else if (this.line + 1 < this.part.lines().size()) {
			this.look.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.08F);
			this.show(this.line + 1);
		} else if (this.part.answers().isEmpty()) {
			this.look.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.08F);
			this.enter(this.part.next());
		} else if (this.picked >= 0) {
			this.answer(this.picked);
		}
	}

	private void answer(int number) {
		if (this.asks() && number < this.part.answers().size() && this.ticks() >= this.completeAt + ANSWERS_CLICKABLE) {
			this.look.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.15F, 0.16F);
			this.enter(this.part.answers().get(number).next());
		}
	}

	/** Whether the answers are on the screen. */
	private boolean asks() {
		return !this.isClosing() && this.completeAt >= 0 && this.line == this.part.lines().size() - 1 && !this.part.answers().isEmpty();
	}

	private void complete() {
		this.completeAt = this.ticks();
		this.voiced = Integer.MAX_VALUE;
	}

	private void end(boolean recipes) {
		if (this.isClosing()) {
			return;
		}

		if (this.first && ClientPlayNetworking.canSend(SmithPayloads.Met.TYPE)) {
			ClientPlayNetworking.send(new SmithPayloads.Met(this.smith.shop().id));
		}

		// Whoever skips the first talk still has to see what it was about
		this.recipes = recipes || this.first;
		this.close();
	}

	@Override
	protected boolean waits() {
		// The recipes are only for those whom the server knows to have met the shopkeeper
		return this.recipes && !Smith.state(this.player).hasMet(this.smith.shop()) && this.closingFor() < LONGEST_WAIT;
	}

	@Override
	protected float lift() {
		return 0.115F;
	}

	@Override
	protected void ended() {
		if (this.recipes) {
			SmithMenus.openRecipes(this.smith.shop());
		}
	}

	@Override
	protected void sceneTick() {
		int typed = this.typing.typed(this.ticks() - this.typedAt);

		if (this.completeAt < 0) {
			if (typed / VOICE_LETTERS > this.voiced / VOICE_LETTERS || typed > 0 && this.voiced == 0) {
				this.look.play(this.voice, 0.86F + 0.24F * this.random.nextFloat(), VOLUME);
			}

			this.voiced = typed;

			if (typed >= this.typing.length()) {
				this.complete();
			}
		} else {
			int since = this.ticks() - this.completeAt;
			Gesture gesture = this.smith.gesture();

			if (since > 12 && (gesture == Gesture.TALK || gesture == Gesture.EXPLAIN || gesture == Gesture.POINT)) {
				this.smith.gesture(Gesture.LISTEN);
			}

			if (since > GOODBYE && this.part.next().equals(ShopScript.LEAVE)) {
				this.end(false);
			}
		}
	}

	// --- keys and mouse ---

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.isClosing()) {
			return true;
		}

		int key = event.key();
		int answers = this.part.answers().size();

		if (event.isEscape()) {
			this.end(false);
		} else if (key >= InputConstants.KEY_1 && key < InputConstants.KEY_1 + 9) {
			this.answer(key - InputConstants.KEY_1);
		} else if (event.isUp() && this.asks()) {
			this.picked = this.picked <= 0 ? answers - 1 : this.picked - 1;
		} else if (event.isDown() && this.asks()) {
			this.picked = (this.picked + 1) % answers;
		} else if (event.isConfirmation() || key == InputConstants.KEY_SPACE) {
			this.next();
		}

		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.isClosing()) {
			return true;
		}

		int over = this.answerAt(event.x(), event.y());

		if (over >= 0) {
			this.answer(over);
		} else if (!this.asks()) {
			this.next();
		}

		return true;
	}

	// --- the picture. All of it is laid out for a small screen and grows with larger ones ---

	private float scale() {
		return this.height >= 440 && this.width >= 700 ? 1.5F : this.height >= 330 && this.width >= 560 ? 1.25F : 1.0F;
	}

	/** @param x of the left edge */
	private record Box(int x, int y, int width, int height, int answersX, int answersWidth, int answersY) {
	}

	private static final int LINE = 13;
	private static final int ANSWER = 17;
	private static final int PADDING = 13;

	private Box box() {
		float scale = this.scale();
		int width = Math.min(410, (int) (this.width / scale) - 20);
		this.typing.fit(width - 2 * PADDING);
		int height = Math.max(2, this.typing.rows()) * LINE + 17;
		int x = ((int) (this.width / scale) - width) / 2;
		int y = (int) (this.height / scale) - height - 9;
		int answersWidth = 0;

		for (int i = 0; i < this.part.answers().size(); i++) {
			answersWidth = Math.max(answersWidth, this.font.width(this.answerText(i)) + 34);
		}

		answersWidth = Mth.clamp(answersWidth, 120, width);
		return new Box(x, y, width, height, x + width - answersWidth, answersWidth, y - 7 - this.part.answers().size() * (ANSWER + 3));
	}

	@Override
	SmithTalk.Moment moment() {
		List<int[]> places = new ArrayList<>();
		Box box = this.box();

		for (int i = 0; this.asks() && i < this.part.answers().size(); i++) {
			places.add(new int[] {Math.round((box.answersX + box.answersWidth / 2.0F) * this.scale()), Math.round((box.answersY + i * (ANSWER + 3) + ANSWER / 2.0F) * this.scale())});
		}

		return new SmithTalk.Moment(this.ticks(), this.part.lines().get(this.line).key(), this.completeAt >= 0, places);
	}

	private MutableComponent answerText(int number) {
		return this.text.line(this.text.fitting(this.part.answers().get(number).key()));
	}

	/** Which one is under the mouse, or -1. */
	private int answerAt(double mouseX, double mouseY) {
		if (!this.asks()) {
			return -1;
		}

		Box box = this.box();
		double x = mouseX / this.scale() - box.answersX;
		double y = mouseY / this.scale() - box.answersY;
		int row = Mth.floor(y / (ANSWER + 3));
		return x >= 0.0 && x < box.answersWidth && row >= 0 && row < this.part.answers().size() && y - row * (ANSWER + 3) < ANSWER ? row : -1;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		float partialTick = this.partialTick();
		float now = this.now(partialTick);
		float shown = this.shown(partialTick) * smooth((now - BOX_AT) / BOX_TICKS);

		if (shown <= 0.02F) {
			return;
		}

		int over = this.answerAt(mouseX, mouseY);

		if (mouseX != this.lastMouseX || mouseY != this.lastMouseY) {
			// The keys can pick another one while the mouse rests
			this.picked = over >= 0 ? over : this.lastMouseX < 0.0 ? this.picked : -1;
			this.lastMouseX = mouseX;
			this.lastMouseY = mouseY;
		}

		if (over >= 0) {
			graphics.requestCursor(CursorTypes.POINTING_HAND);
		}

		float scale = this.scale();
		Box box = this.box();
		graphics.fillGradient(0, this.height - Math.round((box.height + 60) * scale), this.width, this.height, 0x00000000, ARGB.color(shown * 0.8F, 0x000000));
		graphics.pose().pushMatrix();
		graphics.pose().scale(scale, scale);
		graphics.pose().translate(0.0F, (1.0F - shown) * 10.0F);
		this.extractBox(graphics, box, shown);
		this.extractText(graphics, box, now, shown);

		if (this.asks()) {
			for (int i = 0; i < this.part.answers().size(); i++) {
				this.extractAnswer(graphics, box, i, now);
			}
		}

		graphics.pose().popMatrix();
	}

	private void extractBox(GuiGraphicsExtractor graphics, Box box, float shown) {
		RexStyle.box(graphics, box.x, box.y, box.width, box.height, ARGB.color(shown * 0.9F, 0x3A3532), ARGB.color(shown * 0.84F, 0x1C1917), ARGB.color(shown * 0.94F, 0x050505));
		// Glowing like the edge of hot iron, and colder to the right
		sideways(graphics, box.x + 1, box.y, box.width * 2 / 3, 1, ARGB.color(shown, this.look.accent), this.look.accent & 0xFFFFFF);

		Component name = RexStyle.styled(this.title);
		Component role = this.text.line("role");
		int nameWidth = this.font.width(name);
		int plate = nameWidth + Math.round(this.font.width(role) * 0.75F) + 25;
		int y = box.y - 9;
		RexStyle.box(graphics, box.x + 9, y, plate, 17, ARGB.color(shown, this.look.tone(0x5A3D22)), ARGB.color(shown, this.look.tone(0x2A1D13)), ARGB.color(shown, this.look.tone(0x0E0B09)));
		graphics.fill(box.x + 9, y + 1, box.x + 11, y + 16, ARGB.color(shown, this.look.accent));
		graphics.text(this.font, name, box.x + 17, y + 5, ARGB.color(shown, 0xFFFFFF), false);
		small(graphics, role, box.x + 23 + nameWidth, y + 6.3F, 0.75F, ARGB.color(shown, this.look.tone(0xC9A98A)), this.font);
	}

	private void extractText(GuiGraphicsExtractor graphics, Box box, float now, float shown) {
		boolean complete = this.completeAt >= 0;
		this.typing.extract(graphics, box.x + PADDING, box.y + 13, LINE, complete ? Integer.MAX_VALUE : this.typing.typed(now - this.typedAt), ARGB.color(shown, 0xF4EFE9));

		if (complete && !this.asks() && !this.isClosing()) {
			float beat = 0.5F + 0.5F * Mth.cos((now - this.completeAt) * 0.42F);
			int arrowX = box.x + box.width - 15;
			int arrowY = box.y + box.height - 11 + Math.round(beat);

			for (int row = 0; row < 4; row++) {
				graphics.fill(arrowX + row, arrowY + row, arrowX + 7 - row, arrowY + row + 1, ARGB.color(shown * (0.35F + 0.65F * beat), this.look.accent));
			}
		}

		Component skip = this.text.line(this.first ? "skip" : "leave");
		float skipWidth = this.font.width(skip) * 0.8F;
		small(graphics, skip, box.x + box.width - skipWidth - 4.0F, 8.0F, 0.8F, ARGB.color(shown * 0.7F, 0xFFFFFF), this.font);
	}

	private void extractAnswer(GuiGraphicsExtractor graphics, Box box, int number, float now) {
		// One after the other
		float in = smooth((now - this.completeAt - number * 1.3F) / 5.0F);

		if (in <= 0.02F) {
			return;
		}

		boolean lit = this.picked == number;
		int x = box.answersX + Math.round((1.0F - in) * 14.0F) - (lit ? 3 : 0);
		int y = box.answersY + number * (ANSWER + 3);
		int right = box.answersX + box.answersWidth;
		RexStyle.box(graphics, x, y, right - x, ANSWER, ARGB.color(in, lit ? this.look.accent : 0x4A443F), ARGB.color(in * 0.92F, lit ? this.look.tone(0x4A2C14) : 0x211E1C), ARGB.color(in * 0.95F, lit ? this.look.tone(0x24140A) : 0x0A0909));
		graphics.fill(x + 1, y + 1, x + 15, y + ANSWER - 1, ARGB.color(in, lit ? this.look.accent : 0x332E2A));
		Component digit = RexStyle.text(String.valueOf(number + 1));
		graphics.text(this.font, digit, x + 8 - this.font.width(digit) / 2, y + 5, ARGB.color(in, lit ? this.look.tone(0x201005) : this.look.tone(0xD8C6B4)), false);
		graphics.text(this.font, RexStyle.fit(this.font, this.answerText(number), right - x - 24), x + 21, y + 5, ARGB.color(in, lit ? 0xFFFFFF : 0xDDD6CF), false);
	}

	/** From one colour on the left to another on the right. */
	static void sideways(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int from, int to) {
		int steps = 48;

		for (int i = 0; i < steps; i++) {
			graphics.fill(x + width * i / steps, y, x + width * (i + 1) / steps, y + height, ARGB.srgbLerp((float) i / steps, from, to));
		}
	}

	static void small(GuiGraphicsExtractor graphics, Component text, float x, float y, float scale, int color, Font font) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		graphics.text(font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	/** For the narrator: the line, and what can be answered. */
	@Override
	public Component getNarrationMessage() {
		MutableComponent all = Component.empty().append(this.title).append(": ").append(this.typing.text());

		for (int i = 0; i < this.part.answers().size() && this.line == this.part.lines().size() - 1; i++) {
			all.append(CommonComponents.NEW_LINE).append((i + 1) + ": ").append(this.answerText(i));
		}

		return all;
	}

	@Override
	protected boolean shouldNarrateNavigation() {
		return false;
	}
}
