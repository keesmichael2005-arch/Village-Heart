package dev.villageheart.core.ranch;

import dev.villageheart.core.Balance;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * What a rancher does next at one pen (#61, DESIGN 5.4). Pure: the glue describes the pen and the rancher, this decides.
 *
 * <p>The morning routine of a pen, once a work day:
 * <ol>
 *   <li><b>Grow.</b> A baby within {@link Balance#RANCHER_GROW_WAIT_TICKS} of growing up is waited for, so yesterday's babies are adults
 *   this morning.</li>
 *   <li><b>Breed first.</b> Every adult that can breed is fed, in pairs, whatever the limit; one odd adult left over waits. Feed comes from
 *   Storage with no reserve; with none, the pen does not breed today ("Needs feed") and the routine goes on.</li>
 *   <li><b>Wait</b> until every fed pair has bred and its baby is born (at most {@link Balance#RANCHER_BREED_WAIT_TICKS}).</li>
 *   <li><b>Then cull</b> adults only (any animal still in love, a lone one or a pair that never bred, is calmed first: {@link Action#CALM}), until the pen is back at its limit: babies count toward it and are never culled, the pen never drops
 *   below {@link Balance#PEN_MIN_ANIMALS} animals and keeps {@link Balance#RANCHER_MIN_ADULTS} adults. Without an axe or a sword there is no
 *   cull ("Needs axe or sword"); it happens later that day if one turns up.</li>
 * </ol>
 * Any time of the day: sheep with wool are sheared (with shears), and drops and eggs lying in the pen are picked up.
 */
public final class RancherPlanner {
	private RancherPlanner() {}

	/** One animal of the pen. {@code ticksToGrow} is 0 for an adult. */
	public record Animal(int id, boolean baby, int ticksToGrow, boolean canBreed, boolean inLove, boolean woolReady) {
		public static Animal adult(int id) { return new Animal(id, false, 0, true, false, false); }

		public static Animal baby(int id, int ticksToGrow) { return new Animal(id, true, ticksToGrow, false, false, false); }

		public Animal fed() { return new Animal(id, baby, ticksToGrow, false, true, woolReady); }

		/** Its love ended ({@link Action#CALM}): no longer in love; an adult off its cooldown could be fed again. */
		public Animal calmed() { return inLove ? new Animal(id, baby, ticksToGrow, !baby && !canBreed && ticksToGrow == 0, false, woolReady) : this; }

		public Animal withWool() { return new Animal(id, baby, ticksToGrow, canBreed, inLove, true); }

		/** An adult that bred lately: no love, no breeding until its cooldown is over. */
		public static Animal parent(int id) { return new Animal(id, false, 0, false, false, false); }
	}

	/**
	 * The pen and what has happened there today.
	 *
	 * @param feedingDone the morning feeding of this pen is over today (fed, or skipped for want of feed)
	 * @param sinceFed    ticks since the feeding ended (meaningful once {@code feedingDone})
	 * @param cullDone    the morning cull of this pen is over today
	 * @param items       items lying in the pen (drops, wool, eggs)
	 */
	public record Pen(AnimalKind kind, int limit, List<Animal> animals, boolean feedingDone, long sinceFed, boolean cullDone, int items) {
		public Pen {
			Objects.requireNonNull(kind, "kind");
			animals = List.copyOf(animals);
		}

		public int adults() { return (int) animals.stream().filter(a -> !a.baby()).count(); }

		public int babies() { return animals.size() - adults(); }
	}

	/**
	 * The rancher.
	 *
	 * @param feedCarried    feed for this pen's kind in its pockets
	 * @param feedInStorage  feed for this pen's kind in Storage
	 * @param weapon         an axe or a sword in its chest or hand
	 * @param shears         shears in its chest
	 */
	public record Rancher(int feedCarried, long feedInStorage, boolean weapon, boolean shears) {}

	public enum Action {
		/** Wait at the pen for a baby that is about to grow up. */
		WAIT_GROW,
		/** Fetch {@code count} feed for this pen's kind from Storage. */
		FETCH_FEED,
		/** Feed the animal {@code target}. */
		FEED,
		/** The morning feeding is over (all pairs fed, or no feed): the glue marks it so. */
		FEEDING_DONE,
		/** Wait at the pen for the fed pairs to breed. */
		WAIT_BREED,
		/** Hit the adult {@code target} until it dies. */
		CULL,
		/** The morning cull is over: the glue marks it so. */
		CULL_DONE,
		/** Shear the sheep {@code target}. */
		SHEAR,
		/** Pick up what lies in the pen. */
		PICK_UP,
		/** Nothing to do at this pen now. */
		NOTHING,
		/**
		 * End the love of every animal of this pen still in love, before the first cull (#90). The glue does it at once (no walk). Vanilla's
		 * BreedGoal keeps running a few ticks after its animal has bred and can breed that parent again with an animal left in love, so
		 * without this a calf could be born after the cull has started.
		 */
		CALM
	}

	/** What the glue should show for this pen besides the action. */
	public enum Note { NONE, NEEDS_FEED, NEEDS_WEAPON }

	/** Nothing to do anywhere: the rancher stands at its Feed Trough until the next plan. */
	public static final Decision IDLE = new Decision(Action.NOTHING, OptionalInt.empty(), 0, Note.NONE);

	public record Decision(Action action, OptionalInt target, int count, Note note) {
		static Decision of(Action a) { return new Decision(a, OptionalInt.empty(), 0, Note.NONE); }

		static Decision at(Action a, int id) { return new Decision(a, OptionalInt.of(id), 0, Note.NONE); }

		Decision note(Note n) { return new Decision(action, target, count, n); }

		/** Something to walk to and do now (not a wait, not bookkeeping, not nothing). */
		public boolean busy() { return action == Action.FETCH_FEED || action == Action.FEED || action == Action.CULL || action == Action.SHEAR || action == Action.PICK_UP; }
	}

	public static Decision decide(Pen pen, Rancher r) {
		if (!pen.feedingDone()) return feeding(pen, r);
		if (!pen.cullDone()) {
			// a lone animal in love has nobody to breed with: only two or more are worth waiting for
			boolean breeding = lovers(pen) >= 2;
			if (breeding && pen.sinceFed() < Balance.RANCHER_BREED_WAIT_TICKS) return Decision.of(Action.WAIT_BREED);
			int n = cullCount(pen);
			if (n == 0) return Decision.of(Action.CULL_DONE);
			if (r.weapon()) {
				// nobody may still be in love when the first adult goes, or a parent can breed again after the cull has started (#90)
				if (lovers(pen) > 0) return Decision.of(Action.CALM);
				OptionalInt t = cullTarget(pen);
				if (t.isPresent()) return Decision.at(Action.CULL, t.getAsInt());
				return Decision.of(Action.CULL_DONE);
			}
			// no weapon, no cull: everything else still happens, and the cull waits for a weapon today
			return later(pen, r).note(Note.NEEDS_WEAPON);
		}
		return later(pen, r);
	}

	private static Decision feeding(Pen pen, Rancher r) {
		for (Animal a : pen.animals()) {
			if (a.baby() && a.ticksToGrow() <= Balance.RANCHER_GROW_WAIT_TICKS) return Decision.of(Action.WAIT_GROW);
		}
		int toFeed = stillToFeed(pen);
		if (toFeed == 0) return Decision.of(Action.FEEDING_DONE);
		int lovers = lovers(pen);
		// one feed starts a pair only with a second one to follow; it completes a pair that is already half fed
		boolean enough = r.feedCarried() >= 2 || (r.feedCarried() == 1 && lovers % 2 == 1);
		if (r.feedCarried() < toFeed && r.feedInStorage() > 0) {
			return new Decision(Action.FETCH_FEED, OptionalInt.empty(), (int) Math.min(toFeed - r.feedCarried(), r.feedInStorage()), Note.NONE);
		}
		if (!enough) return new Decision(Action.FEEDING_DONE, OptionalInt.empty(), 0, r.feedCarried() == 0 ? Note.NEEDS_FEED : Note.NONE);
		for (Animal a : pen.animals()) if (!a.baby() && a.canBreed()) return Decision.at(Action.FEED, a.id());
		return Decision.of(Action.FEEDING_DONE);
	}

	private static int lovers(Pen pen) { return (int) pen.animals().stream().filter(Animal::inLove).count(); }

	/** Feed still to give: the adults that can breed, in pairs with those already in love; an odd one left over is not fed. */
	public static int stillToFeed(Pen pen) {
		int breedable = (int) pen.animals().stream().filter(a -> !a.baby() && a.canBreed()).count();
		int lovers = lovers(pen);
		int target = 2 * ((breedable + lovers) / 2);
		return Math.max(0, target - lovers);
	}

	/**
	 * Adults to cull so the pen is back at its limit. Babies count and are never culled; the pen keeps at least
	 * {@link Balance#PEN_MIN_ANIMALS} animals and {@link Balance#RANCHER_MIN_ADULTS} adults.
	 */
	public static int cullCount(Pen pen) {
		int total = pen.animals().size(), adults = pen.adults();
		int excess = total - pen.limit();
		int byAdults = adults - Balance.RANCHER_MIN_ADULTS;
		int byTotal = total - Balance.PEN_MIN_ANIMALS;
		return Math.max(0, Math.min(excess, Math.min(byAdults, byTotal)));
	}

	/** An adult to cull: not in love (a pair still breeding is left alone), first in the glue's order. */
	static OptionalInt cullTarget(Pen pen) {
		for (Animal a : pen.animals()) if (!a.baby() && !a.inLove()) return OptionalInt.of(a.id());
		return OptionalInt.empty();
	}

	/** Shearing and picking up: any time of the day. */
	private static Decision later(Pen pen, Rancher r) {
		if (r.shears() && pen.kind() == AnimalKind.SHEEP) {
			for (Animal a : pen.animals()) if (!a.baby() && a.woolReady()) return Decision.at(Action.SHEAR, a.id());
		}
		if (pen.items() > 0) return Decision.of(Action.PICK_UP);
		return Decision.of(Action.NOTHING);
	}
}
