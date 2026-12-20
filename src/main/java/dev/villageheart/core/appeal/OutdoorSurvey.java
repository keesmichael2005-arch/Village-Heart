package dev.villageheart.core.appeal;

import dev.villageheart.core.Balance;
import dev.villageheart.core.walk.Ground;
import dev.villageheart.core.walk.RoadLinks;
import dev.villageheart.core.walk.WalkMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The dawn survey of the village's outdoors (#134) over the walk map, spread over ticks: each {@link #step} does one tick's share.
 * <ol>
 * <li>Cells: a few map pieces a step. Every walkable cell in the claim (a sphere around the Heart; water and caves left out) is ground, and
 * counts as lit with any block light; a road or path cell ({@link Ground#isRoad}) counts as lit at {@link Balance#APPEAL_LIT_LEVEL}. A flower
 * at a cell's feet, or a tree trunk beside it or up to {@link Balance#APPEAL_TREE_LOOK} blocks along a side of it, is noted.</li>
 * <li>Roads: the valid buildings joined by road to another ({@link RoadLinks.Count}), a few road cells a step.</li>
 * <li>Greenery: the noted flowers and trees within {@link Balance#APPEAL_GREENERY_REACH} blocks of a road or path cell, a few a step.</li>
 * </ol>
 * Pure: the world is seen through the walk map and a {@link View}. A piece that is not on the map (its chunk not loaded) is left out.
 */
public final class OutdoorSurvey {
	/** World reads at a block position. */
	public interface View {
		/** Block light (not sky light) at the cell's feet block. */
		int blockLight(int x, int y, int z);

		/** A flower at the cell's feet (counted once per plant). */
		boolean flower(int x, int y, int z);

		/** The lowest log of a tree (a log with leaves) stands here. */
		boolean treeBase(int x, int y, int z);
	}

	private enum Stage { CELLS, ROADS, GREENERY, DONE }

	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	private final WalkMap map;
	private final View view;
	private final int hx, hy, hz;
	private final long r2;
	private final int piecesPerStep, roadCellsPerStep, greeneryPerStep;
	private final List<long[]> pieces = new ArrayList<>();
	private final RoadLinks.Count links;
	private Stage stage = Stage.CELLS;
	private int nextPiece, nextGreen;
	private int road, litRoad, ground, litGround, greenery;
	/** Road cells by column (x, z packed), their feet heights. */
	private final Map<Long, List<Integer>> roadColumns = new HashMap<>();
	/** Flowers and tree trunks noted (packed cells), each once. */
	private final Set<Long> greenSeen = new HashSet<>();
	private final List<Long> green = new ArrayList<>();

	/** A survey with the {@link Balance} budgets. */
	public OutdoorSurvey(WalkMap map, int hx, int hy, int hz, int radius, List<int[]> buildings, View view) {
		this(map, hx, hy, hz, radius, buildings, view, Balance.APPEAL_SURVEY_PIECES_PER_TICK, Balance.APPEAL_SURVEY_ROAD_CELLS_PER_TICK,
				Balance.APPEAL_SURVEY_GREENERY_PER_TICK);
	}

	/**
	 * @param buildings the (x, y, z) of each valid building of the village
	 * @param radius    the claim radius around the Heart (hx, hy, hz)
	 */
	public OutdoorSurvey(WalkMap map, int hx, int hy, int hz, int radius, List<int[]> buildings, View view, int piecesPerStep,
			int roadCellsPerStep, int greeneryPerStep) {
		this.map = map;
		this.view = view;
		this.hx = hx;
		this.hy = hy;
		this.hz = hz;
		this.r2 = (long) radius * radius;
		this.piecesPerStep = Math.max(1, piecesPerStep);
		this.roadCellsPerStep = Math.max(1, roadCellsPerStep);
		this.greeneryPerStep = Math.max(1, greeneryPerStep);
		for (int cz = (hz - radius) >> 4; cz <= (hz + radius) >> 4; cz++) {
			for (int cx = (hx - radius) >> 4; cx <= (hx + radius) >> 4; cx++) pieces.add(new long[] {cx, cz});
		}
		this.links = new RoadLinks.Count(map, buildings, Balance.WALK_LINK_REACH, Balance.APPEAL_ROAD_MAX_CELLS);
	}

	/** Does one step's share. Returns true when the survey is done ({@link #result} is then final). */
	public boolean step() {
		switch (stage) {
			case CELLS -> {
				for (int n = 0; n < piecesPerStep && nextPiece < pieces.size(); n++) piece(pieces.get(nextPiece++));
				if (nextPiece >= pieces.size()) stage = Stage.ROADS;
			}
			case ROADS -> {
				if (links.step(roadCellsPerStep)) stage = Stage.GREENERY;
			}
			case GREENERY -> {
				for (int n = 0; n < greeneryPerStep && nextGreen < green.size(); n++) if (nearRoad(green.get(nextGreen++))) greenery++;
				if (nextGreen >= green.size()) stage = Stage.DONE;
			}
			case DONE -> {}
		}
		return stage == Stage.DONE;
	}

	public boolean done() { return stage == Stage.DONE; }

	/** What the survey found so far (final once {@link #done}). */
	public OutdoorFacts result() {
		return new OutdoorFacts(links.buildings(), links.linked(), road, litRoad, ground, litGround, greenery);
	}

	private void piece(long[] key) {
		int cx = (int) key[0], cz = (int) key[1];
		if (!map.has(cx, cz)) return;
		for (int z = cz << 4; z < (cz << 4) + 16; z++) for (int x = cx << 4; x < (cx << 4) + 16; x++) {
			long dx = x - hx, dz = z - hz;
			if (dx * dx + dz * dz > r2) continue;
			for (int y : map.cellsAt(x, z)) {
				long dy = y - hy;
				if (dx * dx + dy * dy + dz * dz > r2) continue;
				cell(x, y, z, map.kind(x, y, z));
			}
		}
	}

	private void cell(int x, int y, int z, Ground kind) {
		if (!kind.passable() || kind.dear()) return; // water and caves are no ground anyone looks at
		ground++;
		int light = view.blockLight(x, y, z);
		if (light > 0) litGround++;
		if (kind.isRoad()) {
			road++;
			if (light >= Balance.APPEAL_LIT_LEVEL) litRoad++;
			roadColumns.computeIfAbsent(column(x, z), k -> new ArrayList<>(2)).add(y);
		}
		if (view.flower(x, y, z)) note(x, y, z);
		// a trunk beside the cell, or a few blocks along each side: low leaves leave no cell right beside a trunk
		for (int[] s : SIDES) {
			for (int d = 1; d <= Balance.APPEAL_TREE_LOOK; d++) {
				int tx = x + s[0] * d, tz = z + s[1] * d;
				if (map.isCell(tx, y, tz)) continue; // open ground, no trunk
				if (greenSeen.contains(WalkMap.cell(tx, y, tz))) break;
				if (view.treeBase(tx, y, tz)) {
					note(tx, y, tz);
					break;
				}
			}
		}
	}

	private void note(int x, int y, int z) {
		long c = WalkMap.cell(x, y, z);
		if (greenSeen.add(c)) green.add(c);
	}

	private boolean nearRoad(long c) {
		int x = dev.villageheart.core.walk.Trail.unpackX(c), y = dev.villageheart.core.walk.Trail.unpackY(c), z = dev.villageheart.core.walk.Trail.unpackZ(c);
		int reach = Balance.APPEAL_GREENERY_REACH;
		for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
			List<Integer> ys = roadColumns.get(column(x + dx, z + dz));
			if (ys == null) continue;
			for (int ry : ys) if (Math.abs(ry - y) <= reach) return true;
		}
		return false;
	}

	private static long column(int x, int z) { return ((long) x << 32) | (z & 0xFFFFFFFFL); }
}
