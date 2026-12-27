package io.github.slydera.rex.client.smith;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Text that appears letter by letter, with short breaks between sentences. It is wrapped as a whole, so no word jumps to the next row. */
final class Typing {
	/** In ticks. */
	private static final float LETTER = 0.58F;
	private static final float COMMA = 2.5F;
	private static final float SENTENCE = 6.0F;

	private final Font font;
	private final Component text;
	/** When each letter comes. */
	private final float[] times;
	private List<FormattedCharSequence> rows = List.of();
	private int width;

	Typing(Font font, Component text) {
		this.font = font;
		this.text = text;
		String string = text.getString();
		this.times = new float[string.length()];
		float time = 0.0F;

		for (int i = 0; i < string.length(); i++) {
			this.times[i] = time;
			boolean ends = i + 1 < string.length() && string.charAt(i + 1) == ' ';
			time += LETTER + (!ends ? 0.0F : switch (string.charAt(i)) {
				case ',', ':' -> COMMA;
				case '.', '!', '?' -> SENTENCE;
				default -> 0.0F;
			});
		}
	}

	Component text() {
		return this.text;
	}

	int length() {
		return this.times.length;
	}

	/** How many letters are there after that many ticks. */
	int typed(float ticks) {
		int count = 0;

		while (count < this.times.length && this.times[count] < ticks) {
			count++;
		}

		return count;
	}

	void fit(int width) {
		if (this.width != width) {
			this.width = width;
			this.rows = this.font.split(this.text, width);
		}
	}

	int rows() {
		return this.rows.size();
	}

	void extract(GuiGraphicsExtractor graphics, int x, int y, int lineHeight, int letters, int color) {
		this.extract(graphics, x, y, lineHeight, letters, color, false);
	}

	void extractCentered(GuiGraphicsExtractor graphics, int middle, int y, int lineHeight, int letters, int color) {
		this.extract(graphics, middle, y, lineHeight, letters, color, true);
	}

	private void extract(GuiGraphicsExtractor graphics, int x, int y, int lineHeight, int letters, int color, boolean centered) {
		int left = letters;

		for (FormattedCharSequence row : this.rows) {
			if (left <= 0) {
				return;
			}

			int limit = left;
			int[] count = new int[1];
			graphics.text(this.font, sink -> {
				int[] at = new int[1];
				return row.accept((position, style, codepoint) -> at[0]++ >= limit || sink.accept(position, style, codepoint));
			}, centered ? x - this.font.width(row) / 2 : x, y, color, false);
			row.accept((position, style, codepoint) -> {
				count[0]++;
				return true;
			});
			// The space at the end of a row is gone
			left -= count[0] + 1;
			y += lineHeight;
		}
	}
}
