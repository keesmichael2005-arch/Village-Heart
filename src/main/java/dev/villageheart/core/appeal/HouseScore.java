package dev.villageheart.core.appeal;

/** A House's appeal (#134): four parts of 0 to {@link dev.villageheart.core.Balance#APPEAL_PART_POINTS} points each. */
public record HouseScore(double light, double space, double decor, double windows) {
	/** The score, 0 to 100: the four parts added up and rounded. */
	public int total() { return (int) Math.round(light + space + decor + windows); }

	public AppealBand band() { return AppealBand.of(total()); }

	public double part(AppealPart p) {
		return switch (p) {
			case LIGHT -> light;
			case SPACE -> space;
			case DECOR -> decor;
			case WINDOWS -> windows;
		};
	}
}
