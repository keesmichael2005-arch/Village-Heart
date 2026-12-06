package dev.villageheart.core.blueprint;

import dev.villageheart.core.Tier;
import dev.villageheart.core.heart.HeartLimits;
import dev.villageheart.core.room.CellKind;
import dev.villageheart.core.room.Dir;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/**
 * Turns a sandbox snapshot into a named plan, and a plan into a blueprint. The default grass floor is skipped, air and entities never
 * enter, replaced grass does.
 */
public final class PlayerBlueprintCapture {
	private PlayerBlueprintCapture() {}

	public static final String DEFAULT_GRASS = "minecraft:grass_block";
	public static final int SIZE = 32;
	public static final int HEIGHT = 50;
	public static final int MAX_PLANS = 100;
	public static final int MAX_NAME = 32;
	/** Every saved plan id starts with this; stock ids never do. */
	public static final String ID_PREFIX = "plan_";
	/** The first palette symbol. Above every character the text blueprints use, and a plan has no practical limit of states. */
	private static final char FIRST_SYMBOL = 0x100;

	public record Save(boolean ok, String message, List<PlayerPlan> plans, @Nullable PlayerPlan saved) {}

	/** A palette line of the packed form: a block state and what it costs ({@code kind} null: one item of the block's own id). */
	public record PaletteState(String state, @Nullable PlayerPlan.BlockKind kind) {}

	/** The compact form of a plan's blocks: x (5 bits), y (6), z (5), palette index (16) per cell. */
	public record Packed(List<PaletteState> palette, int[] cells) {}

	public static boolean isPlayerPlanId(String id) { return id.startsWith(ID_PREFIX); }

	public static boolean isAir(String state) {
		if (state == null || state.isBlank()) return true;
		String id = blockId(state);
		return id.equals("air") || id.equals("minecraft:air") || id.equals("minecraft:cave_air") || id.equals("minecraft:void_air");
	}

	public static String blockId(String state) {
		int i = state.indexOf('[');
		return i < 0 ? state : state.substring(0, i);
	}

	/** The value of a property in a state string, or null. */
	@Nullable
	public static String property(String state, String name) {
		int i = state.indexOf('[');
		if (i < 0) return null;
		for (String kv : state.substring(i + 1, state.length() - 1).split(",")) {
			int e = kv.indexOf('=');
			if (e > 0 && kv.substring(0, e).equals(name)) return kv.substring(e + 1);
		}
		return null;
	}

	/** Cells that belong in a plan, in input order: no air, and no grass block left on (or put back into) the floor. */
	public static List<PlayerPlan.PlacedBlock> capture(List<PlayerPlan.PlacedBlock> world) {
		List<PlayerPlan.PlacedBlock> out = new ArrayList<>();
		for (PlayerPlan.PlacedBlock c : world) {
			if (isAir(c.state())) continue;
			if (c.y() == 0 && blockId(c.state()).equals(DEFAULT_GRASS)) continue;
			out.add(c);
		}
		return List.copyOf(out);
	}

	public static PlayerPlan compile(String id, String name, List<PlayerPlan.PlacedBlock> captured) {
		return compile(id, name, captured, Map.of());
	}

	/** Shifts the captured cells to their own box. {@code kinds} may name more states than the cells use. */
	public static PlayerPlan compile(String id, String name, List<PlayerPlan.PlacedBlock> captured,
			Map<String, PlayerPlan.BlockKind> kinds) {
		if (captured.isEmpty()) throw new IllegalArgumentException("empty plan");
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (PlayerPlan.PlacedBlock c : captured) {
			minX = Math.min(minX, c.x());
			minY = Math.min(minY, c.y());
			minZ = Math.min(minZ, c.z());
			maxX = Math.max(maxX, c.x());
			maxY = Math.max(maxY, c.y());
			maxZ = Math.max(maxZ, c.z());
		}
		int width = maxX - minX + 1, height = maxY - minY + 1, depth = maxZ - minZ + 1;
		List<PlayerPlan.PlacedBlock> shifted = new ArrayList<>();
		Map<String, PlayerPlan.BlockKind> used = new LinkedHashMap<>();
		for (PlayerPlan.PlacedBlock c : captured) {
			shifted.add(new PlayerPlan.PlacedBlock(c.x() - minX, c.y() - minY, c.z() - minZ, c.state()));
			PlayerPlan.BlockKind k = kinds.get(c.state());
			if (k != null) used.put(c.state(), k);
		}
		return new PlayerPlan(id, name, minY, width, height, depth, width / 2, depth / 2, shifted, used);
	}

