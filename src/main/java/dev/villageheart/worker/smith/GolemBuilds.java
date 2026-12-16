package dev.villageheart.worker.smith;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.Balance;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.stock.Stockpiles;
import dev.villageheart.worker.Workers;
import dev.villageheart.world.VillageClaims;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A golem build in progress, keyed by the Smithy marker. The materials are taken when it starts. Breaking the Smithy gives them back
 * and removes the entry in the same tick, so a refund cannot happen twice; the entry stays until they can really be given back.
 */
public final class GolemBuilds {
	private GolemBuilds() {}

	/**
	 * Compare-and-insert. False when this Smithy already has a build: nothing changes (its progress is kept) and the caller gives its
	 * materials back.
	 */
	public static boolean start(MinecraftServer server, HeartLocation smithy) {
		boolean[] started = {false};
		VillageClaims.data(server).update(v -> {
			if (v.golemProgress(smithy) >= 0) return v;
			started[0] = true;
			return v.withGolemBuild(smithy, 0);
		});
		return started[0];
	}

	public static void progress(MinecraftServer server, HeartLocation smithy, int ticks) {
		VillageClaims.data(server).update(v -> v.golemProgress(smithy) < 0 ? v : v.withGolemBuild(smithy, ticks));
	}

	public static boolean finish(MinecraftServer server, HeartLocation smithy) {
		boolean[] removed = {false};
		VillageClaims.data(server).update(v -> {
			if (v.golemProgress(smithy) < 0) return v;
			removed[0] = true;
			return v.withoutGolemBuild(smithy);
		});
		return removed[0];
	}

	/** Smithies whose refund is waiting for their chunk, so the wait is logged once, not every 100 ticks. */
	private static final Set<HeartLocation> WAITING = new HashSet<>();

	/**
	 * Returns 36 ingots and the pumpkin: Storage first, then a drop at the marker. The entry goes only when they really land (#25):
	 * while the marker's chunk is not loaded, Storage must take all of it, else the entry stays and the next try (every 100 ticks
	 * from {@link SmithySystem}) gives it back once the chunk loads. Removing the entry and giving the items happen in one tick, so
	 * a refund cannot happen twice.
	 */
	public static void refund(MinecraftServer server, HeartLocation smithy) {
		ServerLevel level = Workers.levelOf(server, smithy);
		BlockPos at = new BlockPos(smithy.x(), smithy.y(), smithy.z());
		ItemStack ingots = new ItemStack(Items.IRON_INGOT, Balance.GOLEM_INGOTS);
		ItemStack pumpkin = new ItemStack(Items.CARVED_PUMPKIN, 1);
		if (level == null || !(loaded(level, at) || (Stockpiles.storageLevel(server).isPresent() && Stockpiles.canTakeAll(level, ingots, pumpkin)))) {
			if (WAITING.add(smithy)) VillageHeart.LOG.info("Golem build at {}: the chunk is not loaded and Storage cannot take the materials, they stay saved until it is", smithy);
			return;
		}
		boolean[] had = {false};
		VillageClaims.data(server).update(v -> {
			if (v.golemProgress(smithy) < 0) return v;
			had[0] = true;
			return v.withoutGolemBuild(smithy);
		});
		WAITING.remove(smithy);
		if (!had[0]) return;
		give(level, at, ingots);
		give(level, at, pumpkin);
	}

	private static boolean loaded(ServerLevel level, BlockPos at) {
		return level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null;
	}

	private static void give(ServerLevel level, BlockPos at, ItemStack stack) {
		if (Stockpiles.storageLevel(level.getServer()).isPresent()) Stockpiles.deposit(level, at, stack);
		if (stack.isEmpty()) return;
		// refund checked that the chunk is loaded or that Storage takes it all, so a drop here always lands
		Containers.dropItemStack(level, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, stack);
	}

	public static void refundAll(MinecraftServer server) {
		var v = VillageClaims.current(server);
		if (v.isEmpty()) return;
		for (HeartLocation smithy : List.copyOf(v.get().golemBuilds().keySet())) refund(server, smithy);
	}

	/** A Smithy that is no longer registered gives its build back. An invalid-but-registered Smithy keeps the build paused. */
	public static void refundUnregistered(MinecraftServer server) {
		var v = VillageClaims.current(server);
		if (v.isEmpty()) return;
		for (HeartLocation smithy : List.copyOf(v.get().golemBuilds().keySet())) {
			if (v.get().building(smithy).isEmpty()) refund(server, smithy);
		}
	}

	public static Optional<Integer> of(MinecraftServer server, HeartLocation smithy) {
		return VillageClaims.current(server).map(v -> v.golemProgress(smithy)).filter(p -> p >= 0);
	}
}
