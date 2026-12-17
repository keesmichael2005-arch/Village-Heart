package dev.villageheart.worker;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.mojang.serialization.Codec;
import dev.villageheart.VillageHeart;
import dev.villageheart.world.VillageTicker;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.InteractWithDoor;
import net.minecraft.world.entity.ai.behavior.LookAtTargetSink;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.behavior.Swim;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.ai.behavior.VillagerPanicTrigger;
import net.minecraft.world.entity.ai.behavior.WakeUp;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;

/**
 * A worker the player fires empties its pockets at Storage before anything else (#117, Kees 2026-12-18): what it carried for its old job
 * (a farmer's crops, say) would otherwise fill the pockets it needs for a new one. Firing marks the villager (a saved attachment, so the
 * errand survives a reload); while the mark is on, its brain is this small one, whose only task is a {@link DepositTrip} that hands in
 * everything it carries, the tool slot too. What Storage cannot take is dropped at its feet (#25). Hired again before it is done (into any
 * job, its old one too), it still empties its pockets first and then starts the new job with the worker brain. When the pockets are empty
 * the mark goes and the brain is rebuilt: the vanilla brain for an unhired villager, the worker brain for a hired one.
 */
public final class CleanOut {
	/** The mark: present (true) while the villager still owes a clean-out. Absent on every villager of an old save. */
	public static final AttachmentType<Boolean> PENDING = AttachmentRegistry.createPersistent(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "clean_out"), Codec.BOOL);

	private static final float SPEED = 0.5F;
	/** Brains built by {@link #install}: a pending villager running another brain (or the reverse) is rebuilt at the end of the tick. */
	private static final Set<Brain<?>> INSTALLED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
	/** Villagers whose brain may not match their mark: checked at the end of the server tick, never inside a brain tick. */
	private static final Set<Villager> RECHECK = new LinkedHashSet<>();

	private CleanOut() {}

	/** Registers the attachment type, and the end-of-tick brain check (also run for every villager that loads with the mark). */
	public static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager v && pending(v)) RECHECK.add(v);
		});
		ServerTickEvents.END_SERVER_TICK.register(CleanOut::recheck);
	}

	public static boolean pending(Entity e) { return Boolean.TRUE.equals(e.getAttached(PENDING)); }

	/** Marks a villager the player fired, when it carries anything. The caller rebuilds the brain (firing does). */
	static void markIfCarrying(Villager v) {
		if (carries(v)) v.setAttached(PENDING, true);
	}

	private static boolean carries(Villager v) {
		var inv = v.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty()) return true;
		return false;
	}

	/** The pockets are empty (or the errand is given up): the mark goes, and the brain is rebuilt at the end of this tick. */
	static void finish(Villager v) {
		v.removeAttached(PENDING);
		Workers.setTripStatus(v.getUUID(), null);
		RECHECK.add(v);
	}

	/** Drops one carried stack at the villager's feet (Storage cannot take it, #25). */
	static void drop(ServerLevel level, Villager v, int slot) {
		ItemStack s = v.getInventory().getItem(slot);
		if (s.isEmpty()) return;
		v.getInventory().setItem(slot, ItemStack.EMPTY);
		net.minecraft.world.Containers.dropItemStack(level, v.getX(), v.getY(), v.getZ(), s);
	}

	/** Drops everything still carried at the villager's feet. */
	static void dropAll(ServerLevel level, Villager v) {
		for (int i = 0; i < v.getInventory().getContainerSize(); i++) drop(level, v, i);
	}

	/** True when the villager's brain was built by {@link #install}. */
	public static boolean isCleanOutBrain(Villager v) { return INSTALLED.contains(v.getBrain()); }

	private static void recheck(MinecraftServer server) {
		if (RECHECK.isEmpty()) return;
		List<Villager> batch = List.copyOf(RECHECK);
		RECHECK.clear();
		try (var t = VillageTicker.section()) {
			for (Villager v : batch) {
				if (v.isRemoved() || !(v.level() instanceof ServerLevel level)) continue;
				if (pending(v) == isCleanOutBrain(v)) continue;
				v.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
				v.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
				v.refreshBrain(level);
			}
		}
	}

	/**
	 * The brain of a villager that still owes a clean-out (from the brain mixin): swim, doors and gates, panic as vanilla does, and the
	 * one trip. No job, no job site, no bed: the trip is short, and the usual brain comes back when it is done.
	 */
	public static void install(Villager villager, Brain<Villager> brain) {
		var profession = villager.getVillagerData().profession();
		brain.addActivity(Activity.CORE, ImmutableList.of(
				WorkerBrain.p(0, new Swim<>(0.8F)),
				WorkerBrain.p(0, InteractWithDoor.create()),
				WorkerBrain.p(0, new dev.villageheart.defence.GateTraffic()),
				WorkerBrain.p(0, new LookAtTargetSink(45, 90)),
				WorkerBrain.p(0, new VillagerPanicTrigger()),
				WorkerBrain.p(0, WakeUp.create()),
				WorkerBrain.p(1, new MoveToTargetSink())));
		brain.addActivity(Activity.IDLE, ImmutableList.of(
				WorkerBrain.p(1, DepositTrip.cleanOut()),
				WorkerBrain.look()));
		brain.addActivity(Activity.PANIC, VillagerGoalPackages.getPanicPackage(profession, SPEED));
		brain.setCoreActivities(ImmutableSet.of(Activity.CORE));
		brain.setDefaultActivity(Activity.IDLE);
		brain.setActiveActivityIfPossible(Activity.IDLE);
		INSTALLED.add(brain);
	}
}
