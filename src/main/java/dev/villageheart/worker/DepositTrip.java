package dev.villageheart.worker;

import com.google.common.collect.ImmutableMap;
import dev.villageheart.core.Balance;
import dev.villageheart.core.farm.FarmKeep;
import dev.villageheart.core.job.FoodKeep;
import dev.villageheart.core.worker.DayPhase;
import dev.villageheart.core.worker.WorkerStatus;
import dev.villageheart.stock.Stockpiles;
import dev.villageheart.worker.job.WalkTo;
import dev.villageheart.worker.job.WorkstationStand;
import dev.villageheart.world.VillageTicker;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

/**
 * A worker carries what it holds (the villager inventory, minus what its job keeps and up to 12 food points for itself and breeding) to Storage
 * when the cargo slots are full, or when work has ended (the meeting) or the walk home has started, with anything carried. The tool slot is
 * never handed in. It walks to a spot beside the chest that will take the goods (for the top chest of a two-high stack, the floor beside the
 * stack; a chest with nowhere to stand beside it is skipped for one that can be reached, #76) and puts one item in every
 * {@link Balance#DEPOSIT_TICKS_PER_ITEM}. Whatever does not fit is kept. No Storage with space: status STORAGE_FULL (and the village's
 * "Storage full" alert is asked for). The walk has no time limit and is not given up when the worker is stuck: it keeps trying, breaks out of
 * a cage of natural leaves, and shows STORAGE_UNREACHABLE until it gets there. After a failed trip the worker waits 200 ticks before trying
 * again. Trip state is not saved: after a reload the start condition is simply evaluated again.
 *
 * <p>The clean-out trip ({@link #cleanOut}, #117) is the same walk for a villager the player fired, in the brain of {@link CleanOut}: it hands in
 * everything it carries (nothing kept, the tool slot too), at any time of day and in any weather. A carried stack that no Storage chest it can
 * stand beside will take is dropped at its feet (#25), once every Storage has been read; so is what it still carries when it is still on the
 * way, or still waiting for Storage to be read, {@link Balance#CLEAN_OUT_MAX_TICKS} after the errand began. When the pockets are empty the mark goes ({@link CleanOut#finish}).
 */
public final class DepositTrip extends Behavior<Villager> {
	private static final int COOLDOWN = 200;
	/** No time limit on a trip: the behaviour runs until it delivers, fails, or the worker should stop. */
	private static final int MAX_RUN = Integer.MAX_VALUE / 4;

	private long cooldownUntil;
	private BlockPos stand;
	private BlockPos chest;
	private long started;
	private boolean delivered;
	private boolean failed;
	private boolean arrived;
	/** The walk is stalled and has been dealt with (status shown, leaves broken). */
	private boolean stuck;
	private long nextPut;
	private final WalkTo walk = new WalkTo();
	/** The clean-out trip of a fired villager (#117) rather than a worker's deposit trip. */
	private final boolean cleanOut;
	/** Clean-out: the game time of the errand's first start check in this brain, or -1. */
	private long errandSince = -1;

	DepositTrip() { this(false); }

