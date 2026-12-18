package dev.villageheart.core.siege;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The chunks the threat code keeps loaded (#107): which owner (the siege, the raid ring) holds which chunk. There is one loading
 * ticket per chunk however many owners hold it, so an owner that lets go only frees the chunks no other owner still holds.
 * Keys are {@code ChunkPos.asLong}: x in the low 32 bits, z in the high.
 */
public final class ChunkHolds<O extends Enum<O>> {
	private final Map<O, Set<Long>> held;

	public ChunkHolds(Class<O> owners) { this.held = new EnumMap<>(owners); }

	public static long key(int cx, int cz) { return (cx & 0xffffffffL) | ((cz & 0xffffffffL) << 32); }

	public static int x(long key) { return (int) key; }

	public static int z(long key) { return (int) (key >>> 32); }

	/** @return true when no owner held the chunk before, so its ticket must be added */
	public boolean add(O owner, int cx, int cz) {
		long k = key(cx, cz);
		boolean fresh = !heldByAnyone(k);
		held.computeIfAbsent(owner, o -> new LinkedHashSet<>()).add(k);
		return fresh;
	}

	/** Drops every chunk of {@code owner}. @return the chunks nobody holds any more, whose tickets must go */
	public List<Long> release(O owner) {
		Set<Long> mine = held.remove(owner);
		List<Long> free = new ArrayList<>();
		if (mine == null) return free;
		for (long k : mine) if (!heldByAnyone(k)) free.add(k);
		return free;
	}

	/** Drops every owner. @return every chunk that was held */
	public List<Long> releaseAll() {
		List<Long> all = new ArrayList<>(all());
		held.clear();
		return all;
	}

	public Set<Long> held(O owner) { return Set.copyOf(held.getOrDefault(owner, Set.of())); }

	public Set<Long> all() {
		Set<Long> out = new LinkedHashSet<>();
		for (Set<Long> s : held.values()) out.addAll(s);
		return out;
	}

	public boolean isEmpty() { return held.isEmpty(); }

	private boolean heldByAnyone(long k) {
		for (Set<Long> s : held.values()) if (s.contains(k)) return true;
		return false;
	}
}
