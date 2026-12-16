package dev.villageheart.core.market;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * How the Trade tab writes a price (caravans #91). A list shows the price of a full stack, short enough to read at a glance; a tooltip
 * shows the exact price of one item. Display only: no rule reads these strings. Pure.
 */
public final class PriceFormat {
	private PriceFormat() {}

	/** What a full stack costs: {@code each} times the item's max stack size (one item for an item that does not stack). */
	public static double stackTotal(double each, int maxStack) { return each * Math.max(1, maxStack); }

	/**
	 * A price at a glance: whole numbers from 10 up ("26"), at most one decimal under 10 ("2.6", "3"), "<0.1" for a price that is above 0
	 * but rounds to nothing, "0" for none.
	 */
	public static String brief(double emeralds) {
		if (!(emeralds > 0) || Double.isInfinite(emeralds)) return "0";
		double tenths = Math.round(emeralds * 10) / 10.0;
		if (tenths >= 10) return Long.toString(Math.round(emeralds));
		if (tenths == 0) return "<0.1";
		long whole = (long) tenths;
		if (tenths == whole) return Long.toString(whole);
		return BigDecimal.valueOf(tenths).setScale(1, RoundingMode.HALF_UP).toPlainString();
	}

	/** The price of one item, to three significant figures and no trailing zeros: "0.04", "0.134", "2.35", "13.6", "123". */
	public static String exact(double emeralds) {
		if (!(emeralds > 0) || Double.isInfinite(emeralds)) return "0";
		if (emeralds >= 99.5) return Long.toString(Math.round(emeralds));
		return new BigDecimal(emeralds).round(new MathContext(3, RoundingMode.HALF_UP)).stripTrailingZeros().toPlainString();
	}
}