	public static Blueprint toBlueprint(PlayerPlan plan) { return plan.blueprint(); }

	private static long key(int x, int y, int z) { return ((long) x << 40) | ((long) y << 20) | z; }

	/** The compiled form (cached by {@link PlayerPlan#blueprint}). */
	static Blueprint compileBlueprint(PlayerPlan plan) {
		Map<Long, PlayerPlan.PlacedBlock> cells = new LinkedHashMap<>();
		for (PlayerPlan.PlacedBlock c : plan.blocks()) {
			if (c.x() < 0 || c.x() >= plan.width() || c.y() < 0 || c.y() >= plan.height() || c.z() < 0 || c.z() >= plan.depth()) continue;
			if (isAir(c.state())) continue;
			cells.put(key(c.x(), c.y(), c.z()), c);
		}
		Map<Character, PaletteEntry> palette = new LinkedHashMap<>();
		palette.put('.', PaletteEntry.any('.'));
		Map<String, Character> symbols = new LinkedHashMap<>();
		char[][][] grid = new char[plan.height()][plan.depth()][plan.width()];
		for (char[][] layer : grid) for (char[] row : layer) java.util.Arrays.fill(row, '.');
		for (PlayerPlan.PlacedBlock c : cells.values()) {
			Dir partOf = null;
			PlayerPlan.PlacedBlock other = null;
			boolean secondHalf = false;
			String half = property(c.state(), "half");
			String part = property(c.state(), "part");
			if ("upper".equals(half) || "lower".equals(half)) {
				secondHalf = "upper".equals(half);
				other = cells.get(key(c.x(), c.y() + (secondHalf ? -1 : 1), c.z()));
				if (!isHalf(other, c, "half", secondHalf ? "lower" : "upper")) continue; // half a door: nothing could place it
				if (secondHalf) partOf = Dir.DOWN;
			} else if (("head".equals(part) || "foot".equals(part)) && blockId(c.state()).endsWith("_bed")) {
				Dir facing = dir(property(c.state(), "facing"));
				if (facing == null) continue;
				secondHalf = "head".equals(part);
				// the head is one step from the foot in the direction the bed faces
				int sign = secondHalf ? -1 : 1;
				other = cells.get(key(c.x() + sign * facing.dx, c.y(), c.z() + sign * facing.dz));
				if (!isHalf(other, c, "part", secondHalf ? "foot" : "head")) continue;
				if (secondHalf) partOf = facing.opposite();
			}
			Character sym = symbols.get(c.state());
			if (sym == null) {
				sym = (char) (FIRST_SYMBOL + symbols.size());
				symbols.put(c.state(), sym);
				palette.put(sym, blockEntry(sym, c.state(), plan.kinds().get(c.state()), partOf));
			}
			grid[c.y()][c.z()][c.x()] = sym;
		}
		List<List<String>> layers = new ArrayList<>();
		for (char[][] layer : grid) {
			List<String> rows = new ArrayList<>();
			for (char[] row : layer) rows.add(new String(row));
			layers.add(rows);
		}
		return new Blueprint(plan.id(), plan.name(), Tier.VILLAGE, Blueprint.Kind.BUILDING, null, plan.base(), plan.anchorX(),
				plan.anchorZ(), Dir.NORTH, plan.width(), plan.height(), plan.depth(), palette, layers, PlacementMode.FOOTPRINT);
	}

