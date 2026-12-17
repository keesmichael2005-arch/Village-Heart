package dev.villageheart.worker.ranch;

import dev.villageheart.core.HeartLocation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * The fence gates of the valid pens (#61): the gates in a pen's fence, as its last survey found them. An animal never plans a path through
 * one, open or closed ({@code WalkNodeEvaluatorMixin}), so a pen's animals do not wander out while a worker holds the gate open, and an
 * open one still collides with them ({@code PenGateCollisionMixin}, #97), so a cull hit or a shove cannot carry one out. A player leading an
 * animal on a lead still can. Runtime only, rebuilt by the surveys after a restart. Server thread only.
 */
public final class PenGates {
	private PenGates() {}

	private static final Map<HeartLocation, Set<HeartLocation>> BY_PEN = new HashMap<>();
	private static final Set<HeartLocation> ALL = new HashSet<>();

	public static void set(HeartLocation pen, Set<HeartLocation> gates) {
		if (gates.isEmpty()) BY_PEN.remove(pen);
		else BY_PEN.put(pen, Set.copyOf(gates));
		rebuild();
	}

	public static void forget(HeartLocation pen) {
		if (BY_PEN.remove(pen) != null) rebuild();
	}

	public static void clear() {
		BY_PEN.clear();
		ALL.clear();
	}

	private static void rebuild() {
		ALL.clear();
		for (Set<HeartLocation> s : BY_PEN.values()) ALL.addAll(s);
	}

	public static boolean any() { return !ALL.isEmpty(); }

	public static boolean isPenGate(Level level, BlockPos pos) {
		if (ALL.isEmpty()) return false;
		return ALL.contains(new HeartLocation(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()));
	}
}
