package dev.villageheart.core.blueprint;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One player-made plan stored with the village: a sparse list of placed block states in sandbox-local coordinates
 * (x and z on the 32×32 grass, y = 0 on the grass). {@code base} is how many blocks above the clicked ground block the lowest
 * layer sits.
 *
 * <p>{@code kinds} says, per block state string, what the builder pays and when the block goes in. A state with no entry costs one
 * item of the block's own id in the main pass.
 *
 * <p>A class, not a record: a plan can hold tens of thousands of blocks, so the compiled {@link Blueprint} and the hash are cached.
 */
public final class PlayerPlan {
	public record PlacedBlock(int x, int y, int z, String state) {
		public PlacedBlock {
			Objects.requireNonNull(state, "state");
		}
	}

	/**
	 * @param item  the item id the builder uses for one such block
	 * @param pass  when it is placed: solids first, then things that hang or stand on them, then liquids
	 * @param units how many of the item one block costs (a double slab is two slabs)
	 */
	public record BlockKind(String item, PaletteEntry.Pass pass, int units) {
		public BlockKind {
			Objects.requireNonNull(item, "item");
			Objects.requireNonNull(pass, "pass");
			if (units < 1) throw new IllegalArgumentException("units must be >= 1: " + units);
		}
	}

	private final String id;
	private final String name;
	private final int base;
	private final int width;
	private final int height;
	private final int depth;
	private final int anchorX;
	private final int anchorZ;
	private final List<PlacedBlock> blocks;
	private final Map<String, BlockKind> kinds;
	private Blueprint blueprint;
	private MaterialList materials;
	private int hash;

	public PlayerPlan(String id, String name, int base, int width, int height, int depth, int anchorX, int anchorZ,
			List<PlacedBlock> blocks) {
		this(id, name, base, width, height, depth, anchorX, anchorZ, blocks, Map.of());
	}

	public PlayerPlan(String id, String name, int base, int width, int height, int depth, int anchorX, int anchorZ,
			List<PlacedBlock> blocks, Map<String, BlockKind> kinds) {
		this.id = Objects.requireNonNull(id, "id");
		this.name = Objects.requireNonNull(name, "name");
		this.base = base;
		this.width = width;
		this.height = height;
		this.depth = depth;
		this.anchorX = anchorX;
		this.anchorZ = anchorZ;
		this.blocks = List.copyOf(blocks);
		this.kinds = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(kinds));
	}

	public String id() { return id; }

	public String name() { return name; }

	public int base() { return base; }

	public int width() { return width; }

	public int height() { return height; }

	public int depth() { return depth; }

	public int anchorX() { return anchorX; }

	public int anchorZ() { return anchorZ; }

	public List<PlacedBlock> blocks() { return blocks; }

	public Map<String, BlockKind> kinds() { return kinds; }

	/** The plan as a blueprint, compiled once. */
	public synchronized Blueprint blueprint() {
		if (blueprint == null) blueprint = PlayerBlueprintCapture.compileBlueprint(this);
		return blueprint;
	}

	/** What the whole plan costs, counted once. */
	public synchronized MaterialList materials() {
		if (materials == null) materials = blueprint().materials();
		return materials;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (!(o instanceof PlayerPlan p)) return false;
		return base == p.base && width == p.width && height == p.height && depth == p.depth && anchorX == p.anchorX && anchorZ == p.anchorZ
				&& id.equals(p.id) && name.equals(p.name) && blocks.equals(p.blocks) && kinds.equals(p.kinds);
	}

	@Override
	public int hashCode() {
		if (hash == 0) hash = Objects.hash(id, name, base, width, height, depth, anchorX, anchorZ, blocks, kinds);
		return hash;
	}

	@Override
	public String toString() {
		return "PlayerPlan[" + id + " '" + name + "' " + width + "x" + height + "x" + depth + ", " + blocks.size() + " blocks]";
	}
}