	private static boolean isHalf(@Nullable PlayerPlan.PlacedBlock other, PlayerPlan.PlacedBlock self, String property, String value) {
		return other != null && blockId(other.state()).equals(blockId(self.state())) && value.equals(property(other.state(), property));
	}

	@Nullable
	private static Dir dir(@Nullable String facing) {
		if (facing == null) return null;
		for (Dir d : Dir.values()) if (d.name().toLowerCase(Locale.ROOT).equals(facing)) return d;
		return null;
	}

	private static PaletteEntry blockEntry(char sym, String state, @Nullable PlayerPlan.BlockKind kind, @Nullable Dir partOf) {
		String block = blockId(state);
		String item = kind != null ? kind.item() : block;
		PaletteEntry.Pass pass = kind != null ? kind.pass() : attached(block) ? PaletteEntry.Pass.ATTACHED
				: liquid(block) ? PaletteEntry.Pass.LAST : PaletteEntry.Pass.MAIN;
		CellKind cell = pass == PaletteEntry.Pass.MAIN ? CellKind.SOLID : CellKind.OPEN;
		Material material = partOf == null ? material(item) : null;
		return new PaletteEntry(sym, PaletteEntry.Kind.BLOCK, state, material, pass, partOf, cell, List.of(), !item.equals(block),
				kind != null ? kind.units() : 1);
	}

	/** The material of an item id, with the words used in "Needs 12 more oak planks". */
	public static Material material(String item) {
		String words = materialName(item);
		String plural = words.endsWith("s") || words.endsWith("glass") || words.endsWith("stone") || words.endsWith("dirt")
				|| words.endsWith("sand") || words.endsWith("wool") || words.endsWith("wood") || words.endsWith("concrete")
				|| words.endsWith("terracotta") ? words
				: words.endsWith("ch") || words.endsWith("sh") || words.endsWith("x") ? words + "es" : words + "s";
		return new Material(item, HeartLimits.cut(words, HeartLimits.MAX_NAME), HeartLimits.cut(plural, HeartLimits.MAX_NAME),
				item.endsWith("_bucket") ? "minecraft:bucket" : null);
	}

	private static boolean attached(String id) {
		return id.contains("torch") || id.contains("lantern") || id.endsWith("sign") || id.endsWith("ladder") || id.endsWith("button")
				|| id.endsWith("lever") || id.endsWith("rail") || id.endsWith("_carpet") || id.endsWith("_door") || id.endsWith("_bed");
	}

	private static boolean liquid(String id) {
		return id.equals("minecraft:water") || id.equals("minecraft:lava") || id.equals("minecraft:powder_snow");
	}

