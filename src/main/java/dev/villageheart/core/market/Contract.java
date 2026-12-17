package dev.villageheart.core.market;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Tier;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A contract a rival town offers the village (caravans #91, phase 2): these goods by caravan {@code dueTrip}, for {@code reward} emeralds.
 * Goods may go on any caravan up to the due one; each good counts what has arrived ({@code delivered}). In full: the reward, paid at the
 * return of the caravan that completed it. At the due caravan's return, in part: {@link Balance#CARAVAN_CONTRACT_PART_RATE} of the reward
 * rate for the share delivered; nothing: a charge of {@link Balance#CARAVAN_CONTRACT_MISS_CHARGE} of the reward. Immutable; saved by name.
 */
public record Contract(int id, String town, Difficulty difficulty, List<Good> goods, int reward, long dueTrip) {
	/** Easy for a Hamlet, medium for a Village, hard (up to obscure blocks) for a Town. */
	public enum Difficulty {
		EASY, MEDIUM, HARD;

		public static Difficulty of(Tier tier) {
			return switch (tier) {
				case HAMLET -> EASY;
				case VILLAGE -> MEDIUM;
				case TOWN -> HARD;
			};
		}
	}

	public enum Outcome { FULL, PART, MISSED }

	/** {@code count} of {@code item}, worth {@code worth} emeralds when offered; {@code delivered} so far. */
	public record Good(String item, int count, double worth, int delivered) {
		public Good {
			Objects.requireNonNull(item, "item");
			if (count < 1 || delivered < 0 || delivered > count || !(worth >= 0) || Double.isInfinite(worth)) {
				throw new IllegalArgumentException("bad contract good " + item + ": " + delivered + "/" + count + ", " + worth);
			}
		}

		public int missing() { return count - delivered; }
	}

	public Contract {
		Objects.requireNonNull(town, "town");
		Objects.requireNonNull(difficulty, "difficulty");
		goods = List.copyOf(goods);
		if (goods.isEmpty() || reward < 1 || dueTrip < 1) throw new IllegalArgumentException("bad contract " + id + ": " + goods.size() + " goods, " + reward + ", " + dueTrip);
	}

	public boolean complete() {
		for (Good g : goods) if (g.missing() > 0) return false;
		return true;
	}

	/** The share delivered, weighted by each good's worth (by count when nothing is worth anything). */
	public double share() {
		double total = 0, done = 0;
		for (Good g : goods) total += g.worth();
		for (Good g : goods) {
			double w = total > 0 ? g.worth() : 1;
			done += w * g.delivered() / g.count();
		}
		double all = total > 0 ? total : goods.size();
		return Math.max(0, Math.min(1, done / all));
	}

	/** This many more of {@code item} arrived (what is past the count is not counted). */
	public Contract deliver(String item, long n) {
		if (n <= 0) return this;
		List<Good> next = new ArrayList<>();
		long left = n;
		for (Good g : goods) {
			if (left > 0 && g.item().equals(item) && g.missing() > 0) {
				int add = (int) Math.min(left, g.missing());
				left -= add;
				next.add(new Good(g.item(), g.count(), g.worth(), g.delivered() + add));
			} else {
				next.add(g);
			}
		}
		return new Contract(id, town, difficulty, next, reward, dueTrip);
	}

	/** What a part delivery pays. */
	public int partPay() { return (int) Math.floor(reward * Balance.CARAVAN_CONTRACT_PART_RATE * share() + 1e-9); }

	/** What missing the contract costs the treasury. */
	public int charge() { return (int) Math.ceil(reward * Balance.CARAVAN_CONTRACT_MISS_CHARGE - 1e-9); }
}
