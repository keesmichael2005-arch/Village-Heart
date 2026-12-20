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
			TAB_POPULATION = 7;
	/** How many tab indexes there are. */
	public static final int TABS = 8;

	/** The bookmarks top to bottom. Map (#138) and Charts (#139) will be appended. */
	public enum Bookmark {
		VILLAGE("village", "tab_overview", null, TAB_OVERVIEW),
		PEOPLE("people", "tab_villagers", Permission.VIEW_DETAILS, TAB_VILLAGERS, TAB_POPULATION),
		BUILDINGS("buildings", "tab_buildings", Permission.VIEW_DETAILS, TAB_BUILDINGS),
		STORES("stores", "tab_stockpile", Permission.VIEW_DETAILS, TAB_STOCKPILE),
		MARKET("market", "building_market", Permission.VIEW_DETAILS, TAB_TRADE),
		MEMBERS("members", "tab_ranks", Permission.MANAGE_RANKS, TAB_RANKS),
		GUIDE("guide", "tab_guide", null, TAB_GUIDE);

		private final String id;
		private final String icon;
		private final Permission gate;
		private final int[] tabs;

		Bookmark(String id, String icon, Permission gate, int... tabs) {
			this.id = id;
			this.icon = icon;
			this.gate = gate;
			this.tabs = tabs;
		}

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