	private DepositTrip(boolean cleanOut) {
		super(ImmutableMap.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED), MAX_RUN);
		this.cleanOut = cleanOut;
	}

	/** The clean-out trip (#117): see the class comment. */
	static DepositTrip cleanOut() { return new DepositTrip(true); }

	/**
	 * What the worker never hands in, per item type: what its job keeps ({@link JobBehaviours#keep}: the saplings a lumberjack plants, the
	 * seeds a farmer sows) plus the food it needs for itself and for breeding ({@link FoodKeep}: up to
	 * {@link Balance#WORKER_FOOD_KEEP} food points, bread first, counting the food the job keeps).
	 */
	private static java.util.Map<net.minecraft.world.item.Item, Integer> kept(Villager v) {
		java.util.Map<net.minecraft.world.item.Item, Integer> have = new java.util.LinkedHashMap<>();
		SimpleContainer inv = v.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty()) have.merge(s.getItem(), s.getCount(), Integer::sum);
		}
		java.util.Map<net.minecraft.world.item.Item, Integer> keep = new java.util.HashMap<>();
		java.util.Map<String, Integer> byId = new java.util.HashMap<>();
		java.util.Map<String, Integer> jobKept = new java.util.HashMap<>();
		for (var e : have.entrySet()) {
			int k = Math.min(e.getValue(), JobBehaviours.keep(v, e.getKey()));
			keep.put(e.getKey(), k);
			String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getKey()).toString();
			byId.put(id, e.getValue());
			jobKept.put(id, k);
		}
		for (var e : (JobBehaviours.foodKeepApplies(v) ? FoodKeep.topUp(byId, jobKept) : java.util.Map.<String, Integer>of()).entrySet()) {
			net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(e.getKey()));
			keep.merge(item, e.getValue(), Integer::sum);
		}
		return keep;
	}

	/** The portions to hand in: (slot, count) per inventory slot, after the kept amounts of each item type are set aside. */
	private static java.util.List<int[]> depositable(Villager v) {
		java.util.List<int[]> out = new java.util.ArrayList<>();
		if (CleanOut.pending(v)) {
			// a fired villager's clean-out (#117): everything goes, the tool slot too
			SimpleContainer inv = v.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty()) out.add(new int[] {i, inv.getItem(i).getCount()});
			return out;
		}
		java.util.Map<net.minecraft.world.item.Item, Integer> keepLeft = kept(v);
		SimpleContainer inv = v.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			if (i == dev.villageheart.core.job.PocketRules.TOOL_SLOT && dev.villageheart.worker.pocket.Pockets.holdingTool(v)) continue;
			int left = keepLeft.getOrDefault(s.getItem(), 0);
			int keptHere = Math.min(left, s.getCount());
			keepLeft.put(s.getItem(), left - keptHere);
			if (s.getCount() - keptHere > 0) out.add(new int[] {i, s.getCount() - keptHere});
		}
		return out;
	}

	public static double load(Villager v) {
		double load = 0;
		SimpleContainer inv = v.getInventory();
		for (int[] d : depositable(v)) load += (double) d[1] / inv.getItem(d[0]).getMaxStackSize();
		return load;
	}

	/**
	 * The start condition without cooldowns: something to hand in, and either every cargo slot is taken or work has ended (the meeting, or
	 * the walk home). The tool slot is not a cargo slot, and a tool that still has to go back into the worker's chest waits. Jobs yield to
	 * a trip while this is true (a worker that cannot deposit stops gathering, DESIGN section 6).
	 */
	public static boolean wanted(ServerLevel level, Villager villager) {
		dev.villageheart.worker.pocket.Pockets.settleToolSlot(villager);
		double load = load(villager);
		if (load <= 0) return false;
		if (dev.villageheart.worker.pocket.Pockets.mustReturnTool(level, villager)) return false;
		// the worker's own evening (#116): with a tavern the meeting ends at 10000 and the goer's evening is TAVERN
		DayPhase phase = WorkerBrain.phaseFor(villager, level);
		boolean handIn = phase == DayPhase.MEET || phase == DayPhase.GO_HOME || phase == DayPhase.TAVERN;
		var data = villager.getAttached(dev.villageheart.worker.WorkerAttachments.WORKER);
		if (data != null && data.job() == dev.villageheart.core.worker.JobType.FARMER) {
			if (handIn) return true;
			java.util.Map<String, Integer> have = new java.util.HashMap<>();
			SimpleContainer inv = villager.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack s = inv.getItem(i);
				if (s.isEmpty()) continue;
				String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
				have.merge(id, s.getCount(), Integer::sum);
			}
			return FarmKeep.hasStorageBatch(have);
		}
		boolean full = dev.villageheart.worker.pocket.Pockets.cargoFull(villager) || JobBehaviours.depositNow(villager);
		return handIn || full;
	}

	private static ItemStack firstCarried(Villager v) {
		java.util.List<int[]> d = depositable(v);
		if (d.isEmpty()) return ItemStack.EMPTY;
		ItemStack s = v.getInventory().getItem(d.get(0)[0]).copy();
		s.setCount(d.get(0)[1]);
		return s;
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		if (cleanOut) return startCleanOut(level, villager);
		if (Workers.shouldWander(level, villager)) return false; // the work-day stroll does not deliver
		if (Workers.tripRunning(villager)) return false; // at most one trip per worker, whichever activity started it
		// A trip already walking finishes. Rain does not start a new one: what is still carried waits for the usual deposit.
		if (WorkWeather.waiting(level, villager)) return false;
		if ((level.getGameTime() + villager.getId()) % 20 != 0 || level.getGameTime() < cooldownUntil) return false;
		try (var t = VillageTicker.section()) {
			if (load(villager) <= 0) {
				Workers.setTripStatus(villager.getUUID(), null);
				return false;
			}
			if (!wanted(level, villager)) return false;
			ItemStack first = firstCarried(villager);
			Optional<BlockPos> box = Stockpiles.receivingChest(level, villager.blockPosition(), first, reachable(level));
			Optional<BlockPos> spot = box.flatMap(b -> WorkstationStand.chestSpot(level, b));
			if (spot.isEmpty()) {
				if (Stockpiles.hasSpaceFor(level, first)) {
					// #76: only chests nobody can stand beside have room
					Workers.setTripStatus(villager.getUUID(), WorkerStatus.STORAGE_UNREACHABLE);
				} else {
					Stockpiles.deposit(level, villager.blockPosition(), first.copy()); // stores nothing; lets the village alert notice
					Workers.setTripStatus(villager.getUUID(), WorkerStatus.STORAGE_FULL);
				}
				cooldownUntil = level.getGameTime() + COOLDOWN;
				return false;
			}
			chest = box.get();
			stand = spot.get();
			return true;
		}
	}

	/**
	 * The clean-out's start (#117), once a second: with no village left the pockets stay as they are (breaking the Heart releases everyone as
	 * they are); a stack no reachable Storage chest will take is dropped at the villager's feet; empty pockets end the errand.
	 */
	private boolean startCleanOut(ServerLevel level, Villager villager) {
		if (Workers.tripRunning(villager)) return false;
		if ((level.getGameTime() + villager.getId()) % 20 != 0) return false;
		try (var t = VillageTicker.section()) {
			if (!CleanOut.pending(villager)) return false;
			if (dev.villageheart.world.VillageClaims.current(level.getServer()).isEmpty()) {
				CleanOut.finish(villager);
				return false;
			}
			if (errandSince < 0) errandSince = level.getGameTime();
			if (level.getGameTime() - errandSince > Balance.CLEAN_OUT_MAX_TICKS) {
				giveUp(level, villager);
				return false;
			}
			boolean read = Stockpiles.allRead(level.getServer());
			for (int[] d : depositable(villager)) {
				ItemStack s = villager.getInventory().getItem(d[0]);
				if (Stockpiles.receivingChest(level, villager.blockPosition(), s, reachable(level)).isPresent()) continue;
				if (!read) return false; // a Storage not read yet (just loaded) may well have room: wait for it
				CleanOut.drop(level, villager, d[0]);
			}
			if (load(villager) <= 0) {
				CleanOut.finish(villager);
				return false;
			}
			Optional<BlockPos> box = Stockpiles.receivingChest(level, villager.blockPosition(), firstCarried(villager), reachable(level));
			Optional<BlockPos> spot = box.flatMap(b -> WorkstationStand.chestSpot(level, b));
			if (spot.isEmpty()) return false; // not reached: every stack left has a chest it can stand beside
			chest = box.get();
			stand = spot.get();
			return true;
		}
	}

	/** Clean-out overdue: what is still carried is dropped at the villager's feet and the errand ends (#117). */
	private void giveUp(ServerLevel level, Villager villager) {
		dev.villageheart.VillageHeart.LOG.info("[trip] fired villager at {} has not emptied its pockets at Storage in {} ticks: the rest is dropped at its feet",
				villager.blockPosition().toShortString(), level.getGameTime() - errandSince);
		CleanOut.dropAll(level, villager);
		CleanOut.finish(villager);
	}

	@Override
	protected void start(ServerLevel level, Villager villager, long gameTime) {
		started = gameTime;
		delivered = false;
		failed = false;
		arrived = false;
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET); // a trip walks with WalkTo; a left-over vanilla target would pull elsewhere
		Workers.setTripRunning(villager, true);
		stuck = false;
		walk.begin(stand, dev.villageheart.worker.job.WorkstationStand.REACH, gameTime).keepTrying().purpose("deposit");
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long gameTime) {
		if (cleanOut) return !delivered && !failed && CleanOut.pending(villager) && load(villager) > 0;
		if (Workers.shouldWander(level, villager)) return false; // the work-day stroll does not deliver
		if (delivered || failed) return false;
		return load(villager) > 0;
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long gameTime) {
		try (var t = VillageTicker.section()) {
			// M9: a long walk with its own path (WalkTo) instead of WALK_TARGET: the vanilla sink plans about 16 blocks and gives up on the
			// first dead end, and a lumberjack comes back from 30 blocks away, from the side of the Storage that has no door
			Workers.setTripRunning(villager, true); // refreshes the flag's clock: see Workers.tripRunning
			if (!arrived) {
				if (cleanOut && gameTime - errandSince > Balance.CLEAN_OUT_MAX_TICKS) {
					giveUp(level, villager);
					delivered = true;
					return;
				}
				WalkTo.State st = walk.tick(villager, gameTime);
				if (st == WalkTo.State.WALKING) {
					if (walk.stalled() && !stuck) {
						dev.villageheart.VillageHeart.LOG.info("[trip] the worker at {} is stuck on the way to the Storage chest at {}",
								villager.blockPosition().toShortString(), chest == null ? "?" : chest.toShortString());
						Workers.setTripStatus(villager.getUUID(), WorkerStatus.STORAGE_UNREACHABLE);
						int leaves = dev.villageheart.worker.job.LeafEscape.free(level, villager);
						if (leaves > 0) dev.villageheart.VillageHeart.LOG.info("[trip] the worker was boxed in by leaves: {} broken", leaves);
					}
					stuck = walk.stalled();
					return;
				}
				if (Workers.tripStatus(villager.getUUID()) == WorkerStatus.STORAGE_UNREACHABLE) Workers.setTripStatus(villager.getUUID(), null);
				arrived = true;
				walk.release(villager);
				nextPut = gameTime + Balance.DEPOSIT_TICKS_PER_ITEM;
				return;
			}
			if (chest != null) villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(chest));
			if (gameTime < nextPut) return;
			if (!putOne(level, villager)) return;
			nextPut = gameTime + Balance.DEPOSIT_TICKS_PER_ITEM;
			if (load(villager) <= 0) {
				delivered = true;
				Workers.setTripStatus(villager.getUUID(), null);
				if (cleanOut) CleanOut.finish(villager);
			}
		}
	}

	/** A chest a worker can put goods in: it has somewhere to stand beside it (#76). */
	private static java.util.function.Predicate<BlockPos> reachable(ServerLevel level) {
		return c -> WorkstationStand.chestSpot(level, c).isPresent();
	}

	/** Moves one carried item into {@link #chest}. False when the trip has ended (full, or walking on to the next chest). */
	private boolean putOne(ServerLevel level, Villager villager) {
		java.util.List<int[]> slots = depositable(villager);
		if (slots.isEmpty()) {
			delivered = true;
			return false;
		}
		SimpleContainer inv = villager.getInventory();
		int slot = slots.get(0)[0];
		ItemStack stack = inv.getItem(slot);
		ItemStack moving = stack.copy();
		moving.setCount(1);
		int stored = Stockpiles.depositOne(level, chest, moving);
		if (stored == 0) {
			Optional<BlockPos> next = Stockpiles.receivingChest(level, villager.blockPosition(), stack, reachable(level));
			if (next.isEmpty() && Stockpiles.hasSpaceFor(level, stack)) {
				failed = true; // only chests nobody can stand beside have room
				return false;
			}
			if (next.isEmpty() || next.get().equals(chest)) {
				delivered = true;
				Workers.setTripStatus(villager.getUUID(), WorkerStatus.STORAGE_FULL);
				cooldownUntil = level.getGameTime() + COOLDOWN;
				return false;
			}
			Optional<BlockPos> spot = WorkstationStand.chestSpot(level, next.get());
			if (spot.isEmpty()) {
				failed = true;
				return false;
			}
			chest = next.get();
			stand = spot.get();
			arrived = false;
			started = level.getGameTime();
			walk.begin(stand, dev.villageheart.worker.job.WorkstationStand.REACH, started).keepTrying().purpose("deposit");
			return false;
		}
		stack.shrink(1);
		inv.setChanged();
		return true;
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long gameTime) {
		Workers.setTripRunning(villager, false);
		walk.release(villager);
		if (!delivered && load(villager) > 0 && failed) {
			dev.villageheart.VillageHeart.LOG.info("[trip] deposit trip failed: worker at {} could not reach the Storage chest at {} after {} ticks (failed={})",
					villager.blockPosition().toShortString(), chest == null ? "?" : chest.toShortString(), gameTime - started, failed);
			int leaves = dev.villageheart.worker.job.LeafEscape.free(level, villager);
			if (leaves > 0) dev.villageheart.VillageHeart.LOG.info("[trip] the worker was boxed in by leaves: {} broken", leaves);
			Workers.setTripStatus(villager.getUUID(), WorkerStatus.STORAGE_UNREACHABLE);
			cooldownUntil = gameTime + COOLDOWN;
		}
	}
}
