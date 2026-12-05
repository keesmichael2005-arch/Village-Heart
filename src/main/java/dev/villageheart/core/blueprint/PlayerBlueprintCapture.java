package dev.villageheart.core.blueprint;

import dev.villageheart.core.Tier;
import dev.villageheart.core.room.CellKind;
import dev.villageheart.core.room.Dir;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns a sandbox snapshot into a named plan: default grass is skipped, air and entities never enter, replaced grass does.
 */
public final class PlayerBlueprintCapture {
	private PlayerBlueprintCapture() {}

	public static final String DEFAULT_GRASS = "minecraft:grass_block";
	public static final int SIZE = 32;
	public static final int HEIGHT = 50;
	public static final int MAX_PLANS = 100;
	public static final int MAX_NAME = 32;

	public record Save(boolean ok, String message, List<PlayerPlan> plans) {}

	public static boolean isAir(String state) {
		if (state == null || state.isBlank()) return true;
		String id = blockId(state);
		return id.equals("air") || id.equals("minecraft:air") || id.equals("minecraft:cave_air") || id.equals("minecraft:void_air");
	}

	public static String blockId(String state) {
		int i = state.indexOf('[');
		return i < 0 ? state : state.substring(0, i);
	}

	/** Cells that belong in a plan, in input order. */
	public static List<PlayerPlan.PlacedBlock> capture(List<PlayerPlan.PlacedBlock> world) {
		List<PlayerPlan.PlacedBlock> out = new ArrayList<>();
		for (PlayerPlan.PlacedBlock c : world) {
			if (isAir(c.state())) continue;
			if (c.y() == 0 && blockId(c.state()).equals(DEFAULT_GRASS) && !c.state().contains("[")) continue;
			if (c.y() == 0 && blockId(c.state()).equals(DEFAULT_GRASS)) continue;
			out.add(c);
		}
		return List.copyOf(out);
	}

	public static PlayerPlan compile(String id, String name, List<PlayerPlan.PlacedBlock> captured) {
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
		int base = minY;
		int width = maxX - minX + 1, height = maxY - minY + 1, depth = maxZ - minZ + 1;
		int ax = width / 2, az = depth / 2;
		List<PlayerPlan.PlacedBlock> shifted = new ArrayList<>();
		for (PlayerPlan.PlacedBlock c : captured) {
			shifted.add(new PlayerPlan.PlacedBlock(c.x() - minX, c.y() - minY, c.z() - minZ, c.state()));
		}
		return new PlayerPlan(id, name, base, width, height, depth, ax, az, shifted);
	}

	public static Blueprint toBlueprint(PlayerPlan plan) {
		Map<Character, PaletteEntry> palette = new LinkedHashMap<>();
		palette.put('.', PaletteEntry.any('.'));
		Map<String, Character> symbols = new LinkedHashMap<>();
		char next = 'A';
		List<List<String>> layers = new ArrayList<>();
		for (int y = 0; y < plan.height(); y++) {
			List<String> rows = new ArrayList<>();
			for (int z = 0; z < plan.depth(); z++) {
				char[] row = new char[plan.width()];
				java.util.Arrays.fill(row, '.');
				rows.add(new String(row));
			}
			layers.add(rows);
		}
		for (PlayerPlan.PlacedBlock c : plan.blocks()) {
			Character sym = symbols.get(c.state());
			if (sym == null) {
				if (next > 'Z' && next < 'a') next = 'a';
				if (next > 'z') throw new IllegalArgumentException("too many block kinds");
				sym = next;
				next++;
				if (next == '[') next = 'a';
				symbols.put(c.state(), sym);
				palette.put(sym, blockEntry(sym, c.state()));
			}
			String row = layers.get(c.y()).get(c.z());
			char[] chars = row.toCharArray();
			chars[c.x()] = sym;
			layers.get(c.y()).set(c.z(), new String(chars));
		}
		return new Blueprint(plan.id(), plan.name(), Tier.VILLAGE, Blueprint.Kind.BUILDING, null, plan.base(), plan.anchorX(),
				plan.anchorZ(), Dir.NORTH, plan.width(), plan.height(), plan.depth(), palette, layers, PlacementMode.FOOTPRINT);
	}

	private static PaletteEntry blockEntry(char sym, String state) {
		String id = blockId(state);
		String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		String words = path.replace('_', ' ');
		Material mat = new Material(id, words, words + "s", null);
		PaletteEntry.Pass pass = attached(id) ? PaletteEntry.Pass.ATTACHED : last(id) ? PaletteEntry.Pass.LAST : PaletteEntry.Pass.MAIN;
		CellKind cell = attached(id) || last(id) ? CellKind.OPEN : CellKind.SOLID;
		return new PaletteEntry(sym, PaletteEntry.Kind.BLOCK, state, mat, pass, null, cell, List.of(), false);
	}

	private static boolean attached(String id) {
		return id.contains("torch") || id.contains("lantern") || id.contains("sign") || id.endsWith("ladder")
				|| id.contains("button") || id.contains("lever") || id.contains("rail") || id.endsWith("_carpet");
	}

