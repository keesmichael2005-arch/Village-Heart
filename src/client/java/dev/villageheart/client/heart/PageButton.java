package dev.villageheart.client.heart;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * A button written on a page of the Heart book (#148): a small parchment button with dark ink, 14 pixels high, so a page has room for its
 * words and its buttons. It is a vanilla {@link Button} in every other way (tooltips, narration, keyboard, client tests that press it by
 * its label). A label wider than the button is shortened with "…"; the screen gives such a button a tooltip with the whole label. A page's
 * main action is a {@link BannerButton} (#155).
 */
@Environment(EnvType.CLIENT)
class PageButton extends Button {
	static final int H = 14;
	private static final int EDGE = 0xFF5A4528, FACE = 0xFFC6B48A, FACE_HOT = 0xFFD8C69C, FACE_OFF = 0xFFD9CDB0, LIGHT = 0xFFE6D7B0,
			SHADE = 0xFF9C8760, INK = 0xFF3B2A1A, INK_OFF = 0xFF9C8763;

	PageButton(Component label, int width, OnPress onPress) {
		super(0, 0, width, H, label, onPress, DEFAULT_NARRATION);
	}

	/** The room inside the button for its label. */
	int innerWidth() { return getWidth() - 6; }

	private boolean hasTip;

	@Override
	public void setTooltip(net.minecraft.client.gui.components.Tooltip tooltip) {
		super.setTooltip(tooltip);
		hasTip = tooltip != null;
	}

	/** Whether the button has a tooltip of its own. */
	boolean hasTooltip() { return hasTip; }

	/** The label as it is drawn: whole when it fits inside the button, else shortened with "…". */
	String shownLabel(Font font) { return fit(font, getMessage().getString(), innerWidth()); }

	/** Whether the whole label fits. */
	boolean fits(Font font) { return font.width(getMessage().getString()) <= innerWidth(); }

	/** {@code s} whole when it is at most {@code maxW} wide, else cut and ended with "…" so it is. */
	static String fit(Font font, String s, int maxW) {
		if (font.width(s) <= maxW) return s;
		return font.plainSubstrByWidth(s, Math.max(0, maxW - font.width("…"))).stripTrailing() + "…";
	}

	/** The width a label needs to be read whole. */
	static int widthFor(Font font, Component label) { return font.width(label.getString()) + 10; }

	@Override
	protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		int x0 = getX(), y0 = getY(), x1 = x0 + getWidth(), y1 = y0 + getHeight();
		boolean on = isActive();
		boolean hot = on && isHoveredOrFocused();
		g.fill(x0, y0, x1, y1, EDGE);
		g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, on ? (hot ? FACE_HOT : FACE) : FACE_OFF);
		if (on) {
			g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, LIGHT);
			g.fill(x0 + 1, y0 + 1, x0 + 2, y1 - 1, LIGHT);
			g.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, SHADE);
			g.fill(x1 - 2, y0 + 1, x1 - 1, y1 - 1, SHADE);
		}
		Font font = Minecraft.getInstance().font;
		String s = shownLabel(font);
		int ty = y0 + (getHeight() - 8) / 2;
		g.drawString(font, s, x0 + (getWidth() - font.width(s)) / 2, ty, on ? INK : INK_OFF, false);
	}
}
