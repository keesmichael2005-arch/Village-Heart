package dev.villageheart.worker.shelter;

import dev.villageheart.building.Buildings;
import dev.villageheart.core.Balance;
import dev.villageheart.core.building.BuildingKind;
import dev.villageheart.core.building.BuildingStatus;
import dev.villageheart.core.raid.ShelterPlanner;
import dev.villageheart.core.raid.ShelterStroll;
import dev.villageheart.core.room.RoomScan;
import dev.villageheart.core.room.Pos;
import dev.villageheart.needs.Housing;
import dev.villageheart.worker.job.WalkTo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Where a sheltering worker is walking, and the targets already found unreachable (M25 plan 3.2). Not saved: a reload chooses again.
 */
public final class ShelterRuntime {
	private static final Map<UUID, Walk> WALKS = new HashMap<>();

	private ShelterRuntime() {}

	public static void resetForTests() { WALKS.clear(); }

	/** True when this worker has a shelter to stand in. False is the Heart's "no shelter". */
	public static boolean hasTarget(Villager v) {
		Walk w = WALKS.get(v.getUUID());
		return w != null && w.goal != null;
	}

	public static void release(Villager v) {
		Walk w = WALKS.remove(v.getUUID());
		if (w == null) return;
		w.walk.release(v);
		if (w.strolling) v.getNavigation().stop();
	}

