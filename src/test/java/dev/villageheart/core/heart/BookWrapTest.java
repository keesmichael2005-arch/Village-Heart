package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * #155 (Kees, 2026-12-21: nothing in the Heart book is cut off): a long name in a counted row wraps with only its first line beside the
 * count; every later line has the whole row, right of the item's icon. Widths are the default font's ({@link BookFont}).
 */
class BookWrapTest {
	/** A Stores row: the list is 136 px less its scrollbar (131); the name starts 20 px in, after the icon, and keeps 2 px from the edge. */
	private static final int ROW_W = HeartBook.PAGE_W - 5, NAME_W = ROW_W - 22;

	private static List<String> stores(String name, int count) {
		return BookWrap.beside(name, NAME_W, BookFont.width("× " + count) + 4, BookFont::width);
	}

	@Test void onlyTheFirstLineIsNarrowedByTheCount() {
		// T-L4-2's item: "Cut Copper Stairs" (90 px) is too wide beside the count but fits the whole row
		assertEquals(List.of("Waxed Weathered", "Cut Copper Stairs"), stores("Waxed Weathered Cut Copper Stairs", 1));
		int first = NAME_W - BookFont.width("× 1") - 4;
		assertEquals(89, first);
		assertEquals(109, NAME_W);
		assertTrue(BookFont.width("Cut Copper Stairs") > first && BookFont.width("Cut Copper Stairs") <= NAME_W);
	}

	@Test void theLongestItemNamesFitAtMostTwoLinesBesideACountOfOne() {
		for (String name : List.of("Waxed Exposed Cut Copper Stairs", "Waxed Weathered Cut Copper Stairs", "Waxed Weathered Cut Copper Slab",
				"Waxed Oxidized Cut Copper Stairs", "Smithing Template", "Banner Pattern", "Potion of the Turtle Master",
				"Splash Potion of the Turtle Master", "Lingering Potion of the Turtle Master", "Zombified Piglin Spawn Egg",
				"Skeleton Horse Spawn Egg", "Light Gray Stained Glass Pane", "Light Blue Glazed Terracotta", "Enchanted Golden Apple",
				"Waxed Weathered Chiseled Copper", "Waxed Weathered Copper Trapdoor", "Lingering Potion of Slow Falling",
				"Heavy Weighted Pressure Plate")) {
			List<String> lines = stores(name, 1);
			assertTrue(lines.size() <= 2, name + ": " + lines);
			assertEquals(name, String.join(" ", lines));
		}
	}

	@Test void aBiggerCountMayTakeAThirdLineButNothingIsCut() {
		for (String name : List.of("Waxed Weathered Cut Copper Stairs", "Polished Blackstone Pressure Plate", "Lingering Potion of the Turtle Master")) {
			for (int count : new int[] {1, 64, 9999, 99_999}) {
				List<String> lines = stores(name, count);
				assertTrue(lines.size() <= 3, name + " x " + count + ": " + lines);
				assertEquals(name, String.join(" ", lines), "every word is shown");
				int first = NAME_W - BookFont.width("× " + count) - 4;
				assertTrue(BookFont.width(lines.get(0)) <= first, lines.get(0));
				for (String l : lines.subList(1, lines.size())) assertTrue(BookFont.width(l) <= NAME_W, l);
			}
		}
		// "Polished Blackstone Pressure Plate": a later line is wider than the first line's room, so it is not held to the count's column
		List<String> lines = stores("Polished Blackstone Pressure Plate", 1);
		assertTrue(lines.stream().skip(1).anyMatch(l -> BookFont.width(l) > NAME_W - BookFont.width("× 1") - 4), lines.toString());
	}

	@Test void aWordWiderThanItsLineIsSplitBetweenLetters() {
		List<String> lines = BookWrap.lines("WWWWWWWWWWWWWWWW's village", 60, 80, BookFont::width);
		assertEquals(List.of("WWWWWWWWWW", "WWWWWW's village"), lines);
		for (int i = 0; i < lines.size(); i++) assertTrue(BookFont.width(lines.get(i)) <= (i == 0 ? 60 : 80), lines.toString());
		assertEquals(List.of("Market"), BookWrap.lines("Market", 60, 80, BookFont::width));
		assertEquals(List.of(""), BookWrap.lines("", 60, 80, BookFont::width));
	}
}
