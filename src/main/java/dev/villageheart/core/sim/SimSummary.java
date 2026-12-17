package dev.villageheart.core.sim;

import java.util.List;

/** The day table {@code scripts/simulate.sh} prints (the {@code .summary.md} body). */
public final class SimSummary {
	private SimSummary() {}

	public static String table(List<DayMetrics> days) {
		StringBuilder sb = new StringBuilder();
		sb.append("| day | tier | fed streak | population | deaths | village ms mean | village ms p95 | server tps | heap MB |\n");
		sb.append("|---|---|---|---|---|---|---|---|---|\n");
		for (DayMetrics d : days) {
			sb.append(String.format("| %d | %s | %d | %d | %d | %.4f | %.4f | %.0f | %d |%n", d.day(), d.tier().name(), d.tier().fedStreak(),
					d.population(), d.deaths().size(), d.villageMs().meanMs(), d.villageMs().p95Ms(), d.serverTps(), d.heapUsedMb()));
		}
		return sb.toString();
	}

	/**
	 * Money and caravans (#91), one row per day: the treasury at the record, the wage bill and what was paid, the strikers, and the caravan's
	 * counters (trips that left, items sold, emeralds brought home, robbed trips).
	 */
	public static String money(List<DayMetrics> days) {
		StringBuilder sb = new StringBuilder("\n## Money and caravans\n\n");
		sb.append("| day | treasury | wage bill | wages paid | strikers | caravans left | items sold | caravan emeralds | robbed |\n");
		sb.append("|---|---|---|---|---|---|---|---|---|\n");
		long trips = 0, emeralds = 0, robbed = 0;
		for (DayMetrics d : days) {
			long t = d.work().getOrDefault("merchant.trips", 0L), e = d.work().getOrDefault("merchant.emeralds", 0L), r = d.work().getOrDefault("merchant.robbed", 0L);
			trips += t;
			emeralds += e;
			robbed += r;
			sb.append(String.format("| %d | %d | %d | %d | %d | %d | %d | %d | %d |%n", d.day(), d.treasury(), d.wages().bill(), d.wages().spent(), d.wages().strikers(), t,
					d.work().getOrDefault("merchant.items_sold", 0L), e, r));
		}
		sb.append(String.format("%nCaravans: %d left, %d emeralds brought home, %d robbed.%n", trips, emeralds, robbed));
		return sb.toString();
	}
}