	/** The name as saved: no control or formatting characters, no outer spaces, at most {@link #MAX_NAME} chars. */
	public static String cleanName(@Nullable String raw) {
		if (raw == null) return "";
		StringBuilder s = new StringBuilder();
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c == '§' || Character.isISOControl(c)) continue;
			s.append(c);
		}
		return HeartLimits.cut(s.toString().strip(), MAX_NAME).strip();
	}

	public static Save save(List<PlayerPlan> have, String rawName, List<PlayerPlan.PlacedBlock> world) {
		return save(have, rawName, world, Map.of());
	}

	/** Saves under a name. A plan with the same name (ignoring case) is replaced and keeps its id. */
	public static Save save(List<PlayerPlan> have, String rawName, List<PlayerPlan.PlacedBlock> world,
			Map<String, PlayerPlan.BlockKind> kinds) {
		String name = cleanName(rawName);
		if (name.isEmpty()) return new Save(false, "Name the plan", have, null);
		List<PlayerPlan.PlacedBlock> kept = capture(world);
		if (kept.isEmpty()) return new Save(false, "Nothing to save: place some blocks", have, null);
		List<PlayerPlan> next = new ArrayList<>(have);
		int existing = -1;
		for (int i = 0; i < next.size(); i++) if (next.get(i).name().equalsIgnoreCase(name)) existing = i;
		if (existing < 0 && next.size() >= MAX_PLANS) return new Save(false, "The book is full (100 plans)", have, null);
		String id = existing >= 0 ? next.get(existing).id() : newId(next);
		PlayerPlan plan = compile(id, name, kept, kinds);
		if (plan.blueprint().placeCount() == 0) return new Save(false, "Nothing to save: place some blocks", have, null);
		if (existing >= 0) next.set(existing, plan);
		else next.add(plan);
		return new Save(true, "Saved " + name, List.copyOf(next), plan);
	}

	private static String newId(List<PlayerPlan> have) {
		String id;
		do {
			id = ID_PREFIX + UUID.randomUUID().toString().substring(0, 8);
		} while (byId(have, id).isPresent());
		return id;
	}

	public static List<PlayerPlan> delete(List<PlayerPlan> have, String id) {
		List<PlayerPlan> next = new ArrayList<>();
		for (PlayerPlan p : have) if (!p.id().equals(id)) next.add(p);
		return List.copyOf(next);
	}

	public static Optional<PlayerPlan> byId(List<PlayerPlan> have, String id) {
		for (PlayerPlan p : have) if (p.id().equals(id)) return Optional.of(p);
		return Optional.empty();
	}

	public static Optional<Blueprint> resolve(String id, List<PlayerPlan> have) {
		return byId(have, id).map(PlayerPlan::blueprint);
	}

	public static String materialName(String state) {
		String path = blockId(state);
		if (path.contains(":")) path = path.substring(path.indexOf(':') + 1);
		return path.replace('_', ' ').toLowerCase(Locale.ROOT);
	}

	// ---- the compact form (save file and network) ----

	public static Packed pack(PlayerPlan p) {
		Map<String, Integer> index = new LinkedHashMap<>();
		List<PaletteState> palette = new ArrayList<>();
		int[] cells = new int[p.blocks().size()];
		int n = 0;
		for (PlayerPlan.PlacedBlock c : p.blocks()) {
			if (c.x() < 0 || c.x() >= 32 || c.y() < 0 || c.y() >= 64 || c.z() < 0 || c.z() >= 32) continue;
			Integer i = index.get(c.state());
			if (i == null) {
				if (palette.size() > 0xFFFF) continue;
				i = palette.size();
				index.put(c.state(), i);
				palette.add(new PaletteState(c.state(), p.kinds().get(c.state())));
			}
			cells[n++] = (c.x() << 27) | (c.y() << 21) | (c.z() << 16) | i;
		}
		return new Packed(palette, n == cells.length ? cells : java.util.Arrays.copyOf(cells, n));
	}

	/** A plan from its compact form. A cell that names no palette line is dropped. */
	public static PlayerPlan unpack(String id, String name, int base, int width, int height, int depth, int anchorX, int anchorZ,
			Packed packed) {
		List<PlayerPlan.PlacedBlock> blocks = new ArrayList<>(packed.cells().length);
		Map<String, PlayerPlan.BlockKind> kinds = new LinkedHashMap<>();
		for (PaletteState s : packed.palette()) if (s.kind() != null) kinds.put(s.state(), s.kind());
		for (int cell : packed.cells()) {
			int i = cell & 0xFFFF;
			if (i >= packed.palette().size()) continue;
			blocks.add(new PlayerPlan.PlacedBlock(cell >>> 27, (cell >>> 21) & 63, (cell >>> 16) & 31, packed.palette().get(i).state()));
		}
		return new PlayerPlan(id, name, base, width, height, depth, anchorX, anchorZ, blocks, kinds);
	}

	/** A box that a plan may have: what the sandbox can hold. */
	public static boolean validBox(int width, int height, int depth) {
		return width >= 1 && width <= SIZE && height >= 1 && height <= HEIGHT && depth >= 1 && depth <= SIZE;
	}
}
