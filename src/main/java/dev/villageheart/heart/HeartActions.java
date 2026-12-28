package dev.villageheart.heart;

import dev.villageheart.VillageHeart;
import dev.villageheart.build.Sandbox;
import dev.villageheart.building.Buildings;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.Plural;
import dev.villageheart.core.rank.RankRules;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.heart.ActionGate;
import dev.villageheart.core.heart.HeartAction;
import dev.villageheart.core.heart.Rejection;
import dev.villageheart.core.heart.RateLimiter;
import dev.villageheart.core.worker.HireRefusal;
import dev.villageheart.economy.Treasury;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.heart.net.HeartActionResultPayload;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.rank.Members;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.worker.HireResult;
import dev.villageheart.worker.Workers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Server side of the Heart screen actions. Every C2S receiver calls {@link #handle}: rate limit first (a flood of bad packets
 * costs one map lookup each), then {@link ActionGate} (open screen, current village, rank re-read from the current state), then the
 * action itself, then a reply. Everything a client names (villager, building) is looked up in the Heart's own dimension. The menu
 * may have been opened far away (the J key): distance is not checked.
 */
public final class HeartActions {
	private HeartActions() {}

	/** Shared by all players, keyed by player UUID: survives reopening the screen. */
	public static final RateLimiter RATE = new RateLimiter();

	private static final int RATE_REPLY_TICKS = 20;
	private static final int WARN_TICKS = 1200;
	private static final Map<UUID, Long> RATE_REPLIED = new HashMap<>();
	private static final Map<UUID, Long> WARNED = new HashMap<>();

	/** Test hook: how many NO_PERMISSION warnings were logged. */
	public static int warnCount;

	/** Forget one player (disconnect). */
	public static void forget(UUID player) {
		RATE.forget(player);
		HeartScreens.OPEN_RATE.forget(player);
		RATE_REPLIED.remove(player);
		WARNED.remove(player);
	}

	/** Forget everything (server stopping, and between GameTests). */
	public static void reset() {
		RATE.clear();
		HeartScreens.OPEN_RATE.clear();
		RATE_REPLIED.clear();
		WARNED.clear();
		warnCount = 0;
	}

	public static void handle(ServerPlayer player, int containerId, HeartAction action) {
		MinecraftServer server = player.level().getServer();
		long now = server.getTickCount();
		UUID id = player.getUUID();
		// nothing from the creative sandbox may reach the village (its emeralds would be free)
		if (Sandbox.isSandbox(player.level())) {
			player.displayClientMessage(Component.translatable("message.villageheart.sandbox.not_here"), true);
			return;
		}

		boolean allowed = RATE.tryAcquire(id, now);
		HeartMenu menu = player.containerMenu instanceof HeartMenu m && m.containerId == containerId ? m : null; // any distance (heart-key)
		boolean sameEpoch = menu != null && menu.epochCurrent();
		Optional<VillageState> village = VillageClaims.current(server);
		Optional<Rejection> rejected = ActionGate.check(allowed, menu != null, sameEpoch, village, id, action);
		if (rejected.isPresent()) {
			reject(player, containerId, rejected.get(), now);
			return;
		}
		VillageState state = village.get();
		ServerLevel heartLevel = Workers.levelOf(server, state.heart());
		if (heartLevel == null) {
			reject(player, containerId, Rejection.NO_VILLAGE, now);
			return;
		}
		boolean ok = switch (action) {
			case HeartAction.Assign a -> assign(player, containerId, server, state, heartLevel, a);
			case HeartAction.Fire f -> fire(player, containerId, server, f);
			case HeartAction.Recheck r -> recheck(player, containerId, server, state, r);
			case HeartAction.SetRank s -> setRank(player, containerId, server, state, s);
			case HeartAction.Transfer t -> transfer(player, containerId, server, t);
			case HeartAction.Deposit d -> deposit(player, containerId);
			case HeartAction.Withdraw w -> withdraw(player, containerId, w);
			case HeartAction.SetGuardShift g -> setGuardShift(player, containerId, server, state, g);
			case HeartAction.SetGuardRole g -> setGuardRole(player, containerId, server, state, g);
			case HeartAction.SetReserves r -> setReserves(player, containerId, server, r);
			case HeartAction.SetExportRule e -> setExportRule(player, containerId, server, e);
			case HeartAction.ToggleOrder o -> toggleOrder(player, containerId, server, o);
			case HeartAction.AcceptContract c -> {
				if (!dev.villageheart.market.Caravans.acceptContract(server, c.contract())) yield reject(player, containerId, Rejection.NO_CONTRACT, server.getTickCount());
				reply(player, containerId, true, "message.villageheart.caravan.contract_accepted", "Contract accepted", List.of());
				yield true;
			}
			case HeartAction.PostContract p -> {
				if (!dev.villageheart.market.Caravans.postContract(server, p.item(), p.count(), p.held(), p.ahead())) {
					yield reject(player, containerId, Rejection.BAD_POST, server.getTickCount());
				}
				reply(player, containerId, true, "message.villageheart.caravan.contract_posted", "Contract posted: %s held", List.of(Plural.emeralds(p.held())));
				yield true;
			}
			case HeartAction.CancelPosted c -> {
				if (!dev.villageheart.market.Caravans.cancelPosted(server, c.posted())) yield reject(player, containerId, Rejection.CANNOT_CANCEL, server.getTickCount());
				reply(player, containerId, true, "message.villageheart.caravan.contract_cancelled", "Contract cancelled: the money is back", List.of());
				yield true;
			}
			case HeartAction.ViewPerson v -> {
				// #132: read only, so nothing is refreshed afterwards
				Optional<dev.villageheart.core.heart.PersonPage> page = PersonPages.page(server, state, v.villager(), v.jobId());
				if (page.isEmpty()) {
					reject(player, containerId, Rejection.VILLAGER_NOT_FOUND, server.getTickCount());
				} else {
					HeartNetwork.send(player, new dev.villageheart.heart.net.PersonPagePayload(containerId, page.get()));
				}
				yield false;
			}
			case HeartAction.ViewHistory v -> {
				// #139: read only, so nothing is refreshed afterwards
				HeartNetwork.send(player, new dev.villageheart.heart.net.HistoryPayload(containerId, VillageClaims.data(server).history().rows()));
				yield false;
			}
			case HeartAction.Move m -> move(player, containerId, server, heartLevel, m);
			// #146: the screen closes with the Heart (a new epoch), so there is no reply line; chat tells the village
			case HeartAction.PackHeart p -> HeartMoves.pack(player, server) || reject(player, containerId, Rejection.STALE, server.getTickCount());
			case HeartAction.SetSendGuard g -> {
				dev.villageheart.market.Caravans.setSendGuard(server, g.on());
				reply(player, containerId, true, g.on() ? "message.villageheart.caravan.guard_on" : "message.villageheart.caravan.guard_off",
						g.on() ? "A guard goes with the caravan" : "The caravan goes with no guard", List.of());
				yield true;
			}
		};
		if (ok) {
			HeartFacts.invalidate();
			HeartMenu.markAllDirty(server);
		}
	}

