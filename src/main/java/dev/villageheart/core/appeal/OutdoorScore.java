package dev.villageheart.core.appeal;

/** How the village's outdoors looks (#134): three equal parts, each 0 to 100. */
public record OutdoorScore(double roads, double light, double greenery) {
	/** The three parts' average, 0 to 100. */
	public double value() { return (roads + light + greenery) / 3; }

	public int total() { return (int) Math.round(value()); }
}
