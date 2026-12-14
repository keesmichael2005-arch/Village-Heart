package dev.villageheart.core.walk;

/**
 * What the walk map needs to know about one block, packed in a {@code long}: the top and bottom of its collision shape (in sixteenths of
 * a block), what kind of block it is for walking (water, a door, a fence gate, something to climb, leaves, danger) and what a villager
 * standing on it stands on (a built block, natural ground that a road can be made of, or plain natural ground), plus its block id. The
 * glue reads these from Minecraft's own block rules (collision shapes, block tags and types, fluids); tests make them up.
 */
public final class BlockInfo {
	private BlockInfo() {}

	/** Sixteenths in a block. */
	public static final int UNIT = 16;

	private static final int TOP_SHIFT = 0, TOP_MASK = 0x1F;
	private static final int BOTTOM_SHIFT = 5, BOTTOM_MASK = 0x1F;
	/** Water at the block (a source, flowing water, or a waterlogged block). */
	public static final long WATER = 1L << 10;
	/** Lava, fire, a cactus, magma, a campfire, a berry bush, powder snow, a cobweb: never walked into or stood on. */
	public static final long DANGER = 1L << 11;
	/** A door a villager opens (any door but an iron one): walked through, whatever its collision shape. */
	public static final long DOOR = 1L << 12;
	/** A fence gate (hired villagers open it): walked through, whatever its collision shape. */
	public static final long GATE = 1L << 13;
	/** A ladder, vine, scaffolding or anything else climbable: walked through and climbed. */
	public static final long CLIMB = 1L << 14;
	/** Leaves: in the way (a hedge, a low canopy) and never stood on. */
	public static final long LEAVES = 1L << 15;
	/** A collision shape too thin to stand on (a pane, iron bars, a closed iron door, an open trapdoor, a chain). Still in the way. */
	public static final long NARROW = 1L << 16;
	private static final int MATERIAL_SHIFT = 17;
	/** The block's chunk is not loaded: nothing is known. */
	public static final long UNKNOWN = 1L << 19;

	/** What a villager standing on the block stands on. Live only, stored in two bits. */
	public enum Material {
		/** Not natural terrain (or tagged {@code villageheart:preferred_path}): a road. */
		BUILT,
		/** Natural terrain a road is made of (gravel, sand, plain stone, dirt): a road where it differs from the ground around it. */
		ROADLIKE,
		/** Natural terrain that is never a road: grass, snow, podzol, mycelium, moss, farmland. */
		PLAIN
	}

	private static final Material[] MATERIALS = Material.values();

	/** Air: no collision, nothing special. */
	public static final long AIR = 0L;

	/**
	 * @param top    the top of the collision shape in sixteenths (0 when it has none; a fence or wall is 24), clamped to 0..31
	 * @param bottom the bottom of the collision shape in sixteenths, clamped to 0..16
	 * @param flags  any of {@link #WATER}, {@link #DANGER}, {@link #DOOR}, {@link #GATE}, {@link #CLIMB}, {@link #LEAVES}, {@link #NARROW}
	 * @param id     the block id (only compared with other ids)
	 */
	public static long of(int top, int bottom, long flags, Material material, int id) {
		int t = Math.max(0, Math.min(TOP_MASK, top));
		int b = Math.max(0, Math.min(UNIT, bottom));
		return ((long) t << TOP_SHIFT) | ((long) b << BOTTOM_SHIFT) | (flags & (WATER | DANGER | DOOR | GATE | CLIMB | LEAVES | NARROW | UNKNOWN))
				| ((long) material.ordinal() << MATERIAL_SHIFT) | ((long) id << 32);
	}

	/** A full solid block (stone, planks, cobble, grass block). */
	public static long solid(Material material, int id) { return of(UNIT, 0, 0, material, id); }

	/** The top of the collision shape in sixteenths, 0 when there is none. */
	public static int top(long b) { return (int) (b >>> TOP_SHIFT) & TOP_MASK; }

	/** The bottom of the collision shape in sixteenths. */
	public static int bottom(long b) { return (int) (b >>> BOTTOM_SHIFT) & BOTTOM_MASK; }

	public static Material material(long b) { return MATERIALS[Math.min(2, (int) (b >>> MATERIAL_SHIFT) & 3)]; }

	public static int id(long b) { return (int) (b >>> 32); }

	public static boolean has(long b, long flag) { return (b & flag) != 0; }

	/** The block equals another for walking (the same shape, kind and id): a change between the two never changes the map. */
	public static boolean sameForWalking(long a, long b) { return a == b; }

	/** Walked through whatever its shape: a door, a fence gate, something to climb. */
	static boolean passThrough(long b) { return (b & (DOOR | GATE | CLIMB)) != 0; }

	/** Something a villager can stand on top of: a collision shape that is wide enough and no taller than a block, not a way through. */
	static boolean support(long b) {
		int t = top(b);
		return t > 0 && t <= UNIT && (b & (NARROW | DOOR | GATE | CLIMB | LEAVES | DANGER | UNKNOWN)) == 0;
	}

	/** In the way of a villager's body from {@code bottom(b)} up (a collision shape that is not a way through, leaves or danger). */
	static boolean obstacle(long b) {
		if ((b & (LEAVES | DANGER)) != 0) return true;
		return top(b) > 0 && !passThrough(b);
	}
}
