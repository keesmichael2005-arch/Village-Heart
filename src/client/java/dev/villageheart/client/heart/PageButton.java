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
 * its label). A label wider than the button scrolls, like a vanilla button's.
 */
@Environment(EnvType.CLIENT)
final class PageButton extends Button {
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

	/** The label as it is drawn: today the whole label, scrolled to and fro inside the button when it is too long. */
	String shownLabel(Font font) { return getMessage().getString(); }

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
		String s = getMessage().getString();
		int color = on ? INK : INK_OFF;
		int inner = getWidth() - 6;
		int w = font.width(s);
		int ty = y0 + (getHeight() - 8) / 2;
		if (w <= inner) {
			g.drawString(font, s, x0 + (getWidth() - w) / 2, ty, color, false);
			return;
		}
		// too long: scroll it to and fro inside the button, as a vanilla button does
		int over = w - inner;
		double period = Math.max(over * 0.5, 3.0);
		double t = Math.sin(Math.PI / 2 * Math.cos(Math.PI * 2 * (net.minecraft.util.Util.getMillis() / 1000.0) / period)) / 2 + 0.5;
		int shift = (int) Math.round(t * over);
		g.enableScissor(x0 + 3, y0, x1 - 3, y1);
		g.drawString(font, s, x0 + 3 - shift, ty, color, false);
		g.disableScissor();
	}
}
