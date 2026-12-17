package dev.villageheart.core.market;

import dev.villageheart.core.Balance;
import java.util.Objects;

/**
 * What the caravan may take of one item (caravans #91): KEEP n in Storage and sell the rest (Sell all = keep 0), or NEVER sell. FOOD_DAYS is
 * only a default: food without a rule of its own keeps {@code keep} days of the village's nutrition, shared by all food. Saved by name.
 */
public record ExportRule(Kind kind, int keep) {
	public enum Kind { KEEP, NEVER, FOOD_DAYS }

	public static final ExportRule NEVER = new ExportRule(Kind.NEVER, 0);
	public static final ExportRule SELL_ALL = new ExportRule(Kind.KEEP, 0);

	public ExportRule {
		Objects.requireNonNull(kind, "kind");
		if (keep < 0 || keep > Math.max(Balance.MAX_ITEM_RESERVE, Balance.MAX_FOOD_RESERVE_DAYS)) throw new IllegalArgumentException("keep out of range: " + keep);
		if (kind == Kind.NEVER) keep = 0;
	}

	public static ExportRule keep(int n) { return new ExportRule(Kind.KEEP, n); }

	public static ExportRule foodDays(int days) { return new ExportRule(Kind.FOOD_DAYS, days); }

	/** A saved rule pulled into range (a damaged save). */
	public static ExportRule clamped(Kind kind, int n) {
		int max = kind == Kind.FOOD_DAYS ? Balance.MAX_FOOD_RESERVE_DAYS : Balance.MAX_ITEM_RESERVE;
		return new ExportRule(kind, Math.max(0, Math.min(n, max)));
	}
}
