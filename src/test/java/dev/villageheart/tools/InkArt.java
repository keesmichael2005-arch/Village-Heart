package dev.villageheart.tools;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Heart screen's icons as brown ink drawings on its parchment pages (#155): a dark ink outline, a mid ink for shading on the side away
 * from the light (the light comes from the top left), a light wash, and one accent colour per icon. Status keeps its meaning colours: a tick
 * green, a cross and a stop red, a warning amber. These sprites are drawn only by the Heart screen; paths match
 * {@code dev.villageheart.client.art.ModTextures}. Small icons are 8 x 8, the needs 16 x 16 (the item slot they replace).
 *
 * <p>Grid letters: {@code .} clear, {@code o} dark ink, {@code m} mid ink, {@code l} a light wash, {@code w} the paper's highlight;
 * {@code x} the accent, {@code X} its dark, {@code y} its light. Rows may be written short: they are padded with clear pixels.
 */
public final class InkArt {
	private InkArt() {}

	public static final int INK = 0xFF3B2A1A, MID = 0xFF7A5A36, WASH = 0xFFDCC69A, PAPER_HI = 0xFFFBF5E2;

	/** An accent: its colour, its dark and its light. */
	record Accent(int x, int dark, int light) {}

	static final Accent RED = new Accent(0xFFC0392B, 0xFF7E1F16, 0xFFE8705E);
	static final Accent GREEN = new Accent(0xFF3F8F2A, 0xFF2A5E1C, 0xFF86C25E);
	static final Accent AMBER = new Accent(0xFFD08A1E, 0xFF8C5A10, 0xFFF0C060);
	static final Accent GOLD = new Accent(0xFFC99A2E, 0xFF7C5A14, 0xFFF0D27A);
	static final Accent BLUE = new Accent(0xFF3D6FB0, 0xFF24467A, 0xFF86AEDC);
	static final Accent IRON = new Accent(0xFF9AA4AE, 0xFF5E6872, 0xFFD8DEE4);
	static final Accent WOOD = new Accent(0xFFA0703A, 0xFF6E4A22, 0xFFC89A60);
	static final Accent EMERALD = new Accent(0xFF2FA05A, 0xFF1C6A38, 0xFF8EE0A8);

	private static final String H = "heart/";

