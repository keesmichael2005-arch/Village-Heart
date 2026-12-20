package dev.villageheart.core.heart;

import java.util.Objects;

/** One tier goal (filled by M14; the list is empty until then). */
public record GoalLine(TextLine label, int have, int need, boolean met) {
	public GoalLine { Objects.requireNonNull(label, "label"); }

	/** A goal with numbers to reach (Population 3 / 6), not a yes-or-no one (A valid Storage). */
	public boolean counted() { return need > 0 && label.args().size() >= 2; }

	/** The count a counted goal shows at the right end of its line: "3 / 6" (its label's two numbers). */
	public String countText() { return counted() ? label.args().get(0) + " / " + label.args().get(1) : ""; }

	/** The lang key of a counted goal's name without its count ("Population"): its label's key + ".name". */
	public String nameKey() { return label.key() + ".name"; }
}
