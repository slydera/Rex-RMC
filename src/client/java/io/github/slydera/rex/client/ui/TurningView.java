package io.github.slydera.rex.client.ui;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** A place for something in 3D. It turns by itself, or with the mouse, and the wheel brings it closer. */
public abstract class TurningView extends AbstractWidget {
	private static final float TURN_PER_SECOND = 32.0F;
	private static final float START_YAW = 25.0F;
	private static final float MAX_ZOOM = 3.0F;
	/** How long it stays as the player has left it. */
	private static final long REST_MILLIS = 2500;
	/** How long something takes to spin in after it was chosen. */
	private static final float ARRIVAL_MILLIS = 700.0F;

	private final float usualPitch;
	private float yaw = START_YAW;
	private float pitch;
	private float zoom = 1.0F;
	private boolean held;
	private long heldUntil;
	private long arrivedAt = Util.getMillis();
	private long lastFrame = Util.getMillis();

	/** @param usualPitch from how far above one looks at it, in degrees */
	protected TurningView(int x, int y, int width, int height, Component message, float usualPitch) {
		super(x, y, width, height, message);
		this.usualPitch = usualPitch;
		this.pitch = usualPitch;
	}

	/** Shows it off once more. */
	public void arrive() {
		this.arrivedAt = Util.getMillis();
		this.yaw = START_YAW;
		this.pitch = this.usualPitch;
		this.zoom = 1.0F;
		this.heldUntil = 0L;
	}

	/** Takes over how it is turned when the window has changed its size. */
	public void continueFrom(TurningView other) {
		this.yaw = other.yaw;
		this.pitch = other.pitch;
		this.zoom = other.zoom;
		this.heldUntil = other.heldUntil;
		this.arrivedAt = other.arrivedAt;
	}

	/** Once in every frame, before anything is drawn. */
	protected final void turn() {
		long now = Util.getMillis();
		float seconds = Math.min(now - this.lastFrame, 200L) / 1000.0F;
		this.lastFrame = now;

		if (!this.held && now >= this.heldUntil) {
			this.yaw += TURN_PER_SECOND * seconds;
			this.pitch = Mth.lerp(1.0F - (float) Math.exp(-3.0F * seconds), this.pitch, this.usualPitch);
		}
	}

	/** How much is left of its arrival: 1 at first, and soon 0. */
	private float missing() {
		float arrived = Mth.clamp((Util.getMillis() - this.arrivedAt) / ARRIVAL_MILLIS, 0.0F, 1.0F);
		return (float) Math.pow(1.0F - arrived, 3.0);
	}

	/** In degrees. */
	protected final float shownYaw() {
		return this.yaw - this.missing() * 270.0F;
	}

	/** In degrees, more is from above. */
	protected final float shownPitch() {
		return this.pitch;
	}

	/** How large it is, compared to how it fits. */
	protected final float shownSize() {
		return this.zoom * (1.0F - 0.45F * this.missing());
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		this.held = true;
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		this.yaw += (float) dx * 1.6F;
		this.pitch = Mth.clamp(this.pitch + (float) dy * 1.2F, -80.0F, 80.0F);
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		this.held = false;
		this.heldUntil = Util.getMillis() + REST_MILLIS;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		this.zoom = Mth.clamp(this.zoom * (float) Math.pow(1.15, scrollY), 0.7F, MAX_ZOOM);
		return true;
	}

	@Override
	public void playDownSound(SoundManager soundManager) {
		// It is not a button
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, this.getMessage());
	}
}
