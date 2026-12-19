package dev.villageheart.core.heart;

import static dev.villageheart.core.heart.HeartBook.Bookmark.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Rank;
import dev.villageheart.core.heart.HeartBook.Bookmark;
import dev.villageheart.core.heart.HeartBook.Box;
import dev.villageheart.core.heart.HeartBook.Layout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The Heart as a book (#148): the bookmarks, which old tab each shows, who may open it, the page turn and the layout maths. */
class HeartBookTest {
	/** The old tab indexes (append-only, the screen and its client tests use them). */
	private static final int OVERVIEW = 0, VILLAGERS = 1, BUILDINGS_TAB = 2, STOCKPILE = 3, RANKS = 4, GUIDE_TAB = 5, TRADE = 6, POPULATION = 7;

	@Test
	void sevenBookmarksInKeessOrder() {
		assertEquals(List.of(VILLAGE, PEOPLE, BUILDINGS, STORES, MARKET, MEMBERS, GUIDE), Arrays.asList(Bookmark.values()));
		assertEquals(7, Bookmark.values().length);
	}

	@Test
	void eachOldTabBelongsToExactlyOneBookmark() {
		assertEquals(VILLAGE, HeartBook.of(OVERVIEW));
		assertEquals(PEOPLE, HeartBook.of(VILLAGERS));
		assertEquals(PEOPLE, HeartBook.of(POPULATION), "Villagers and Population share the People bookmark");
		assertEquals(BUILDINGS, HeartBook.of(BUILDINGS_TAB));
		assertEquals(STORES, HeartBook.of(STOCKPILE));
		assertEquals(MARKET, HeartBook.of(TRADE));
		assertEquals(MEMBERS, HeartBook.of(RANKS));
		assertEquals(GUIDE, HeartBook.of(GUIDE_TAB));
		for (int tab = 0; tab < HeartBook.TABS; tab++) {
			int owners = 0;
			for (Bookmark b : Bookmark.values()) if (b.shows(tab)) owners++;
			assertEquals(1, owners, "tab " + tab);
			assertTrue(HeartBook.of(tab).shows(tab));
		}
		assertEquals(VILLAGERS, PEOPLE.tab(), "the People bookmark opens on the Villagers index first");
		assertArrayEquals(new int[] {VILLAGERS, POPULATION}, PEOPLE.tabs());
		assertEquals(VILLAGE, HeartBook.of(-1));
		assertEquals(VILLAGE, HeartBook.of(99));
	}

	/** Today's tab rules: the Village and the Guide for everyone, Members with MANAGE_RANKS, the rest with VIEW_DETAILS. */
	@Test
	void bookmarksAreLockedByTodaysTabRules() {
		for (Rank r : Rank.values()) {
			assertTrue(VILLAGE.allowed(r), "Village for " + r);
			assertTrue(GUIDE.allowed(r), "Guide for " + r);
			for (Bookmark b : List.of(PEOPLE, BUILDINGS, STORES, MARKET)) assertEquals(Permissions.allows(r, Permission.VIEW_DETAILS), b.allowed(r), b + " for " + r);
			assertEquals(Permissions.allows(r, Permission.MANAGE_RANKS), MEMBERS.allowed(r), "Members for " + r);
		}
		assertFalse(PEOPLE.allowed(Rank.VISITOR));
		assertTrue(PEOPLE.allowed(Rank.RESIDENT));
		assertFalse(MEMBERS.allowed(Rank.RESIDENT));
		assertTrue(MEMBERS.allowed(Rank.STEWARD));
		for (int tab = 0; tab < HeartBook.TABS; tab++) {
			for (Rank r : Rank.values()) assertEquals(HeartBook.of(tab).allowed(r), HeartBook.allowed(tab, r), "tab " + tab + " for " + r);
		}
		assertFalse(HeartBook.allowed(99, Rank.OWNER), "no such tab");
	}

	@Test
	void thePageTurnsOnlyWhenTheBookmarkChanges() {
		assertFalse(HeartBook.turnsPage(OVERVIEW, OVERVIEW));
		assertFalse(HeartBook.turnsPage(VILLAGERS, POPULATION), "both are the People bookmark");
		assertFalse(HeartBook.turnsPage(POPULATION, VILLAGERS));
		assertTrue(HeartBook.turnsPage(OVERVIEW, VILLAGERS));
		assertTrue(HeartBook.turnsPage(TRADE, STOCKPILE));
		assertTrue(HeartBook.turnsPage(GUIDE_TAB, RANKS));
	}

	@Test
	void ctrlNumbersFollowTheBookmarks() {
		for (int n = 1; n <= 7; n++) assertEquals(Bookmark.values()[n - 1], HeartBook.byNumber(n).orElseThrow());
		assertTrue(HeartBook.byNumber(0).isEmpty());
		assertTrue(HeartBook.byNumber(8).isEmpty());
	}

	/** The test window: 854 x 480 at GUI scale 2. The book fits unscaled, centred, with Done underneath. */
	@Test
	void layoutOnTheSmallestSupportedWindow() {
		Layout l = HeartBook.layout(427, 240);
		assertEquals(1.0, l.scale());
		assertEquals(427, l.width());
		assertEquals(240, l.height());
		Box book = l.book();
		assertEquals(HeartBook.BOOK_W, book.w());
		assertEquals(HeartBook.BOOK_H, book.h());
		assertEquals((427 - HeartBook.BOOK_W) / 2, book.x(), "centred across");
		inside(new Box(0, 0, 427, 240), book, "the book on the screen");
		// the pages sit on the book, one either side of the spine, and do not touch
		Box left = l.leftPage(), right = l.rightPage();
		inside(book, left, "left page");
		inside(book, right, "right page");
		assertTrue(left.x() + left.w() < book.x() + HeartBook.BOOK_W / 2, "the left page ends before the spine");
		assertTrue(right.x() > book.x() + HeartBook.BOOK_W / 2, "the right page starts after the spine");
		assertEquals(left.w(), right.w());
		assertEquals(left.y(), right.y());
		assertTrue(left.w() >= 130 && left.h() >= 150, "a page has room to write on: " + left);
		// Done under the book, centred, on the screen
		Box done = l.done();
		assertEquals(HeartBook.DONE_W, done.w());
		assertEquals(20, done.h());
		assertTrue(done.y() >= book.y() + book.h(), "Done is under the book");
		assertEquals(book.x() + book.w() / 2, done.x() + done.w() / 2, "Done is centred under the book");
		inside(new Box(0, 0, 427, 240), done, "Done");
		// ribbons hang out of the right edge, one under the other, all on the screen
		List<Box> hits = new ArrayList<>();
		for (Bookmark b : Bookmark.values()) {
			Box hit = l.ribbonHit(b);
			inside(new Box(0, 0, 427, 240), hit, b + " ribbon");
			assertTrue(hit.x() >= book.x() + book.w() - 1, b + " ribbon starts at the cover's edge");
			for (Box h : hits) assertFalse(overlap(h, hit), b + " ribbon overlaps another");
			hits.add(hit);
			Box open = l.ribbon(b, true), shut = l.ribbon(b, false);
			assertTrue(open.x() + open.w() > shut.x() + shut.w(), "the open ribbon sticks out further");
			assertTrue(open.x() + open.w() <= 427, b + " open ribbon on the screen");
		}
	}

	@Test
	void ribbonsMapBackToTheirTabs() {
		Layout l = HeartBook.layout(427, 240);
		for (int tab = 0; tab < HeartBook.TABS; tab++) {
			int[] c = l.tabCentre(tab);
			assertEquals(tab, l.tabAt(c[0], c[1]), "the centre of tab " + tab);
			assertTrue(l.ribbonHit(HeartBook.of(tab)).contains(c[0], c[1]), "tab " + tab + " points at its bookmark's ribbon");
		}
		assertArrayEquals(l.ribbonHit(PEOPLE).centre(), new int[] {l.tabCentre(VILLAGERS)[0], l.tabCentre(VILLAGERS)[1] + l.ribbonHit(PEOPLE).h() / 4},
				"Villagers is the upper half of the People ribbon");
		assertEquals(-1, l.tabAt(l.book().x() + 40, l.book().y() + 40), "a click on a page is no ribbon");
		assertEquals(-1, l.tabAt(0, 0));
		Box people = l.ribbonHit(PEOPLE);
		assertEquals(VILLAGERS, l.tabAt(people.x() + 2, people.y()));
		assertEquals(POPULATION, l.tabAt(people.x() + 2, people.y() + people.h() - 1));
	}

	/** A window too small for the book plus Done draws it scaled down; the layout lives in the scaled space and fits it. */
	@Test
	void aSmallWindowScalesTheBookDown() {
		for (int[] size : new int[][] {{320, 200}, {300, 240}, {427, 180}, {200, 150}}) {
			Layout l = HeartBook.layout(size[0], size[1]);
			assertTrue(l.scale() < 1.0, "scaled at " + Arrays.toString(size));
			assertTrue(l.width() * l.scale() <= size[0] + 0.001 && l.height() * l.scale() <= size[1] + 0.001, "the scaled space covers the screen");
			assertTrue(l.width() * l.scale() > size[0] - 1 && l.height() * l.scale() > size[1] - 1, "and all of it");
			Box screen = new Box(0, 0, l.width(), l.height());
			inside(screen, l.book(), "book at " + Arrays.toString(size));
			inside(screen, l.done(), "Done at " + Arrays.toString(size));
			for (Bookmark b : Bookmark.values()) inside(screen, l.ribbon(b, true), b + " at " + Arrays.toString(size));
			// a click in screen pixels lands where the scaled drawing put the ribbon
			int[] c = l.tabCentre(STOCKPILE);
			assertEquals(STOCKPILE, l.tabAt(l.toLayout(c[0] * l.scale()), l.toLayout(c[1] * l.scale())));
		}
		Layout big = HeartBook.layout(960, 540);
		assertEquals(1.0, big.scale(), "a big window draws the book at its own size");
		assertEquals((960 - HeartBook.BOOK_W) / 2, big.book().x());
		assertEquals(5.0, big.toLayout(5.0));
	}

	@Test
	void pageNumbersCountThroughTheBook() {
		assertArrayEquals(new int[] {1, 2}, VILLAGE.pageNumbers());
		assertArrayEquals(new int[] {3, 4}, PEOPLE.pageNumbers());
		assertArrayEquals(new int[] {13, 14}, GUIDE.pageNumbers());
	}

	private static void inside(Box outer, Box inner, String what) {
		assertTrue(inner.x() >= outer.x() && inner.y() >= outer.y() && inner.x() + inner.w() <= outer.x() + outer.w()
				&& inner.y() + inner.h() <= outer.y() + outer.h(), what + ": " + inner + " is not inside " + outer);
	}

	private static boolean overlap(Box a, Box b) {
		return a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
	}
}