	// ---- the actions ---------------------------------------------------------------------------

	private static boolean assign(ServerPlayer player, int containerId, MinecraftServer server, VillageState state,
			ServerLevel heartLevel, HeartAction.Assign a) {
		long now = server.getTickCount();
		Optional<JobType> job = JobType.byId(a.jobId());
		if (job.isEmpty()) return reject(player, containerId, Rejection.UNKNOWN_JOB, now);
		Entity target = heartLevel.getEntity(a.villager());
		if (target == null) return reject(player, containerId, Rejection.VILLAGER_NOT_FOUND, now);
		if (a.building().isPresent() && state.building(a.building().get()).isEmpty()) {
			return reject(player, containerId, Rejection.NOT_A_BUILDING, now);
		}
		HireResult result = Workers.hire(heartLevel, target, job.get(), a.building());
		if (result instanceof HireResult.Refused r) {
			reply(player, containerId, false, r.reason().langKey(), refusalText(r.reason()), List.of());
			return false;
		}
		reply(player, containerId, true, "message.villageheart.hire.hired", "Hired as %s.", List.of(job.get().displayName()));
		return true;
	}

	/** Moves a worker to another building of its job (#132); the rules are {@code JobSlots.move}, the change {@link Workers#move}. */
	private static boolean move(ServerPlayer player, int containerId, MinecraftServer server, ServerLevel heartLevel, HeartAction.Move m) {
		Optional<dev.villageheart.core.worker.MoveRefusal> refused = Workers.move(heartLevel, m.villager(), m.building());
		if (refused.isPresent()) {
			reply(player, containerId, false, refused.get().langKey(), refused.get().message(), List.of());
			return false;
		}
		reply(player, containerId, true, "message.villageheart.move.moved", "Moved: the worker keeps its job, level and pay.", List.of());
		return true;
	}

	private static boolean fire(ServerPlayer player, int containerId, MinecraftServer server, HeartAction.Fire f) {
		Optional<Villager> loaded = Workers.findLoaded(server, f.villager());
		boolean fired;
		if (loaded.isPresent() && loaded.get().level() instanceof ServerLevel level) fired = Workers.fire(level, loaded.get());
		else fired = Workers.fireById(server, f.villager());
		if (fired) reply(player, containerId, true, "message.villageheart.hire.fired", "That villager is no longer a worker.", List.of());
		else reply(player, containerId, false, "message.villageheart.hire.not_a_worker", "That villager is not one of your workers.", List.of());
		return fired;
	}

