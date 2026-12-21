package dev.villageheart.client.heart;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The main action of a page of the Heart book (#155), drawn as a red ribbon banner: a red band with forked ends folded behind it, cream
 * writing with a dark shadow. It is a {@link PageButton} in every other way (the same height, the label shortened with "…" when too long,
 * the layout check of its label, tooltips, client tests that press it by its label). A button that cannot be pressed is a faded banner.
 */
@Environment(EnvType.CLIENT)
final class BannerButton extends PageButton {
	/**
	 * The left end, 8 x 14, palette letters: {@code k} the outline, {@code h} the band's lit top, {@code b} the band, {@code s} its shaded
	 * foot, {@code d} and {@code D} the forked tail behind it, {@code f} the fold's shadow. The right end is the same, mirrored; the band
	 * between them is {@link #MIDDLE} in every column.
	 */
	private static final String[] END = {
			"....kkkk",
			"....khhh",
			"kkkkkbbb",
			"kdddkbbb",
			"kdddkbbb",
			".kddkbbb",
			"..kdkbbb",
			"...kkbbb",
			"...kkbbb",
			"..kdkbbb",
			".kddksss",
			"kdddkkkk",
			"kDDDDfk.",
			"kkkkkkk.",
	};
	private static final String MIDDLE = "khbbbbbbbbsk..";
	private static final int ENDS = 8;
	/** The room the forked ends take from the label, either side. */
	private static final int PAD = 7;

	private static final int[] ON = palette(0xFF3A0C08, 0xFFCC5446, 0xFFA8302A, 0xFF7E1E1A, 0xFF862420, 0xFF6A1A16, 0xFF2A0806);
	private static final int[] HOT = palette(0xFF3A0C08, 0xFFDC6A5A, 0xFFBC3C32, 0xFF8A241E, 0xFF862420, 0xFF6A1A16, 0xFF2A0806);
	private static final int[] OFF = palette(0xFF5A4038, 0xFFB49484, 0xFF9C7C6E, 0xFF806458, 0xFF86685C, 0xFF705650, 0xFF4A3430);
	private static final int LABEL = 0xFFF6E7C1, LABEL_SHADOW = 0xFF3A0C08, LABEL_OFF = 0xFFDCCCB4;

	BannerButton(Component label, int width, OnPress onPress) {
		super(label, width, onPress);
	}

	/** Colours by letter: k h b s d D f. */
	private static int[] palette(int... c) { return c; }

	private static int colour(int[] pal, char ch) {
		return switch (ch) {
			case 'k' -> pal[0];
			case 'h' -> pal[1];
			case 'b' -> pal[2];
			case 's' -> pal[3];
			case 'd' -> pal[4];
			case 'D' -> pal[5];
			case 'f' -> pal[6];
			default -> 0;
		};
	}

	/** The width a label needs to be read whole on a banner. */
	static int widthFor(Font font, Component label) { return font.width(label.getString()) + 2 * PAD + 4; }

	@Override
	int innerWidth() { return getWidth() - 2 * PAD; }

	@Override
	protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		int x0 = getX(), y0 = getY(), w = getWidth();
		boolean on = isActive();
		int[] pal = !on ? OFF : isHoveredOrFocused() ? HOT : ON;
		for (int y = 0; y < H; y++) {
			// the band between the ends: one run a row
			int c = colour(pal, MIDDLE.charAt(y));
			if (c != 0) g.fill(x0 + ENDS, y0 + y, x0 + w - ENDS, y0 + y + 1, c);
			for (int side = 0; side < 2; side++) {
				String row = END[y];
				int x = 0;
				while (x < ENDS) {
					char ch = row.charAt(x);
					int run = 1;
					while (x + run < ENDS && row.charAt(x + run) == ch) run++;
					int col = colour(pal, ch);
					if (col != 0) {
						int a = side == 0 ? x0 + x : x0 + w - x - run, b = a + run;
						g.fill(a, y0 + y, b, y0 + y + 1, col);
					}
					x += run;
				}
			}
		}
		Font font = Minecraft.getInstance().font;
		String s = shownLabel(font);
		int tx = x0 + (w - font.width(s)) / 2 + 1, ty = y0 + 2;
		g.drawString(font, s, tx + 1, ty + 1, on ? LABEL_SHADOW : pal[0], false);
		g.drawString(font, s, tx, ty, on ? LABEL : LABEL_OFF, false);
	}
}
