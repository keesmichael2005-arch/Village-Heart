package dev.villageheart.core.market;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SplittableRandom;

/**
 * One living price per item (caravans #91, step 2): {@code base x town factor x e^pressure}. The village's own pressure moves with what it
 * trades: selling pushes it down, buying up, by one step per item, where one step is {@code base / CARAVAN_MARKET_DEPTH_EMERALDS} (clamped).
 * A trade is paid the integral of the price along that path, so a lot sells for less than its first item and buying the same goods back
 * costs exactly what selling them paid (only the fee is lost). The pressure fades every day and is clamped to
 * {@code +-CARAVAN_PRESSURE_MAX}; past the clamp the price stays at the edge. Rival towns roll a few events per cycle from the world seed
 * and the cycle number. {@code pressureThen} and {@code eventsThen} are the state at the last caravan, for the arrows. Immutable.
 */
public record LivingPrices(long cycle, Map<String, Double> pressure, Map<String, Double> pressureThen, List<TownEvent> events,
		List<TownEvent> eventsThen) {
	public enum Tag { NONE, SALE, FLOODED, IN_DEMAND }

	public enum Arrow { FLAT, UP, DOWN }

	/** A trade's gross emeralds (before the fee) and the prices after it. */
	public record Trade(double emeralds, LivingPrices after) {}

	private static final long EVENT_SALT = 0x5EEDE7E47L;

	public LivingPrices {
		pressure = Map.copyOf(pressure);
		pressureThen = Map.copyOf(pressureThen);
		events = List.copyOf(events);
		eventsThen = List.copyOf(eventsThen);
	}

	public static LivingPrices initial() { return new LivingPrices(0, Map.of(), Map.of(), List.of(), List.of()); }

	public static double fee(int merchantLevel) { return Balance.caravanFee(merchantLevel); }

	/** What a sale of {@code gross} pays after the exchange fee. */
	public static double net(double gross, int merchantLevel) { return gross * (1 - fee(merchantLevel)); }

	static double step(double base) {
		double depth = Balance.CARAVAN_MARKET_DEPTH_EMERALDS / base;
		depth = Math.max(Balance.CARAVAN_MARKET_DEPTH_MIN, Math.min(Balance.CARAVAN_MARKET_DEPTH_MAX, depth));
		return 1.0 / depth;
	}

	private static double factor(List<TownEvent> list, String id) {
		double f = 1.0;
		for (TownEvent e : list) if (e.item().equals(id)) f *= e.factor();
		return f;
	}

	public double townFactor(String id) { return factor(events, id); }

	public double pressureOf(String id) { return pressure.getOrDefault(id, 0.0); }

	/** The price of one item now (emeralds). */
	public double price(String id, double base) { return base * factor(events, id) * Math.exp(pressureOf(id)); }

	/** The price at the last caravan (for the arrow). */
	public double priceThen(String id, double base) { return base * factor(eventsThen, id) * Math.exp(pressureThen.getOrDefault(id, 0.0)); }

	public Trade sell(String id, double base, long qty) { return trade(id, base, qty, -1); }

	public Trade buy(String id, double base, long qty) { return trade(id, base, qty, +1); }

	private Trade trade(String id, double base, long qty, int sign) {
		if (qty <= 0 || !(base > 0)) return new Trade(0, this);
		double d = step(base);
		double max = Balance.CARAVAN_PRESSURE_MAX;
		double p0 = pressureOf(id);
		double edge = sign * max;
		double unit = base * factor(events, id);
		double room = sign > 0 ? Math.max(0, edge - p0) / d : Math.max(0, p0 - edge) / d; // items until the clamp
		double moving = Math.min(qty, room);
		double p1 = p0 + sign * moving * d;
		double gross = unit * Math.abs(Math.exp(p1) - Math.exp(p0)) / d + (qty - moving) * unit * Math.exp(sign > 0 ? Math.max(p0, p1) : Math.min(p0, p1));
		if (moving >= room) p1 = Math.abs(p1 - edge) < 1e-12 ? edge : p1;
		return new Trade(gross, withPressure(id, p1));
	}

	private LivingPrices withPressure(String id, double p) {
		Map<String, Double> next = new LinkedHashMap<>(pressure);
		if (Math.abs(p) < Balance.CARAVAN_PRESSURE_FORGET) next.remove(id);
		else next.put(id, p);
		return new LivingPrices(cycle, next, pressureThen, events, eventsThen);
	}

	/** The village's pressure fades for {@code days} days. */
	public LivingPrices fade(long days) {
		if (days <= 0 || pressure.isEmpty()) return this;
		double k = Math.pow(Balance.CARAVAN_PRESSURE_FADE, Math.min(days, 365));
		Map<String, Double> next = new LinkedHashMap<>();
		pressure.forEach((id, p) -> {
			double q = p * k;
			if (Math.abs(q) >= Balance.CARAVAN_PRESSURE_FORGET) next.put(id, q);
		});
		return new LivingPrices(cycle, next, pressureThen, events, eventsThen);
	}

	/** A new cycle: the rival towns roll their events (seeded); today's prices become the "then" of the arrows. */
	public LivingPrices nextCycle(long worldSeed, List<String> pool) {
		long next = cycle + 1;
		return new LivingPrices(next, pressure, pressure, rollEvents(worldSeed, next, pool), events);
	}

	public static List<TownEvent> rollEvents(long worldSeed, long cycle, List<String> pool) {
		if (pool.isEmpty()) return List.of();
		SplittableRandom rng = TownNames.rng(worldSeed, cycle, EVENT_SALT);
		int n = Balance.CARAVAN_EVENTS_MIN + rng.nextInt(Balance.CARAVAN_EVENTS_MAX - Balance.CARAVAN_EVENTS_MIN + 1);
		List<String> towns = TownNames.pick(rng, n);
		List<String> items = new ArrayList<>(pool);
		List<TownEvent> out = new ArrayList<>();
		for (int i = 0; i < n && !items.isEmpty(); i++) {
			String item = items.remove(rng.nextInt(items.size()));
			boolean glut = rng.nextBoolean();
			double f = glut ? Balance.CARAVAN_GLUT_MIN + rng.nextDouble() * (Balance.CARAVAN_GLUT_MAX - Balance.CARAVAN_GLUT_MIN)
					: Balance.CARAVAN_SHORTAGE_MIN + rng.nextDouble() * (Balance.CARAVAN_SHORTAGE_MAX - Balance.CARAVAN_SHORTAGE_MIN);
			out.add(new TownEvent(towns.get(i), item, glut ? TownEvent.Kind.GLUT : TownEvent.Kind.SHORTAGE, f));
		}
		return out;
	}

	/** Sale (a town glut), Flooded (the village's own selling), In demand (a town shortage or the village's buying), else none. */
	public Tag tag(String id) {
		double f = factor(events, id);
		double p = pressureOf(id);
		if (f < 1 - 1e-9) return Tag.SALE;
		if (p <= -Balance.CARAVAN_TAG_PRESSURE) return Tag.FLOODED;
		if (f > 1 + 1e-9 || p >= Balance.CARAVAN_TAG_PRESSURE) return Tag.IN_DEMAND;
		return Tag.NONE;
	}

	/** Up or down since the last caravan (a change under {@code CARAVAN_ARROW_TOLERANCE} is flat). */
	public Arrow arrow(String id, double base) {
		double now = price(id, base), then = priceThen(id, base);
		if (now > then * (1 + Balance.CARAVAN_ARROW_TOLERANCE)) return Arrow.UP;
		if (now < then * (1 - Balance.CARAVAN_ARROW_TOLERANCE)) return Arrow.DOWN;
		return Arrow.FLAT;
	}

	public LivingPrices withCycle(long c) { return new LivingPrices(c, pressure, pressureThen, events, eventsThen); }

	@Override public boolean equals(Object o) {
		return o instanceof LivingPrices l && cycle == l.cycle && pressure.equals(l.pressure) && pressureThen.equals(l.pressureThen)
				&& events.equals(l.events) && eventsThen.equals(l.eventsThen);
	}

	@Override public int hashCode() { return Objects.hash(cycle, pressure, events); }
}