	private static boolean last(String id) {
		return id.equals("minecraft:water") || id.equals("minecraft:lava") || id.equals("minecraft:powder_snow");
	}

	public static String slug(String name, int n) {
		StringBuilder s = new StringBuilder();
		for (int i = 0; i < name.length(); i++) {
			char c = Character.toLowerCase(name.charAt(i));
			if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') s.append(c);
			else if (c == ' ' || c == '-') s.append('_');
		}
		String body = s.toString().replaceAll("_+", "_").replaceAll("^_|_$", "");
		if (body.isEmpty() || !Character.isLetter(body.charAt(0))) body = "plan";
		return body + "_" + n;
	}

	public static Save save(List<PlayerPlan> have, String rawName, List<PlayerPlan.PlacedBlock> world) {
		String name = rawName == null ? "" : rawName.strip();
		if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME);
		if (name.isBlank()) return new Save(false, "Name the plan", have);
		List<PlayerPlan.PlacedBlock> kept = capture(world);
		if (kept.isEmpty()) return new Save(false, "Nothing to save: place some blocks", have);
		List<PlayerPlan> next = new ArrayList<>(have);
		int existing = -1;
		for (int i = 0; i < next.size(); i++) if (next.get(i).name().equals(name)) existing = i;
		if (existing < 0 && next.size() >= MAX_PLANS) return new Save(false, "The book is full (100 plans)", have);
		String id = existing >= 0 ? next.get(existing).id() : uniqueId(next, name);
		PlayerPlan plan = compile(id, name, kept);
		if (existing >= 0) next.set(existing, plan);
		else next.add(plan);
		return new Save(true, "Saved " + name, List.copyOf(next));
	}

	private static String uniqueId(List<PlayerPlan> have, String name) {
		int n = have.size() + 1;
		String id;
		do {
			id = slug(name, n++);
		} while (used(have, id));
		if (!id.matches("[a-z][a-z0-9_]*")) id = "plan_" + have.size();
		return id;
	}

	private static boolean used(List<PlayerPlan> have, String id) {
		for (PlayerPlan p : have) if (p.id().equals(id)) return true;
		return false;
	}

	public static List<PlayerPlan> delete(List<PlayerPlan> have, String id) {
		List<PlayerPlan> next = new ArrayList<>();
		for (PlayerPlan p : have) if (!p.id().equals(id)) next.add(p);
		return List.copyOf(next);
	}

	public static java.util.Optional<PlayerPlan> byId(List<PlayerPlan> have, String id) {
		for (PlayerPlan p : have) if (p.id().equals(id)) return java.util.Optional.of(p);
		return java.util.Optional.empty();
	}

	public static java.util.Optional<Blueprint> resolve(String id, List<PlayerPlan> have) {
		return byId(have, id).map(PlayerBlueprintCapture::toBlueprint);
	}

	public static String materialName(String state) {
		String path = blockId(state);
		if (path.contains(":")) path = path.substring(path.indexOf(':') + 1);
		return path.replace('_', ' ').toLowerCase(Locale.ROOT);
	}

	/** A compact line the Blueprint item can carry so the client can draw the hologram. */
	public static String encode(PlayerPlan p) {
		StringBuilder s = new StringBuilder();
		s.append(p.id()).append('\t').append(p.name()).append('\t').append(p.base()).append('\t')
				.append(p.width()).append('\t').append(p.height()).append('\t').append(p.depth()).append('\t')
				.append(p.anchorX()).append('\t').append(p.anchorZ());
		for (PlayerPlan.PlacedBlock b : p.blocks()) {
			s.append('\n').append(b.x()).append(',').append(b.y()).append(',').append(b.z()).append(',').append(b.state());
		}
		return s.toString();
	}

	public static PlayerPlan decode(String raw) {
		String[] lines = raw.split("\n", -1);
		String[] h = lines[0].split("\t", -1);
		List<PlayerPlan.PlacedBlock> blocks = new ArrayList<>();
		for (int i = 1; i < lines.length; i++) {
			if (lines[i].isBlank()) continue;
			String[] p = lines[i].split(",", 4);
			blocks.add(new PlayerPlan.PlacedBlock(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), p[3]));
		}
		return new PlayerPlan(h[0], h[1], Integer.parseInt(h[2]), Integer.parseInt(h[3]), Integer.parseInt(h[4]), Integer.parseInt(h[5]),
				Integer.parseInt(h[6]), Integer.parseInt(h[7]), blocks);
	}

	public static PlayerPlan fromBlueprint(Blueprint bp) {
		List<PlayerPlan.PlacedBlock> blocks = new ArrayList<>();
		for (int y = 0; y < bp.height(); y++) for (int z = 0; z < bp.depth(); z++) for (int x = 0; x < bp.width(); x++) {
			PaletteEntry e = bp.entry(x, y, z);
			if (!e.isBlock()) continue;
			blocks.add(new PlayerPlan.PlacedBlock(x, y, z, e.state()));
		}
		return new PlayerPlan(bp.id(), bp.name(), bp.base(), bp.width(), bp.height(), bp.depth(), bp.anchorX(), bp.anchorZ(), blocks);
	}
}