	private static boolean recheck(ServerPlayer player, int containerId, MinecraftServer server, VillageState state,
			HeartAction.Recheck r) {
		HeartLocation marker = r.marker();
		if (state.building(marker).isEmpty()) return reject(player, containerId, Rejection.NOT_A_BUILDING, server.getTickCount());
		Buildings.request(server, marker);
		reply(player, containerId, true, "gui.villageheart.heart.checking", "Checking the building now.", List.of());
		return true;
	}

	/** Rules and the change itself live in {@link Members}, shared with the op commands. The target is re-read from the state. */
	private static boolean setRank(ServerPlayer player, int containerId, MinecraftServer server, VillageState state, HeartAction.SetRank s) {
		// what this player's own rank allows, on the ranks as they are now (a Steward only changes players below Steward)
		Optional<Rejection> refused = RankRules.setRankBy(state, player.getUUID(), s.player(), s.rank(), Members.online(server, s.player()) != null);
		if (refused.isPresent()) return reject(player, containerId, refused.get(), server.getTickCount());
		Members.Outcome o = Members.setRank(server, player.getGameProfile().name(), s.player(), s.rank());
		if (o.rejected().isPresent()) return reject(player, containerId, o.rejected().get(), server.getTickCount());
		if (o.changed()) {
			reply(player, containerId, true, "message.villageheart.rank.set", "%s is now a %s.", List.of(o.targetName(), Members.rankLabel(o.newRank())));
		} else {
			reply(player, containerId, true, "message.villageheart.rank.unchanged", "%s is already a %s.",
					List.of(o.targetName(), Members.rankLabel(o.newRank())));
		}
		return o.changed();
	}

	private static boolean transfer(ServerPlayer player, int containerId, MinecraftServer server, HeartAction.Transfer t) {
		Members.Outcome o = Members.transfer(server, player.getGameProfile().name(), player.getUUID(), t.player(),
				Optional.of(t.expected()), false);
		if (o.rejected().isPresent()) return reject(player, containerId, o.rejected().get(), server.getTickCount());
		reply(player, containerId, true, "message.villageheart.rank.transferred", "You gave the village to %s. You are now a Steward.",
				List.of(o.targetName()));
		return true;
	}

	/** The gate already checked the rank. */
	private static boolean deposit(ServerPlayer player, int containerId) {
		var r = Treasury.depositInventory(player);
		if (r.accepted() == 0) {
			reply(player, containerId, false, "message.villageheart.treasury.no_emeralds", "You carry no emeralds", List.of());
			return false;
		}
		if (r.settledWorkers() > 0) {
			reply(player, containerId, true, "message.villageheart.treasury.deposited_settled", "Deposited %s. Paid %s striking workers. Treasury: %s",
					List.of(Plural.emeralds(r.accepted()), Integer.toString(r.settledWorkers())));
		} else {
			reply(player, containerId, true, "message.villageheart.treasury.deposited", "Deposited %s. Treasury: %s",
					List.of(Plural.emeralds(r.accepted()), Integer.toString(r.treasuryAfter())));
		}
		return true;
	}

	private static boolean setGuardShift(ServerPlayer player, int containerId, MinecraftServer server, VillageState state, HeartAction.SetGuardShift g) {
		boolean guard = state.worker(g.villager()).filter(r -> r.jobId().equals(JobType.GUARD.id())).isPresent();
		if (!guard) return reject(player, containerId, Rejection.NOT_A_GUARD, server.getTickCount());
		Optional<dev.villageheart.core.guard.Shift> pin = switch (g.choice()) {
			case 1 -> Optional.of(dev.villageheart.core.guard.Shift.DAY);
			case 2 -> Optional.of(dev.villageheart.core.guard.Shift.NIGHT);
			default -> Optional.empty();
		};
		VillageClaims.data(server).update(s -> s.withGuardPin(g.villager(), pin));
		reply(player, containerId, true, "message.villageheart.heart.shift_set", "Shift set.", List.of());
		return true;
	}

	/** #52: Sword or Bow. The gate checked the rank and the range. */
	private static boolean setGuardRole(ServerPlayer player, int containerId, MinecraftServer server, VillageState state, HeartAction.SetGuardRole g) {
		boolean guard = state.worker(g.villager()).filter(r -> r.jobId().equals(JobType.GUARD.id())).isPresent();
		if (!guard) return reject(player, containerId, Rejection.NOT_A_GUARD, server.getTickCount());
		dev.villageheart.core.guard.GuardRole role = dev.villageheart.core.guard.GuardRole.values()[g.role()];
		VillageClaims.data(server).update(s -> s.withGuardRole(g.villager(), role));
		reply(player, containerId, true, "message.villageheart.heart.role_set", "Role set.", List.of());
		return true;
	}

