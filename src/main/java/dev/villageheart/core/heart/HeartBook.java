package dev.villageheart.core.heart;

import dev.villageheart.core.Rank;
import java.util.Optional;

/**
 * The Heart screen as a book (#148, Kees 2026-12-20): an open leather book with two parchment pages, coloured bookmark ribbons on the right
 * edge instead of a row of tabs. Here are the rules the screen draws by: the bookmarks in order, which of the old tab indexes each one shows
 * (the indexes stay, append-only: the screen and its client tests still name tabs by them), who may open each one, when the page turns, and
 * where everything sits on a screen of a given size. The book has a fixed size; a screen too small for it draws it scaled down.
 */
public final class HeartBook {
	private HeartBook() {}

	/** The old tab indexes, one per kind of content. People shows two of them (Villagers and Population). */
	public static final int TAB_OVERVIEW = 0, TAB_VILLAGERS = 1, TAB_BUILDINGS = 2, TAB_STOCKPILE = 3, TAB_RANKS = 4, TAB_GUIDE = 5, TAB_TRADE = 6,
			TAB_POPULATION = 7, TAB_CHARTS = 8;
	/** How many tab indexes there are. */
	public static final int TABS = 9;

	/** The bookmarks top to bottom. Append only (Ctrl+number follows the order); Map (#138) comes next. */
	public enum Bookmark {
		VILLAGE("village", "tab_overview", 0xB03A2E, false, null, TAB_OVERVIEW),
		PEOPLE("people", "tab_villagers", 0x3D6FB0, true, Permission.VIEW_DETAILS, TAB_VILLAGERS, TAB_POPULATION),
		BUILDINGS("buildings", "tab_buildings", 0x5F8F2F, true, Permission.VIEW_DETAILS, TAB_BUILDINGS),
		STORES("stores", "tab_stockpile", 0xB08A2E, false, Permission.VIEW_DETAILS, TAB_STOCKPILE),
		MARKET("market", "building_market", 0x2F8F86, false, Permission.VIEW_DETAILS, TAB_TRADE),
		MEMBERS("members", "tab_ranks", 0x7D4FA0, true, Permission.MANAGE_RANKS, TAB_RANKS),
		GUIDE("guide", "tab_guide", 0xCF6A93, false, null, TAB_GUIDE),
		CHARTS("charts", "tab_charts", 0x343C86, false, Permission.VIEW_DETAILS, TAB_CHARTS);

		private final String id;
		private final String icon;
		private final int colour;
		private final boolean bigSketch;
		private final Permission gate;
		private final int[] tabs;

		Bookmark(String id, String icon, int colour, boolean bigSketch, Permission gate, int... tabs) {
			this.id = id;
			this.icon = icon;
			this.colour = colour;
			this.bigSketch = bigSketch;
			this.gate = gate;
			this.tabs = tabs;
		}

		/** Its ribbon's cloth, 0xRRGGBB: the illuminated letter's box on its spread is this colour too (#155). */
		public int colour() { return colour; }

		/** The ink sketch at the right end of its title row (#155): the sprite textures/gui/sprites/heart/{@code sketch}.png. */
		public String sketch() { return "sketch_" + id; }

		/**
		 * Whether its right page, with nothing chosen on the left yet, shows a bigger sketch ({@code sketch}_big.png) under its prompt
		 * instead of blank paper: People, Buildings and Members (#155).
		 */
		public boolean bigSketch() { return bigSketch; }

		/** The key (under gui.villageheart.heart.) of its title: its name. The Village's title is the village's name instead. */
		public String titleKey() { return "book." + id; }

		/** The id its texts and its ribbon sprite are named by. */
		public String id() { return id; }

		/** The 8 x 8 icon on its ribbon: the sprite textures/gui/sprites/heart/{@code icon}.png. */
		public String icon() { return icon; }

		/** The tab index the bookmark opens on. */
		public int tab() { return tabs[0]; }

		/** Every tab index the bookmark shows. */
		public int[] tabs() { return tabs.clone(); }

		public boolean shows(int tab) {
			for (int t : tabs) if (t == tab) return true;
			return false;
		}

		/** The permission it needs, or empty for one everyone may open (the Village and the Guide). */
		public Optional<Permission> gate() { return Optional.ofNullable(gate); }

		/** Whether a viewer of rank {@code r} may open it: the rules of the old tabs. */
		public boolean allowed(Rank r) { return gate == null || Permissions.allows(r, gate); }

		/** The faint numbers at the foot of its two pages. */
		public int[] pageNumbers() { return new int[] {ordinal() * 2 + 1, ordinal() * 2 + 2}; }
	}

	/** The colour of a locked bookmark's ribbon, 0xRRGGBB: grey, and only that ribbon is grey. */
	public static final int LOCKED_COLOUR = 0x6B6358;

	/**
	 * A title as its illuminated first letter and the rest (#155): {"P", "layer0's village"}. The letter is upper case; leading blanks are
	 * dropped; an empty title has neither.
	 */
	public static String[] initial(String title) {
		String s = title == null ? "" : title.stripLeading();
		if (s.isEmpty()) return new String[] {"", ""};
		int end = s.offsetByCodePoints(0, 1);
		return new String[] {s.substring(0, end).toUpperCase(java.util.Locale.ROOT), s.substring(end)};
	}

