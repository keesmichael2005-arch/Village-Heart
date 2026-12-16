package dev.villageheart.core.market;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The Trade tab's prices (#91): a full stack at a glance, the exact price of one item in the tooltip. */
class PriceFormatTest {
	@Test
	void aStackCostsMaxStackItems() {
		assertEquals(2.56, PriceFormat.stackTotal(0.04, 64), 1e-9);
		assertEquals(2.0, PriceFormat.stackTotal(0.125, 16), 1e-9);
		assertEquals(7.5, PriceFormat.stackTotal(7.5, 1), 1e-9, "an item that does not stack: one item");
		assertEquals(7.5, PriceFormat.stackTotal(7.5, 0), 1e-9, "never less than one item");
	}

	@Test
	void briefHasOneDecimalUnderTenAndWholeNumbersFromTen() {
		assertEquals("2.6", PriceFormat.brief(2.56));
		assertEquals("0.5", PriceFormat.brief(0.5));
		assertEquals("3", PriceFormat.brief(3.0), "no trailing .0");
		assertEquals("3", PriceFormat.brief(2.96));
		assertEquals("9.9", PriceFormat.brief(9.94));
		assertEquals("10", PriceFormat.brief(9.96), "rounds up into the whole numbers");
		assertEquals("26", PriceFormat.brief(25.6));
		assertEquals("128", PriceFormat.brief(128.4));
		assertEquals("0.1", PriceFormat.brief(0.064));
		assertEquals("<0.1", PriceFormat.brief(0.03), "above zero but too small to show");
		assertEquals("0", PriceFormat.brief(0));
		assertEquals("0", PriceFormat.brief(Double.NaN));
	}

	@Test
	void exactKeepsThreeSignificantFigures() {
		assertEquals("0.04", PriceFormat.exact(0.04));
		assertEquals("0.134", PriceFormat.exact(0.13421));
		assertEquals("2.35", PriceFormat.exact(2.3456));
		assertEquals("13.6", PriceFormat.exact(13.62));
		assertEquals("1", PriceFormat.exact(1.0));
		assertEquals("123", PriceFormat.exact(123.4));
		assertEquals("1235", PriceFormat.exact(1234.6), "whole emeralds from 100 up, never 1.23E+3");
		assertEquals("0", PriceFormat.exact(-1));
	}
}