	public static Map<String, BufferedImage> sprites() {
		Map<String, BufferedImage> m = new LinkedHashMap<>();
		// the bookmark icons (on the ribbons too: the wash keeps them readable on the cloth)
		put(m, "tab_overview", RED, heart());
		put(m, "tab_villagers", WOOD,
				"..ooo",
				".olllo",
				".olwlo",
				".ollmo",
				"..ooo",
				".oxxxo",
				"oxxxXXo",
				"oxxxXXo");
		put(m, "tab_buildings", RED, house());
		put(m, "tab_stockpile", GOLD, chest());
		put(m, "tab_ranks", GOLD, crown());
		put(m, "tab_guide", RED,
				"ooooooo",
				"omllllmo",
				".olmmllo",
				".ollllo",
				".olmmlo",
				".ollllo",
				"oxxooooo",
				"oXXo");
		put(m, "tab_charts", RED,
				"oooooooo",
				"owwwwwxo",
				"owwwwxwo",
				"owxwxwwo",
				"oxwxwwwo",
				"owwwwwwo",
				"ommmmmmo",
				"oooooooo");
		// tiers: a hut, a bell, a tower with a flag
		put(m, "tier_hamlet", WOOD,
				"",
				"...oo",
				"..oxxo",
				".oxxxXo",
				"oooooooo",
				".ollomo",
				".ollomo",
				".oooooo");
		put(m, "tier_village", GOLD,
				"...oo",
				"...oo",
				"..oyxo",
				"..oyxo",
				".oyxxXo",
				".oxxxXo",
				"oooooooo",
				"...oo");
		put(m, "tier_town", RED,
				"...oxx",
				"...oXx",
				"...o",
				"..oooo",
				".ollllo",
				".olwwlo",
				".ollllo",
				"oooooooo");
		// ranks: a crown with a jewel, a key, a cottage door, a traveller's hat
		put(m, "rank_owner", GOLD,
				"o..o..o",
				"yo.y.oy",
				"xyoxoyx",
				"xxxxxxx",
				"xwxXxwx",
				"XXXXXXX",
				"ooooooo");
		put(m, "rank_steward", GOLD,
				".ooo",
				"oyxXo",
				"oxoXo",
				"oXXXo",
				".oxo",
				".oxo",
				".oxoo",
				".oxXo");
		put(m, "rank_resident", WOOD,
				"..oooo",
				".oxxxXo",
				"oxxxxXXo",
				"oooooooo",
				".ollomo",
				".ollomo",
				".ollomo",
				".oooooo");
		put(m, "rank_visitor", WOOD,
				"",
				"..oooo",
				".oyxxXo",
				".oxxxXo",
				"oooooooo",
				"oXXXXXXo",
				".oooooo");
		// goals, alerts, status
		put(m, "goal_met", GREEN, tick());
		put(m, "goal_open", RED, box(false));
		put(m, "alert_danger", RED, bang());
		put(m, "alert_warning", AMBER, bang());
		put(m, "status_valid", GREEN, tick());
		put(m, "status_invalid", RED,
				"xo....xo",
				".xo..xo",
				"..xoxo",
				"...xo",
				"..xoxo",
				".xo..xo",
				"xo....xo");
		put(m, "status_unchecked", RED, box(true));
		put(m, "status_progress", IRON, hammer());
		put(m, "status_waiting", AMBER,
				"oooooooo",
				".omllmo",
				"..oyyo",
				"...oo",
				"...oo",
				"..oxXo",
				".oxxxXo",
				"oooooooo");
		put(m, "status_blocked", RED,
				"..oooo",
				".oxxxxo",
				"oxyxxxXo",
				"owwwwwwo",
				"oxxxxxXo",
				".oxxxXo",
				"..oooo");
		// jobs: the same thing as the villager's badge and the building's icon
		put(m, "job_farmer", GOLD, wheat());
		put(m, "job_lumberjack", IRON, axe());
		put(m, "job_cook", RED, pot());
		put(m, "job_builder", IRON, hammer());
		put(m, "job_miner", IRON, pick());
		put(m, "job_rancher", RED, barn());
		put(m, "job_guard", BLUE, shield());
		put(m, "job_merchant", EMERALD, gem());
		put(m, "job_blacksmith", IRON, anvil());
		// buildings
		put(m, "building_house", RED, house());
		put(m, "building_storage", GOLD, chest());
		put(m, "building_farmhouse", GOLD, wheat());
		put(m, "building_lumber_camp", IRON, axe());
		put(m, "building_kitchen", RED, pot());
		put(m, "building_builders_hut", IRON, hammer());
		put(m, "building_mine", IRON, pick());
		put(m, "building_barn", RED, barn());
		put(m, "building_barracks", BLUE, shield());
		put(m, "building_market", EMERALD, gem());
		put(m, "building_smithy", IRON, anvil());
		put(m, "building_mineshaft", WOOD,
				"oooooooo",
				"oxxxxxXo",
				"oXo..oXo",
				"oxo..oXo",
				"oxo..oXo",
				"oxo..oXo",
				"oxo..oXo",
				"ooo..ooo");
		put(m, "building_tavern", AMBER,
				".www",
				"owwwwo",
				"oxxxXoo",
				"oyxxXo.o",
				"oyxxXo.o",
				"oxxxXoo",
				"oXXXXo",
				".oooo");
		put(m, "building_pen", GREEN,
				"o..o..o",
				"ommmmmmo",
				"o..o..o",
				"o..o..o",
				"ommmmmmo",
				"o..o..o",
				"xyxXxyxX");
		put(m, "building_chopping_flag", RED,
				".o",
				".oxxxxo",
				".oxyxXo",
				".oxxxXo",
				".oXXXXo",
				".o",
				".o",
				"ooo");
		put(m, "building_training_yard", RED,
				"..oooo",
				".oxxxxo",
				"oxwwwwXo",
				"oxwxxwXo",
				"oxwwwwXo",
				".oXXXXo",
				"..oooo",
				"...om");
		// the caravan's lines on the Market (#155): a covered cart, a shield, a chest, a sealed scroll, a quill
		put(m, "caravan_cart", WOOD,
				"..oooo",
				".oyyxXo",
				"oyxxxxXo",
				"oooooooo",
				"olllllmo",
				"oooooooo",
				"omo..omo",
				".o....o");
		put(m, "caravan_shield", BLUE, shield());
		put(m, "caravan_chest", GOLD, chest());
		put(m, "caravan_scroll", RED,
				".oooooo",
				"owllllmo",
				".olmmlo",
				".ollllo",
				".olmmlo",
				".ollxXo",
				"owllXXmo",
				".oooooo");
		put(m, "caravan_quill", AMBER,
				"......oo",
				".....oyo",
				"....oyxo",
				"...oyxXo",
				"..oyxXo",
				"..oxXo",
				".om",
				"om");
		// needs, drawn at the 16 px item slot
		m.put(GuiArt.ROOT + H + "need_food.png", icon(16, AMBER,
				"",
				"",
				"",
				"",
				"....oooooooo",
				"...oyyyyyyyyo",
				"..oyxoxxoxxoxo",
				".oyxxxoxxoxxoxo",
				".oxxxxxxxxxxxXo",
				".oxxxxxxxxxxXXo",
				"..oXXXXXXXXXXo",
				"...oooooooooo"));
		m.put(GuiArt.ROOT + H + "need_bed.png", icon(16, RED,
				"",
				"",
				"",
				"",
				".oo",
				".omo",
				".omo",
				".omooooooooooo",
				".omwwwloyxxxxxXo",
				".omwwwloxxxxxXXo",
				".oooooooooooooo",
				".omllllllllllmo",
				".oo..........oo"));
		m.put(GuiArt.ROOT + H + "need_pay.png", icon(16, EMERALD,
				"",
				"",
				"",
				".......oo",
				"......oyyo",
				".....oyxxXo",
				"....oyxxxXXo",
				"...oyxxxxXXXo",
				"...oxxxxxXXXo",
				"....oxxxXXXo",
				".....oxXXXo",
				"......oXXo",
				".......oo"));
		return m;
	}

