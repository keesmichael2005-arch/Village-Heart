package dev.villageheart.core.market;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The village's contracts (caravans #91, phase 2), saved in the caravan: the towns' {@code offers} (refreshed at each return), the
 * {@code accepted} ones still open (at most {@link Balance#CARAVAN_CONTRACTS_ACCEPTED_MAX}), the village's own {@code posted} contracts (at
 * most {@link Balance#CARAVAN_POSTED_MAX}) and the next posted id. Immutable.
 */
public record ContractBook(List<Contract> offers, List<Contract> accepted, List<PostedContract> posted, int nextPostId) {
	public static final ContractBook EMPTY = new ContractBook(List.of(), List.of(), List.of(), 1);

	/** Goods still to load for an accepted contract. */
	public record Need(int contract, String item, int count) {}

	/** A cancelled posted contract: the book after it and the emeralds back to the treasury. */
	public record Cancelled(ContractBook book, int refund) {}

	public ContractBook {
		offers = List.copyOf(offers);
		accepted = List.copyOf(accepted);
		posted = List.copyOf(posted);
		if (nextPostId < 1) nextPostId = 1;
	}

	public ContractBook withOffers(List<Contract> o) { return new ContractBook(o, accepted, posted, nextPostId); }

	public ContractBook withAccepted(List<Contract> a) { return new ContractBook(offers, a, posted, nextPostId); }

	public ContractBook withPosted(List<PostedContract> p) { return new ContractBook(offers, accepted, p, nextPostId); }

	public Optional<Contract> offer(int id) {
		for (Contract c : offers) if (c.id() == id) return Optional.of(c);
		return Optional.empty();
	}

	public Optional<PostedContract> postedById(int id) {
		for (PostedContract p : posted) if (p.id() == id) return Optional.of(p);
		return Optional.empty();
	}

	/** The offer moves to the accepted list; empty when it is not on offer or the village has accepted all it may. */
	public Optional<ContractBook> accept(int id) {
		Optional<Contract> c = offer(id);
		if (c.isEmpty() || accepted.size() >= Balance.CARAVAN_CONTRACTS_ACCEPTED_MAX) return Optional.empty();
		List<Contract> o = new ArrayList<>(offers);
		o.removeIf(x -> x.id() == id);
		List<Contract> a = new ArrayList<>(accepted);
		a.add(c.get());
		return Optional.of(new ContractBook(o, a, posted, nextPostId));
	}

	/**
	 * Posts a contract: {@code count} of {@code item} for {@code held} emeralds in all, due on the caravan {@code ahead} trips ahead (the next
	 * caravan is 1). Empty when a number is out of range, the treasury cannot hold the money, or the village has posted all it may.
	 * {@code lastTripLeft} is the clock's trip: the next caravan to leave is that + 1.
	 */
	public Optional<ContractBook> post(String item, int count, int held, int ahead, long lastTripLeft, int treasury) {
		if (item == null || item.isEmpty() || count < 1 || held < 1 || held > treasury || ahead < 1 || ahead > Balance.CARAVAN_POSTED_AHEAD_MAX
				|| posted.size() >= Balance.CARAVAN_POSTED_MAX || lastTripLeft < 0) {
			return Optional.empty();
		}
		long first = lastTripLeft + 1;
		List<PostedContract> p = new ArrayList<>(posted);
		p.add(new PostedContract(nextPostId, item, count, held, first, first + ahead - 1, 0));
		return Optional.of(new ContractBook(offers, accepted, p, nextPostId == Integer.MAX_VALUE ? 1 : nextPostId + 1));
	}

	/** Cancels a posted contract before any caravan has left since it was posted: everything held comes back. */
	public Optional<Cancelled> cancel(int id, long lastTripLeft) {
		Optional<PostedContract> p = postedById(id);
		if (p.isEmpty() || !p.get().cancellable(lastTripLeft)) return Optional.empty();
		List<PostedContract> left = new ArrayList<>(posted);
		left.removeIf(x -> x.id() == id);
		return Optional.of(new Cancelled(new ContractBook(offers, accepted, left, nextPostId), p.get().refund()));
	}

	/** The money the posted contracts still hold (what would come back if they all closed now). */
	public int held() {
		int n = 0;
		for (PostedContract p : posted) n += p.refund();
		return n;
	}

	/** What the caravan {@code trip} should carry for the accepted contracts: soonest due first, then by id. */
	public List<Need> needs(long trip) {
		List<Contract> open = new ArrayList<>();
		for (Contract c : accepted) if (c.dueTrip() >= trip && !c.complete()) open.add(c);
		open.sort(Comparator.comparingLong(Contract::dueTrip).thenComparingInt(Contract::id));
		List<Need> out = new ArrayList<>();
		for (Contract c : open) for (Contract.Good g : c.goods()) if (g.missing() > 0) out.add(new Need(c.id(), g.item(), g.missing()));
		return out;
	}

	/** Posted contracts the return of {@code trip} fills (their goods take chest space on that caravan). */
	public List<PostedContract> fillingOn(long trip) {
		List<PostedContract> out = new ArrayList<>();
		for (PostedContract p : posted) if (p.fillsOn(trip)) out.add(p);
		return out;
	}
}
