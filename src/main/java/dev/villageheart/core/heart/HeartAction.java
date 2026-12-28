package dev.villageheart.core.heart;

import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Rank;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** A change a player asks for through the Heart screen. M18 adds SetGuardShift. */
public sealed interface HeartAction permits HeartAction.Assign, HeartAction.Fire, HeartAction.Recheck, HeartAction.SetRank,
		HeartAction.Transfer, HeartAction.Deposit, HeartAction.Withdraw, HeartAction.SetReserves, HeartAction.SetGuardShift, HeartAction.SetGuardRole, HeartAction.SetExportRule,
		HeartAction.ToggleOrder, HeartAction.SetSendGuard, HeartAction.AcceptContract, HeartAction.PostContract, HeartAction.CancelPosted,
		HeartAction.ViewPerson, HeartAction.Move, HeartAction.PackHeart, HeartAction.ViewHistory {
	Permission permission();

	/** Checked by the gate after the village checks and before the permission: a value no honest client sends. */
	default Optional<Rejection> malformed() { return Optional.empty(); }

	record Assign(UUID villager, String jobId, Optional<HeartLocation> building) implements HeartAction {
		public Assign {
			Objects.requireNonNull(villager, "villager");
			Objects.requireNonNull(jobId, "jobId");
			Objects.requireNonNull(building, "building");
		}

		@Override public Permission permission() { return Permission.HIRE; }
	}

	record Fire(UUID villager) implements HeartAction {
		public Fire { Objects.requireNonNull(villager, "villager"); }

		@Override public Permission permission() { return Permission.FIRE; }
	}

	record Recheck(HeartLocation marker) implements HeartAction {
		public Recheck { Objects.requireNonNull(marker, "marker"); }

		@Override public Permission permission() { return Permission.RECHECK_BUILDING; }
	}

	/** Put every emerald the player carries into the treasury (M12). */
	record Deposit() implements HeartAction {
		@Override public Permission permission() { return Permission.DEPOSIT_TREASURY; }
	}

	/** Take {@code amount} emeralds out of the treasury (M12). Any int decodes; only 1..{@link Balance#MAX_WITHDRAW} pass the gate. */
	record Withdraw(int amount) implements HeartAction {
		@Override public Permission permission() { return Permission.WITHDRAW_TREASURY; }

		@Override public Optional<Rejection> malformed() {
			return amount >= 1 && amount <= Balance.MAX_WITHDRAW ? Optional.empty() : Optional.of(Rejection.BAD_AMOUNT);
		}
	}

	/** #52: a guard's role, {@code role} 0 Sword, 1 Bow ({@code GuardRole} ordinal); any other int is BAD_ROLE. Steward and above, like the shift. */
	record SetGuardRole(UUID villager, int role) implements HeartAction {
		public SetGuardRole { Objects.requireNonNull(villager, "villager"); }

		@Override public Permission permission() { return Permission.SET_GUARD_SHIFT; }

		@Override public Optional<Rejection> malformed() {
			return role >= 0 && role < dev.villageheart.core.guard.GuardRole.values().length ? Optional.empty() : Optional.of(Rejection.BAD_ROLE);
		}
	}

	/** Pin a guard to a shift (M18): {@code choice} 0 auto (keeps the side it is on), 1 day, 2 night. Any int decodes; only 0..2 pass the gate. */
	record SetGuardShift(UUID villager, int choice) implements HeartAction {
		public SetGuardShift { Objects.requireNonNull(villager, "villager"); }

		@Override public Permission permission() { return Permission.SET_GUARD_SHIFT; }

		@Override public Optional<Rejection> malformed() {
			return choice >= 0 && choice <= 2 ? Optional.empty() : Optional.of(Rejection.BAD_SHIFT);
		}
	}

	/** Give {@code player} a rank. {@code rankId} is a {@link Rank} ordinal as sent by the client: any int decodes, only 1..3 pass. */
	record SetRank(UUID player, int rankId) implements HeartAction {
		public SetRank { Objects.requireNonNull(player, "player"); }

		@Override public Permission permission() { return Permission.MANAGE_RANKS; }

		@Override public Optional<Rejection> malformed() {
			boolean ok = rankId >= Rank.STEWARD.ordinal() && rankId <= Rank.VISITOR.ordinal();
			return ok ? Optional.empty() : Optional.of(Rejection.BAD_RANK);
		}

		/** Only valid after {@link #malformed()} passed. */
		public Rank rank() { return Rank.values()[rankId]; }
	}

	/** Give the village to {@code player}; {@code expectedRank} is the rank the screen showed for them (a Rank ordinal). */
	record Transfer(UUID player, int expectedRank) implements HeartAction {
		public Transfer { Objects.requireNonNull(player, "player"); }

		@Override public Permission permission() { return Permission.TRANSFER_OWNERSHIP; }

		@Override public Optional<Rejection> malformed() {
			boolean ok = expectedRank >= 0 && expectedRank < Rank.values().length;
			return ok ? Optional.empty() : Optional.of(Rejection.BAD_RANK);
		}

		/** Only valid after {@link #malformed()} passed. */
		public Rank expected() { return Rank.values()[expectedRank]; }
	}

	/** Set what the market keeps (M22): days of food and the stock of every other item. Any ints decode; only values in range pass the gate. */
	record SetReserves(int foodDays, int itemReserve) implements HeartAction {
		@Override public Permission permission() { return Permission.SET_RESERVES; }

		@Override public Optional<Rejection> malformed() {
			return dev.villageheart.core.market.Reserves.valid(foodDays, itemReserve) ? Optional.empty() : Optional.of(Rejection.BAD_RESERVE);
		}

		/** Only valid after {@link #malformed()} passed. */
		public dev.villageheart.core.market.Reserves reserves() { return new dev.villageheart.core.market.Reserves(foodDays, itemReserve); }
	}

	/** The caravan's rule for one item (#91): {@code kind} 0 back to the default, 1 Keep {@code keep} (0 = Sell all), 2 Never. */
	record SetExportRule(String item, int kind, int keep) implements HeartAction {
		public SetExportRule { Objects.requireNonNull(item, "item"); }

		@Override public Permission permission() { return Permission.SET_TRADE; }

		@Override public Optional<Rejection> malformed() {
			boolean ok = kind >= 0 && kind <= 2 && keep >= 0 && keep <= Balance.MAX_ITEM_RESERVE && !item.isEmpty() && item.length() <= HeartLimits.MAX_ID
					&& item.indexOf(':') > 0;
			return ok ? Optional.empty() : Optional.of(Rejection.BAD_RULE);
		}
	}

	/** Put a town listing on the shopping list, or take it off (#91). */
	record ToggleOrder(int listing) implements HeartAction {
		@Override public Permission permission() { return Permission.SET_TRADE; }

		@Override public Optional<Rejection> malformed() { return listing >= 0 ? Optional.empty() : Optional.of(Rejection.NOT_LISTED); }
	}

	/** "Send a guard" with the caravan (#91). */
	record SetSendGuard(boolean on) implements HeartAction {
		@Override public Permission permission() { return Permission.SET_TRADE; }
	}

	/** Accept a town's contract (#91 phase 2). */
	record AcceptContract(int contract) implements HeartAction {
		@Override public Permission permission() { return Permission.SET_TRADE; }

		@Override public Optional<Rejection> malformed() { return contract >= 0 ? Optional.empty() : Optional.of(Rejection.NO_CONTRACT); }
	}

	/** Post a contract to the towns (#91 phase 2): {@code count} of {@code item} for {@code held} emeralds in all, due {@code ahead} caravans ahead. */
	record PostContract(String item, int count, int held, int ahead) implements HeartAction {
		public PostContract { Objects.requireNonNull(item, "item"); }

		@Override public Permission permission() { return Permission.SET_TRADE; }

		@Override public Optional<Rejection> malformed() {
			boolean ok = !item.isEmpty() && item.length() <= HeartLimits.MAX_ID && item.indexOf(':') > 0 && count >= 1
					&& count <= Balance.CARAVAN_SLOTS_PER_MERCHANT * 64 * 16 && held >= 1 && held <= Balance.MAX_TREASURY && ahead >= 1
					&& ahead <= Balance.CARAVAN_POSTED_AHEAD_MAX;
			return ok ? Optional.empty() : Optional.of(Rejection.BAD_POST);
		}
	}

	/** Cancel a posted contract before the caravan leaves (#91 phase 2). */
	record CancelPosted(int posted) implements HeartAction {
		@Override public Permission permission() { return Permission.SET_TRADE; }

		@Override public Optional<Rejection> malformed() { return posted >= 0 ? Optional.empty() : Optional.of(Rejection.CANNOT_CANCEL); }
	}

	/**
	 * Open one villager's page on the Population tab (#132), with the buildings of {@code jobId} ("" for none) where it could work: read
	 * only, for whoever sees the details.
	 */
	record ViewPerson(UUID villager, String jobId) implements HeartAction {
		public ViewPerson {
			Objects.requireNonNull(villager, "villager");
			Objects.requireNonNull(jobId, "jobId");
		}

		@Override public Permission permission() { return Permission.VIEW_DETAILS; }

		@Override public Optional<Rejection> malformed() {
			return jobId.length() <= HeartLimits.MAX_JOB_ID ? Optional.empty() : Optional.of(Rejection.UNKNOWN_JOB);
		}
	}

	/** The Charts bookmark was opened (#139): send the village's history. Read only, for whoever sees the details. */
	record ViewHistory() implements HeartAction {
		@Override public Permission permission() { return Permission.VIEW_DETAILS; }
	}

	/** #146: pack the Heart into a Packed Village Heart to move it. The Owner and Stewards; the village keeps running. */
	record PackHeart() implements HeartAction {
		@Override public Permission permission() { return Permission.MOVE_HEART; }
	}

	/** Move a worker to another building of its own job (#132): job, level, XP and pay stay. */
	record Move(UUID villager, HeartLocation building) implements HeartAction {
		public Move {
			Objects.requireNonNull(villager, "villager");
			Objects.requireNonNull(building, "building");
		}

		@Override public Permission permission() { return Permission.MOVE_WORKER; }
	}
}
