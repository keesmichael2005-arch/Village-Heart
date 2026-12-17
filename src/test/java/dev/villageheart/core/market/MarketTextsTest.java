package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.villageheart.core.heart.TextLine;
import dev.villageheart.core.sim.Json;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Singular and plural everywhere the market writes an emerald count (screen line and {@code market status}). */
class MarketTextsTest {
	@Test
	void oneEmeraldIsSingularAndTheRestArePlural() throws Exception {
		// #91: the line names what the last caravan brought home
		assertLine("Last caravan brought 1 emerald", MarketTexts.lastTrip(1));
		assertLine("Last caravan brought 0 emeralds", MarketTexts.lastTrip(0));
		assertLine("Last caravan brought 2 emeralds", MarketTexts.lastTrip(2));
		assertEquals("Caravan: prep day, trip 2, last trip 1 emerald, 2 merchants, keeps 3 days of food and 4 of every other item",
				MarketTexts.status("prep day, trip 2", 1, 2, 3, 4).english());
		assertEquals("Caravan: away, back in 2 days, last trip 5 emeralds, 1 merchant, keeps 0 days of food and 64 of every other item",
				MarketTexts.status("away, back in 2 days", 5, 1, 0, 64).english());
		@SuppressWarnings("unchecked")
		Map<String, Object> lang = (Map<String, Object>) Json.parse(langJson());
		assertEquals(MarketTexts.STATUS_FALLBACK, lang.get(MarketTexts.STATUS));
		assertEquals(MarketTexts.lastTrip(2).fallback(), lang.get(MarketTexts.lastTrip(2).key()));
	}

	private static void assertLine(String english, TextLine line) {
		assertEquals(english, line.english(), line.key());
	}

	private static String langJson() throws Exception {
		try (InputStream in = MarketTextsTest.class.getResourceAsStream("/assets/villageheart/lang/en_us.json")) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