	/** The caravan's rule for one item (#91). The gate checked the rank and the range. */
	private static boolean setExportRule(ServerPlayer player, int containerId, MinecraftServer server, HeartAction.SetExportRule e) {
		dev.villageheart.core.market.ExportRule rule = switch (e.kind()) {
			case 1 -> dev.villageheart.core.market.ExportRule.keep(e.keep());
			case 2 -> dev.villageheart.core.market.ExportRule.NEVER;
			default -> null;
		};
		dev.villageheart.market.Caravans.setRule(server, e.item(), rule);
		reply(player, containerId, true, "message.villageheart.caravan.rule_set", "Export rule set", List.of());
		return true;
	}

	private static boolean toggleOrder(ServerPlayer player, int containerId, MinecraftServer server, HeartAction.ToggleOrder o) {
		if (!dev.villageheart.market.Caravans.toggleListing(server, o.listing())) return reject(player, containerId, Rejection.NOT_LISTED, server.getTickCount());
		reply(player, containerId, true, "message.villageheart.caravan.order_set", "Shopping list changed", List.of());
		return true;
	}

	/** The gate already checked the rank and the range. */
	private static boolean setReserves(ServerPlayer player, int containerId, MinecraftServer server, HeartAction.SetReserves r) {
		dev.villageheart.market.Markets.setReserves(server, r.reserves());
		reply(player, containerId, true, "message.villageheart.market.reserves_set", "Keeping %s days of food, %s of each item",
				List.of(Integer.toString(r.foodDays()), Integer.toString(r.itemReserve())));
		return true;
	}

	private static boolean withdraw(ServerPlayer player, int containerId, HeartAction.Withdraw w) {
		int taken = Treasury.withdraw(player, w.amount());
		if (taken == 0) {
			reply(player, containerId, false, "message.villageheart.treasury.empty", "The treasury is empty", List.of());
			return false;
		}
		int after = VillageClaims.current(player.level().getServer()).map(VillageState::treasury).orElse(0);
		reply(player, containerId, true, "message.villageheart.treasury.withdrawn", "Withdrew %s. Treasury: %s",
				List.of(Plural.emeralds(taken), Integer.toString(after)));
		return true;
	}

	private static String refusalText(HireRefusal r) {
		return switch (r) {
			case NO_VILLAGE -> "There is no village in this world.";
			case NOT_A_VILLAGER -> "That is not a villager.";
			case NOT_ADULT -> "Only adult villagers can be hired.";
			case NITWIT -> "Nitwits cannot work.";
			case OUTSIDE_CLAIM -> "That villager is outside the village.";
			case GUARD_AT_NIGHT -> "Guards are hired by day. Try again in the morning.";
			case ALREADY_EMPLOYED -> "That villager already has a job.";
			case TIER_LOCKED -> "The village is too small for that job.";
			case NOT_IN_PREFERRED_BUILDING -> "That building has no free job block.";
			case NO_FREE_SLOT -> "There is no free job block for that job.";
			case NO_FREE_CHEST -> "That building needs another chest: each worker needs a chest of their own.";
		};
	}

	// ---- replies -------------------------------------------------------------------------------

	private static void reply(ServerPlayer player, int containerId, boolean ok, String key, String fallback, List<String> args) {
		HeartNetwork.send(player, new HeartActionResultPayload(containerId, ok, key, fallback, args));
	}

	/** Always returns false (so an action can {@code return reject(...)}). */
	private static boolean reject(ServerPlayer player, int containerId, Rejection why, long now) {
		UUID id = player.getUUID();
		if (why == Rejection.RATE_LIMITED) {
			Long last = RATE_REPLIED.get(id);
			if (last != null && now >= last && now - last < RATE_REPLY_TICKS) return false;
			RATE_REPLIED.put(id, now);
		}
		if (why == Rejection.NO_PERMISSION) {
			// a normal client never sends this (the buttons are hidden): warn, but at most once per player per minute
			Long last = WARNED.get(id);
			if (last == null || now < last || now - last >= WARN_TICKS) {
				WARNED.put(id, now);
				warnCount++;
				VillageHeart.LOG.warn("{} sent a Heart screen action without permission", player.getName().getString());
			}
		} else {
			VillageHeart.LOG.debug("Heart screen action from {} rejected: {}", player.getName().getString(), why);
		}
		reply(player, containerId, false, why.langKey(), why.message(), List.of());
		return false;
	}
}