	public static void tick(ServerLevel level, Villager v, long now) {
		Walk w = WALKS.computeIfAbsent(v.getUUID(), id -> new Walk());
		// #118: inside its shelter room it walks about within the room and never leaves; the door stays shut
		if (w.room != null && inside(v, w.room)) {
			stroll(level, v, w, now);
			return;
		}
		w.strolling = false;
		// Choosing scans every building and villager near this one, and every sheltering villager asks each tick: ask again every
		// SHELTER_PICK_TICKS (at once the first time, and after a target turned out to be unreachable), and keep walking in between.
		if (now - w.picked >= Balance.SHELTER_PICK_TICKS) {
			Housing.rebuild(level.getServer());
			w.picked = now;
			Optional<ShelterPlanner.ShelterTarget> choice = pick(level, v, w.rejected);
			if (choice.isEmpty()) {
				w.goal = null;
				w.walk.release(v);
				return;
			}
			Pos at = choice.get().pos();
			BlockPos chosen = new BlockPos(at.x(), at.y(), at.z());
			if (w.goal == null || !w.goal.equals(chosen)) {
				w.goal = chosen;
				w.room = roomOf(level, choice.get());
				w.cells = w.room == null ? List.of() : ShelterStroll.cells(w.room.interior(), furniture(w.room));
				w.look = lookAt(level, choice.get());
				w.begun = now;
				w.walk.begin(chosen, Balance.SHELTER_ARRIVE, now).purpose("shelter");
			}
		}
		if (w.goal == null) return;
		BlockPos pos = w.goal;
		if (w.begun != now && now - w.begun >= Balance.SHELTER_REPATH_TICKS && WalkTo.distance(v, pos) > Balance.SHELTER_ARRIVE) {
			w.begun = now;
			w.walk.begin(pos, Balance.SHELTER_ARRIVE, now).purpose("shelter");
		}
		WalkTo.State state = w.walk.tick(v, now);
		if (state == WalkTo.State.UNREACHABLE) {
			w.rejected.add(pos.asLong());
			w.goal = null;
			w.picked = Long.MIN_VALUE / 2;
			w.walk.release(v);
			return;
		}
		if (state == WalkTo.State.ARRIVED && WalkTo.distance(v, pos) > Balance.SHELTER_DRIFT) {
			w.begun = now;
			w.walk.begin(pos, Balance.SHELTER_ARRIVE, now).purpose("shelter");
			return;
		}
		if (state == WalkTo.State.ARRIVED) v.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(w.look));
	}

	/** True when the villager's feet (or the cell above, a villager on a bed or a slab) are in the room. */
	private static boolean inside(Villager v, RoomScan room) {
		Pos feet = new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ());
		return room.contains(feet) || room.contains(new Pos(feet.x(), feet.y() + 1, feet.z()));
	}

	/**
	 * #118: in the room, from one cell of it to another every so often; the door is kept shut. The few steps are Minecraft's own walker on a
	 * path that stays in the room (every node an air cell of the room, or on its furniture), not the village route: the route planner's ways
	 * round a jam (back along the trail, a step away from the other walker) can lead out of the door.
	 */
	private static void stroll(ServerLevel level, Villager v, Walk w, long now) {
		keepDoorShut(level, w.room);
		if (w.walk.active()) w.walk.release(v); // the walk that brought it here is over
		if (!w.strolling || now >= w.nextStroll) {
			w.nextStroll = now + Balance.SHELTER_STROLL_TICKS + v.getRandom().nextInt(Balance.SHELTER_STROLL_SPREAD);
			w.strolling = true;
			Optional<Pos> next = ShelterStroll.next(w.cells, new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ()), v.getRandom().nextInt(1 << 16));
			if (next.isPresent()) {
				var path = v.getNavigation().createPath(new BlockPos(next.get().x(), next.get().y(), next.get().z()), 0);
				if (path != null && staysIn(path, w.room)) v.getNavigation().moveTo(path, STROLL_SPEED);
			}
		}
	}

	private static final double STROLL_SPEED = 0.5;

	/** Every node of the path is an air cell of the room, or a piece of its furniture with the room's air above. */
	private static boolean staysIn(net.minecraft.world.level.pathfinder.Path path, RoomScan room) {
		for (int i = 0; i < path.getNodeCount(); i++) {
			BlockPos n = path.getNode(i).asBlockPos();
			Pos p = new Pos(n.getX(), n.getY(), n.getZ());
			if (!room.contains(p) && !(room.occupies(p) && room.contains(new Pos(p.x(), p.y() + 1, p.z())))) return false;
		}
		return true;
	}

	/** #118: the shelter room's door stays shut while villagers shelter, unless someone stands in the doorway (one still coming in). */
	private static void keepDoorShut(ServerLevel level, RoomScan room) {
		if (room.door() == null) return;
		BlockPos door = new BlockPos(room.door().x(), room.door().y(), room.door().z());
		var state = level.getBlockState(door);
		if (!(state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock block) || !state.hasProperty(net.minecraft.world.level.block.DoorBlock.OPEN)) return;
		boolean inDoorway = !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(door).inflate(0.6, 0.0, 0.6),
				e -> e.isAlive() && (e instanceof Villager || e instanceof net.minecraft.world.entity.player.Player)).isEmpty();
		if (ShelterStroll.closeDoor(state.getValue(net.minecraft.world.level.block.DoorBlock.OPEN), true, inDoorway)) block.setOpen(null, level, state, door, false);
	}

	/** Every content cell of the room (beds, chests, workstations, torches): not a cell to walk to. */
	private static Set<Long> furniture(RoomScan room) {
		Set<Long> out = new HashSet<>();
		for (List<Pos> ps : room.contents().values()) for (Pos p : ps) out.add(p.pack());
		return out;
	}

	/** The valid room the shelter target is in: the room whose door it is, or the House that holds the bed. Null for a bed outside any room. */
	private static RoomScan roomOf(ServerLevel level, ShelterPlanner.ShelterTarget target) {
		for (Buildings.BuildingView b : Buildings.all(level.getServer())) {
			if (b.level() != level || b.status() != BuildingStatus.VALID || b.type().kind() != BuildingKind.ROOM || b.latestScan().isEmpty()) continue;
			RoomScan scan = b.latestScan().get();
			if (target.kind() == ShelterPlanner.Kind.ROOM ? target.pos().equals(scan.start()) : scan.positions(dev.villageheart.core.room.RoomContents.BED).contains(target.pos())) return scan;
		}
		return null;
	}

	private static Optional<ShelterPlanner.ShelterTarget> pick(ServerLevel level, Villager v, Set<Long> rejected) {
		Set<Long> houseBeds = new HashSet<>();
		for (long bed : Housing.beds(level.getServer()).houseBeds()) if (!rejected.contains(bed)) houseBeds.add(bed);
		Set<Long> taken = new HashSet<>();
		for (Villager other : level.getEntities(EntityType.VILLAGER, v.getBoundingBox().inflate(96), e -> e != v)) {
			Housing.home(other).ifPresent(g -> {
				if (g.dimension().equals(level.dimension())) taken.add(g.pos().asLong());
			});
		}
		Optional<Pos> home = Optional.empty();
		var mine = Housing.home(v);
		if (mine.isPresent() && mine.get().dimension().equals(level.dimension())) {
			long packed = mine.get().pos().asLong();
			if (!rejected.contains(packed)) home = Optional.of(new Pos(mine.get().pos().getX(), mine.get().pos().getY(), mine.get().pos().getZ()));
		}
		List<Pos> doors = new ArrayList<>();
		for (Buildings.BuildingView b : Buildings.all(level.getServer())) {
			if (b.level() != level || b.status() != BuildingStatus.VALID || b.type().kind() != BuildingKind.ROOM) continue;
			if (b.latestScan().isEmpty()) continue;
			Pos start = b.latestScan().get().start();
			if (start == null || rejected.contains(start.pack())) continue;
			doors.add(start);
		}
		return ShelterPlanner.choose(home, houseBeds, taken, doors, new Pos(v.getBlockX(), v.getBlockY(), v.getBlockZ()));
	}

	/** A bed is looked at on its own block. A room is looked at through its door. */
	private static BlockPos lookAt(ServerLevel level, ShelterPlanner.ShelterTarget target) {
		if (target.kind() != ShelterPlanner.Kind.ROOM) return new BlockPos(target.pos().x(), target.pos().y(), target.pos().z());
		for (Buildings.BuildingView b : Buildings.all(level.getServer())) {
			if (b.latestScan().isEmpty()) continue;
			var scan = b.latestScan().get();
			if (scan.start() == null || !scan.start().equals(target.pos()) || scan.door() == null) continue;
			return new BlockPos(scan.door().x(), scan.door().y(), scan.door().z());
		}
		return new BlockPos(target.pos().x(), target.pos().y(), target.pos().z());
	}

	private static final class Walk {
		final WalkTo walk = new WalkTo();
		final Set<Long> rejected = new HashSet<>();
		BlockPos goal;
		BlockPos look;
		/** #118: the room of the shelter, the cells of it to walk about in, and when it walks to the next one. */
		RoomScan room;
		List<Pos> cells = List.of();
		boolean strolling;
		long nextStroll;
		long begun;
		long picked = Long.MIN_VALUE / 2;
	}
}