	/** The bookmark that shows tab {@code tab}; the Village for an index that is no tab. */
	public static Bookmark of(int tab) {
		for (Bookmark b : Bookmark.values()) if (b.shows(tab)) return b;
		return Bookmark.VILLAGE;
	}

	/** Whether tab {@code tab} may be shown to a viewer of rank {@code r}. False for an index that is no tab. */
	public static boolean allowed(int tab, Rank r) { return tab >= 0 && tab < TABS && of(tab).allowed(r); }

	/** Going from tab {@code from} to tab {@code to} turns the page (and plays its sound) only when the bookmark changes. */
	public static boolean turnsPage(int from, int to) { return of(from) != of(to); }

	/** Ctrl+{@code n} (1 = the first bookmark). */
	public static Optional<Bookmark> byNumber(int n) {
		return n >= 1 && n <= Bookmark.values().length ? Optional.of(Bookmark.values()[n - 1]) : Optional.empty();
	}

	// ---- layout, in GUI pixels ------------------------------------------------------------------------------------------------

	/** The book, cover included (the texture is this size). */
	public static final int BOOK_W = 320, BOOK_H = 200;
	/** Where the writing goes on each page, from the book's top left corner. */
	public static final int LEFT_PAGE_X = 16, RIGHT_PAGE_X = 168, PAGE_Y = 14, PAGE_W = 136, PAGE_H = 162;
	/** The paper of each page (the writing area plus its margins), from the book's top left corner: x 8..158 and 162..311, y 9..190. */
	public static final int LEFT_PAPER_X = 8, RIGHT_PAPER_X = 162, PAPER_Y = 9, PAPER_W = 150, PAPER_H = 182;
	/** The faint page numbers sit on this line, from the book's top. */
	public static final int PAGE_NUMBER_Y = 179;
	/** A ribbon: its height, the step to the next one, the first one's top, how far it hides under the cover, how far it sticks out. */
	public static final int RIBBON_H = 16, RIBBON_STEP = 20, RIBBON_TOP = 14, RIBBON_TUCK = 8, RIBBON_OUT = 16, RIBBON_OPEN_OUT = 22;
	public static final int DONE_W = 100, DONE_H = 20, DONE_GAP = 4;
	/**
	 * The title row on each spread's left page (#155), from the book's top: it starts 3 px above the writing (in the page's top margin) and
	 * is {@code TITLE_ROW_H} high: the illuminated letter's square box ({@code INITIAL}) at its left, the sketch ({@code SKETCH_W} x
	 * {@code SKETCH_H}) at its right, the title between them; the divider ({@code DIVIDER_H} high) right under it. The left page's writing
	 * starts {@code TITLE_H} under the page's top.
	 */
	public static final int TITLE_Y = PAGE_Y - 3, TITLE_ROW_H = 18, INITIAL = 18, SKETCH_W = 32, SKETCH_H = 18, DIVIDER_H = 3, TITLE_H = 20,
			TITLE_GAP = 3;
	/** The bigger sketch of an empty right page (#155). */
	public static final int BIG_SKETCH_W = 56, BIG_SKETCH_H = 36;
	/** The red wax seal on the book's bottom-right corner (#155), from the book's top left corner. */
	public static final int SEAL_X = 296, SEAL_Y = 177, SEAL_W = 24, SEAL_H = 25;
	/** The village map scrap sticking {@code SCRAP_OUT} out of the book's left side (#155), its top from the book's top. */
	public static final int SCRAP_OUT = 22, SCRAP_Y = 96, SCRAP_W = 36, SCRAP_H = 56;
	/** The least room around the book and its ribbons. */
	public static final int EDGE = 4;
	/** The screen size the book needs unscaled: centred, with a ribbon's width free on both sides. */
	public static final int NEED_W = BOOK_W + 2 * (RIBBON_OPEN_OUT + EDGE), NEED_H = BOOK_H + DONE_GAP + DONE_H + 2 * EDGE;

	/** A rectangle in layout pixels. */
	public record Box(int x, int y, int w, int h) {
		public boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }

		public int[] centre() { return new int[] {x + w / 2, y + h / 2}; }

		public int right() { return x + w; }