	private static String[] heart() {
		return new String[] {
				".oo.oo",
				"oyxoxxo",
				"oyxxxxXo",
				"oxxxxXXo",
				".oxxXXo",
				"..oxXo",
				"...oo"};
	}

	private static String[] house() {
		return new String[] {
				"...oo",
				"..oyxo",
				".oyxxXo",
				"oxxxxXXo",
				"oooooooo",
				".olwlomo",
				".olllomo",
				".ooooooo"};
	}

	private static String[] chest() {
		return new String[] {
				".oooooo",
				"olllllmo",
				"oxxxxxXo",
				"oooyyooo",
				"olllllmo",
				"olllllmo",
				"ommmmmmo",
				".oooooo"};
	}

	private static String[] crown() {
		return new String[] {
				"o..o..o",
				"yo.y.oy",
				"xyoxoyx",
				"xxxxxxx",
				"xxxxxxx",
				"XXXXXXX",
				"ooooooo"};
	}

	private static String[] tick() {
		return new String[] {
				"......xX",
				".....xXo",
				"x...xXo",
				"Xx.xXo",
				".XxXo",
				"..Xo",
				"...o"};
	}

	private static String[] box(boolean dot) {
		return new String[] {
				".oooooo",
				".o....mo",
				".o....mo",
				dot ? ".o.xx.mo" : ".o....mo",
				dot ? ".o.xX.mo" : ".o....mo",
				".o....mo",
				".ommmmmo",
				".oooooo"};
	}

