package dev.villageheart.tools;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * GUI sprites of the Builder's Table (and the staged activity badges). They are 8x8 and drawn at 8 so they stay crisp
 * beside 9px text. Paths match {@code dev.villageheart.client.art.ModTextures}. Ink outlines are recolored to cream
 * after drawing: those panels are near-black, and #120C10 disappears on them. The Heart screen's icons are brown ink
 * on its parchment pages instead: {@link InkArt} (#155).
 */
public final class GuiArt {
	private GuiArt() {}

	public static final String ROOT = "textures/gui/sprites/";

	public static Map<String, BufferedImage> sprites() {
		Map<String, BufferedImage> m = new LinkedHashMap<>();
		// table
		put8(m, "table/blueprint", new String[] {
				".oooooo.", ".ollllo.", ".ollolo.", ".ollllo.", ".ollllo.", ".obbbbo.", ".oooooo.", "........"});
		put8(m, "table/locked", new String[] {
				"..oooo..", "..o..o..", "..o..o..", ".oooooo.", ".oGGGGo.", ".oGGGGo.", ".oooooo.", "........"});
		put8(m, "table/materials", new String[] {
				".oCCCCo.", ".oCCCCo.", "oooooooo", ".oCaCCo.", ".oCCCCo.", ".oooooo.", "........", "........"});
		lightOutlines(m);
		return m;
	}

	/** Activity badges for m19 and m25. Nothing on this branch blits them; they are written to the staging folder. */
	public static Map<String, BufferedImage> stagedSprites() {
		Map<String, BufferedImage> m = new LinkedHashMap<>();
		put8(m, "heart/activity_smithing", anvil());
		put8(m, "heart/activity_needs_material",
				".iiiiii.",
				".iIIIIi.",
				".iIIIIi.",
				".iiiiii.",
				"...RR...",
				"..RRRR..",
				"...RR...",
				"........");
		put8(m, "heart/activity_needs_villagers",
				".oo..oo.",
				"oii..iio",
				"o..oo..o",
				".oo..oo.",
				"........",
				".RRRRRR.",
				"........",
				"........");
		put8(m, "heart/activity_golem", new String[] {
				".oooooo.", ".oiiiio.", ".oiRRio.", ".oiiiio.", ".oiiiio.", ".oooooo.", ".oIIIIo.", ".oooooo."});
		put8(m, "heart/activity_shelter", new String[] {
				"...CC...", "..CCCC..", ".CCCCCC.", "CCCCCCCC", ".oPPPPo.", ".oPPPPo.", "..oooo..", "........"});
		put8(m, "heart/activity_no_shelter", new String[] {
				"...CC...", "..CCCC..", ".CCRCCC.", "CCRRRCCC", ".oRPRPo.", ".oRRRPo.", "..oooo..", "........"});
		lightOutlines(m);
		return m;
	}

	/** Cream instead of ink, so the silhouette survives the dark list and the selected row. */
	private static void lightOutlines(Map<String, BufferedImage> m) {
		for (Map.Entry<String, BufferedImage> e : m.entrySet()) {
			BufferedImage img = e.getValue();
			if (img.getWidth() != img.getHeight()) throw new IllegalStateException(e.getKey() + " not square");
			for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
				if (img.getRGB(x, y) == ArtKit.INK) img.setRGB(x, y, ArtKit.CREAM);
			}
		}
	}

	private static void put8(Map<String, BufferedImage> m, String path, String... rows) {
		if (rows.length != 8) throw new IllegalStateException(path);
		for (String row : rows) if (row.length() != 8) throw new IllegalStateException(path + " '" + row + "'");
		m.put(ROOT + path + ".png", ArtKit.sprite(rows));
	}









	private static String[] anvil() {
		return new String[] {".ssssss.", ".sIIIIs.", "..sIIs..", "..sIIs..", ".ssssss.", "ssssssss", "........", "........"};
	}



}