		public int bottom() { return y + h; }
	}

	/**
	 * Where everything sits. {@code width} x {@code height} is the screen in layout pixels: the screen's GUI size divided by {@code scale}
	 * (1 unless the screen is too small for the book). The screen draws in layout pixels under a pose scale of {@code scale} and divides
	 * mouse positions by it ({@link #toLayout}).
	 */
	public record Layout(double scale, int width, int height, int bookX, int bookY) {
		public Box book() { return new Box(bookX, bookY, BOOK_W, BOOK_H); }

		public Box leftPage() { return new Box(bookX + LEFT_PAGE_X, bookY + PAGE_Y, PAGE_W, PAGE_H); }

		public Box rightPage() { return new Box(bookX + RIGHT_PAGE_X, bookY + PAGE_Y, PAGE_W, PAGE_H); }

		public Box leftPaper() { return new Box(bookX + LEFT_PAPER_X, bookY + PAPER_Y, PAPER_W, PAPER_H); }

		public Box rightPaper() { return new Box(bookX + RIGHT_PAPER_X, bookY + PAPER_Y, PAPER_W, PAPER_H); }

		/** The left page's writing under its title row (#155): the left page less its top {@code TITLE_H}. */
		public Box leftBody() { return new Box(bookX + LEFT_PAGE_X, bookY + PAGE_Y + TITLE_H, PAGE_W, PAGE_H - TITLE_H); }

		/** The title row: the illuminated letter, the title and the sketch. */
		public Box titleRow() { return new Box(bookX + LEFT_PAGE_X, bookY + TITLE_Y, PAGE_W, TITLE_ROW_H); }

		/** The illuminated letter's box, at the title row's left. */
		public Box initial() { return new Box(bookX + LEFT_PAGE_X, bookY + TITLE_Y, INITIAL, INITIAL); }

		/** The sketch, at the title row's right. */
		public Box sketch() { return new Box(bookX + LEFT_PAGE_X + PAGE_W - SKETCH_W, bookY + TITLE_Y, SKETCH_W, SKETCH_H); }

		/** Where the rest of the title is written: between the letter and the sketch, on the row's last line. */
		public Box titleText() {
			int x = bookX + LEFT_PAGE_X + INITIAL + TITLE_GAP;
			return new Box(x, bookY + TITLE_Y, sketch().x() - TITLE_GAP - x, TITLE_ROW_H);
		}

		/** The drawn divider under the title row. */
		public Box divider() { return new Box(bookX + LEFT_PAGE_X, bookY + TITLE_Y + TITLE_ROW_H, PAGE_W, DIVIDER_H); }

		/** The wax seal on the bottom-right corner: off the writing, Done and the ribbons. */
		public Box seal() { return new Box(bookX + SEAL_X, bookY + SEAL_Y, SEAL_W, SEAL_H); }

		/** The map scrap out of the left side: off the writing. Decoration only, it takes no clicks. */
		public Box mapScrap() { return new Box(bookX - SCRAP_OUT, bookY + SCRAP_Y, SCRAP_W, SCRAP_H); }

		public Box done() { return new Box(bookX + (BOOK_W - DONE_W) / 2, bookY + BOOK_H + DONE_GAP, DONE_W, DONE_H); }

		/** The ribbon as drawn: its tucked end hides under the cover; the open one sticks out further. */
		public Box ribbon(Bookmark b, boolean open) {
			int out = open ? RIBBON_OPEN_OUT : RIBBON_OUT;
			return new Box(bookX + BOOK_W - RIBBON_TUCK, ribbonY(b), RIBBON_TUCK + out, RIBBON_H);
		}

		/** Where a click picks the bookmark: the part outside the cover, as far as an open ribbon reaches. */
		public Box ribbonHit(Bookmark b) { return new Box(bookX + BOOK_W, ribbonY(b), RIBBON_OPEN_OUT, RIBBON_H); }

		private int ribbonY(Bookmark b) { return bookY + RIBBON_TOP + b.ordinal() * RIBBON_STEP; }

		/**
		 * The tab a click at ({@code x}, {@code y}) picks, or -1. A bookmark with two tabs splits its ribbon: People's upper half answers to
		 * Villagers, its lower half to Population. Both show the same spread; the split only keeps the old indexes reachable by a click.
		 */
		public int tabAt(double x, double y) {
			for (Bookmark b : Bookmark.values()) {
				Box hit = ribbonHit(b);
				if (!hit.contains(x, y)) continue;
				int[] tabs = b.tabs;
				int part = (int) ((y - hit.y()) * tabs.length / hit.h());
				return tabs[Math.max(0, Math.min(tabs.length - 1, part))];
			}
			return -1;
		}

		/** The middle of the part of a ribbon that picks tab {@code tab} (client tests click it). */
		public int[] tabCentre(int tab) {
			Bookmark b = of(tab);
			Box hit = ribbonHit(b);
			int n = b.tabs.length, i = 0;
			while (i < n - 1 && b.tabs[i] != tab) i++;
			return new int[] {hit.x() + hit.w() / 2, hit.y() + hit.h() * (2 * i + 1) / (2 * n)};
		}

		/** A screen position (GUI pixels) in layout pixels. */
		public double toLayout(double screen) { return screen / scale; }
	}

	/** The layout for a screen of {@code w} x {@code h} GUI pixels. */
	public static Layout layout(int w, int h) {
		double scale = Math.min(1.0, Math.min(w / (double) NEED_W, h / (double) NEED_H));
		int lw = scale >= 1.0 ? w : (int) Math.floor(w / scale + 1e-6);
		int lh = scale >= 1.0 ? h : (int) Math.floor(h / scale + 1e-6);
		int bookX = (lw - BOOK_W) / 2;
		int bookY = Math.max(EDGE, (lh - (BOOK_H + DONE_GAP + DONE_H)) / 2);
		return new Layout(scale, lw, lh, bookX, bookY);
	}
}
