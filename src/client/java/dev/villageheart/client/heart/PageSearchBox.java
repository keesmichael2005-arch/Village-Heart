package dev.villageheart.client.heart;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * A search box written on a page of the Heart book (#148): a light parchment field with a dark edge, the size of a {@link PageButton}, dark
 * ink and no text shadow, instead of the black vanilla box. Its placeholder is the longest of the given ones that fits inside it. It is a
 * vanilla {@link EditBox} in every other way; the field is drawn around the box, whose own bounds are the writing inside the edge.
 */
@Environment(EnvType.CLIENT)
final class PageSearchBox extends EditBox {
	/** The room between the field's edge and the writing: at the left and the right (the edge and a pixel), and at the top. */
	static final int PAD = 2, PAD_END = 2, PAD_Y = 3;
	private static final int EDGE = 0xFF5A4528, EDGE_FOCUS = 0xFF3B2A1A, FACE = 0xFFF6EDD3;
	private final Font font;
	private final Component placeholder;

	/** A field at ({@code x}, {@code y}), {@code w} wide; {@code placeholders} from the longest to the shortest. */
	PageSearchBox(Font font, int x, int y, int w, Component narration, Component... placeholders) {
		super(font, x + PAD, y + PAD_Y, w - PAD - PAD_END, PageButton.H - PAD_Y, narration);
		this.font = font;
		setBordered(false);
		setTextColor(HeartScreen.INK);
		setTextShadow(false);
		Component pick = placeholders[placeholders.length - 1];
		for (Component p : placeholders) {
			if (font.width(p.getString()) <= getInnerWidth()) {
				pick = p;
				break;
			}
		}
		placeholder = pick;
	}

	/** The placeholder shown while the box is empty. */
	Component placeholder() { return placeholder; }

	@Override
	public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		int x0 = getX() - PAD, y0 = getY() - PAD_Y, x1 = getX() + getWidth() + PAD_END, y1 = getY() + getHeight();
		g.fill(x0, y0, x1, y1, isFocused() ? EDGE_FOCUS : EDGE);
		g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, FACE);
		super.renderWidget(g, mouseX, mouseY, partialTick);
		if (getValue().isEmpty() && !isFocused()) g.drawString(font, placeholder, getX(), getY(), HeartScreen.FAINT, false);
	}
}