	private static String[] bang() {
		return new String[] {
				"..oooo",
				"..oxxo",
				"..oxxo",
				"..oxXo",
				"..oxXo",
				"...oo",
				"..oxxo",
				"..oooo"};
	}

	private static String[] hammer() {
		return new String[] {
				"oooooo",
				"oyxxxXo",
				"oXXXXXo",
				".oommo",
				"..omo",
				"..omo",
				"..omo",
				"..ooo"};
	}

	private static String[] wheat() {
		return new String[] {
				"..o..o",
				".oyo.oyo",
				"..oxooxo",
				".oyxxxo",
				"..oxXo",
				"...om",
				"...om",
				"...oo"};
	}

	private static String[] axe() {
		return new String[] {
				"....ooo",
				"...oyxXo",
				"..ooxXo",
				".omoXo",
				"omo.o",
				"mo",
				"o"};
	}

	private static String[] pot() {
		return new String[] {
				"..m..m",
				".m..m",
				"oooooooo",
				".oyxxxXo",
				".oxxxxXo",
				".oxxxXXo",
				"..oooooo",
				"..o..o"};
	}

	private static String[] pick() {
		return new String[] {
				".oooo",
				"oyxxXo",
				"oo.omXo",
				"...omoXo",
				"..omo.oo",
				".omo",
				"omo",
				"oo"};
	}

	private static String[] barn() {
		return new String[] {
				"..oooo",
				".oxxxXo",
				"oxxxxxXo",
				"oooooooo",
				"oxwoowXo",
				"oxowwoXo",
				"oxwoowXo",
				"oooooooo"};
	}

	private static String[] shield() {
		return new String[] {
				"oooooooo",
				"oyxxxxXo",
				"oxxwwxXo",
				"oxxwwxXo",
				"oxxxxXXo",
				".oxxXXo",
				"..oXXo",
				"...oo"};
	}

	private static String[] gem() {
		return new String[] {
				"..oooo",
				".oyyxXo",
				"oyxxxxXo",
				"oxxxxXXo",
				".oxxXXo",
				"..oXXo",
				"...oo"};
	}

	private static String[] anvil() {
		return new String[] {
				"oooooooo",
				"oyyxxxXo",
				"ooxxxXoo",
				"..oxXo",
				".ooxXoo",
				"oxxxxxXo",
				"oooooooo"};
	}

	private static void put(Map<String, BufferedImage> m, String name, Accent a, String... rows) {
		m.put(GuiArt.ROOT + H + name + ".png", icon(8, a, rows));
	}

	/** A {@code size} x {@code size} icon from rows that may be short (padded with clear pixels at the right and the bottom). */
	static BufferedImage icon(int size, Accent a, String... rows) {
		if (rows.length > size) throw new IllegalStateException("icon has " + rows.length + " rows");
		BufferedImage img = ArtKit.image(size, size);
		for (int y = 0; y < rows.length; y++) {
			String row = rows[y];
			if (row.length() > size) throw new IllegalStateException("row too wide: '" + row + "'");
			for (int x = 0; x < row.length(); x++) {
				int c = switch (row.charAt(x)) {
					case '.', ' ' -> 0;
					case 'o' -> INK;
					case 'm' -> MID;
					case 'l' -> WASH;
					case 'w' -> PAPER_HI;
					case 'x' -> a.x();
					case 'X' -> a.dark();
					case 'y' -> a.light();
					default -> throw new IllegalStateException("unknown ink '" + row.charAt(x) + "' in '" + row + "'");
				};
				if (c != 0) img.setRGB(x, y, c);
			}
		}
		return img;
	}
}
