package dev.villageheart.core.heart;

import dev.villageheart.core.appeal.AppealHint;
import dev.villageheart.core.appeal.AppealRules;
import dev.villageheart.core.appeal.HouseFacts;
import java.util.Objects;
import java.util.Optional;

/**
 * A scored House's appeal on the Heart screen (#134).
 *
 * @param score 0 to 100
 * @param hint  the part missing the most points; empty when nothing is left to add
 */
public record AppealRow(int score, Optional<AppealHint> hint) {
	public AppealRow { Objects.requireNonNull(hint, "hint"); }

	public static AppealRow of(HouseFacts f) { return new AppealRow(AppealRules.house(f).total(), AppealRules.hint(f)); }
}
