package dev.villageheart.worker.ranch;

import dev.villageheart.core.ranch.AnimalKind;
import dev.villageheart.core.ranch.PenScanner;
import dev.villageheart.core.room.GroundWalk;
import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

/** The animals and the loose items standing in a pen (#61): an entity is in the pen when its block is pen floor, up to 2 above it. */
public final class PenAnimals {
	private PenAnimals() {}

	public static Optional<AnimalKind> kindOf(Entity e) {
		return AnimalKind.byEntity(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
	}

	/**
	 * The box for the entity lookup: the pen floor and its fence ring (one block wider on every side), from one below the floor to three
	 * above it. {@link #inside} counts the fence ring as the pen ({@code PenScan.holds}: wool popped by shearing lands on a fence post or in
	 * a fence corner, a crowded calf is pushed up onto the fence), so the box must reach it too (#87).
	 */
	public static AABB box(PenScanner.PenScan scan) {
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (Pos p : scan.floor().values()) {
			minX = Math.min(minX, p.x());
			minY = Math.min(minY, p.y());
			minZ = Math.min(minZ, p.z());
			maxX = Math.max(maxX, p.x());
			maxY = Math.max(maxY, p.y());
			maxZ = Math.max(maxZ, p.z());
		}
		if (minX == Integer.MAX_VALUE) return new AABB(0, 0, 0, 0, 0, 0);
		return new AABB(minX - 1, minY - 1, minZ - 1, maxX + 2, maxY + 3, maxZ + 2);
	}

	public static boolean inside(PenScanner.PenScan scan, Entity e) {
		return scan.holds(e.getBlockX(), e.getBlockY(), e.getBlockZ());
	}

	/** Live animals of the four kinds in the pen. */
	public static List<Animal> animals(ServerLevel level, PenScanner.PenScan scan) {
		if (!scan.fencedIn()) return List.of();
		List<Animal> out = new ArrayList<>();
		for (Animal a : level.getEntitiesOfClass(Animal.class, box(scan), a -> a.isAlive() && kindOf(a).isPresent() && inside(scan, a))) out.add(a);
		return out;
	}

	/** How many of each kind stand in the pen, babies included. */
	public static Map<AnimalKind, Integer> count(ServerLevel level, PenScanner.PenScan scan) {
		Map<AnimalKind, Integer> out = new EnumMap<>(AnimalKind.class);
		for (Animal a : animals(level, scan)) out.merge(kindOf(a).orElseThrow(), 1, Integer::sum);
		return out;
	}

	/** Items lying in the pen (drops of a cull, wool, eggs) that can be picked up. */
	public static List<ItemEntity> items(ServerLevel level, PenScanner.PenScan scan) {
		if (!scan.fencedIn()) return List.of();
		return level.getEntitiesOfClass(ItemEntity.class, box(scan), i -> i.isAlive() && !i.getItem().isEmpty() && inside(scan, i));
	}

	/** The column key of an entity's block (for tests and traces). */
	public static long column(Entity e) { return GroundWalk.column(e.getBlockX(), e.getBlockZ()); }
}
