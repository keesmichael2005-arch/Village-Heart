package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** #148: a count of one reads in the singular ("1 day in the village", "1 player"), every other count in the plural. */
class HeartTextsCountTest {
	private static String english(String suffix, long n) {
		return new TextLine(HeartTexts.key(HeartTexts.countSuffix(suffix, n)), HeartTexts.english(HeartTexts.countSuffix(suffix, n)),
				java.util.List.of(Long.toString(n))).english();
	}

	@Test void oneIsSingular() {
		assertEquals("1 day in the village", english("people.days", 1));
		assertEquals("1 player · Ranks apply at once", english("ranks.header", 1));
		assertEquals("+1 more player", english("ranks.more", 1));
		assertEquals("The caravan is away: back in 1 day", english("trade.away", 1));
		assertEquals("1 day", english("reserve.days", 1));
		assertEquals("1 day", english("trade.rule.food", 1));
		assertEquals("Felled 1 raider in a raid", english("story.raid_kills", 1));
	}

	@Test void everyOtherCountIsPlural() {
		assertEquals("0 days in the village", english("people.days", 0));
		assertEquals("7 days in the village", english("people.days", 7));
		assertEquals("3 players · Ranks apply at once", english("ranks.header", 3));
		assertEquals("+2 more players", english("ranks.more", 2));
		assertEquals("0 days", english("reserve.days", 0));
	}

	@Test void aTextWithNoSingularKeepsItsKey() {
		assertEquals("overview.population", HeartTexts.countSuffix("overview.population", 1));
		assertEquals("people.days", HeartTexts.countSuffix("people.days", 2));
	}
}
