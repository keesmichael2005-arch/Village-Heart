package dev.villageheart.core.heart;

/**
 * How wide writing is in Minecraft's default font (1.21.11, {@code assets/minecraft/textures/font/ascii.png} and the space provider), in GUI
 * pixels: each glyph's drawn width plus one pixel of spacing, a space 4. Printable ASCII only, so a unit test can check that a line the
 * Heart book writes fits its page (Kees, 2026-12-21: nothing in the book is cut off). The Heart book's client test checks this table
 * against the real font, glyph by glyph.
 */
public final class BookFont {
	private BookFont() {}

	/** Advances of {@code ' '} (32) to {@code '~'} (126). */
	private static final int[] ADVANCE = new int[127];

	static {
		java.util.Arrays.fill(ADVANCE, 32, 127, 6);
		set(4, " \"()*I[]t{}");
		set(2, "!',.:;i|");
		set(5, "<>fk");
		set(7, "@~");
		set(3, "`l");
	}

	private static void set(int w, String chars) {
		for (char c : chars.toCharArray()) ADVANCE[c] = w;
	}

	/** The width of one printable ASCII character. */
	public static int width(char c) {
		if (c < 32 || c > 126) throw new IllegalArgumentException("not in the width table: U+" + Integer.toHexString(c));
		return ADVANCE[c];
	}

	/** The width of {@code s} as the default font draws it on one line. */
	public static int width(String s) {
		int w = 0;
		for (int i = 0; i < s.length(); i++) w += width(s.charAt(i));
		return w;
	}
}
