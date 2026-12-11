package dev.villageheart.core.room;

import dev.villageheart.core.Balance;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.room.RoomProblem.Kind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An open job site (#61, DESIGN 3.2): a barn with big open doors, a fenced camp. Job buildings and Storage may be open; House and Barracks
 * stay rooms ({@link BuildingType#mayBeOpen()}).
 *
 * <p>A marked room behind a door that is fully enclosed is used as it is ({@link RoomScanner}), so every building that is valid today stays
 * valid. Otherwise the marker may sit on any wall, post or fence, and the site is read from the ground ({@link GroundWalk}) within
 * {@link Balance#OPEN_SITE_RADIUS} of the marker:
 * <ol>
 *   <li>The walk starts on all four sides of the marker's post and visits the ground a walker reaches.</li>
 *   <li>A gap between two walls or fences up to {@link Balance#OPEN_SITE_GAP} blocks wide (straight or diagonal) is treated as closed.</li>
 *   <li>The ground without a roof falls into yards split by walls, fences, roofs and those closed gaps. A yard that reaches the edge of the
 *   area, or is bigger than {@link Balance#OPEN_SITE_MAX_YARD} floor blocks, is outside: the yard beyond a barn's open doors is simply not
 *   part of the site.</li>
 *   <li>The site is the roofed ground plus the closed yards (and closed gaps) the walk reaches from the marker without crossing an outside
 *   yard. Nothing: "Needs walls, fences or a roof around it".</li>
 *   <li>Its air is filled as a room's is: under a roof up to the roof, in a yard up to {@link Balance#OPEN_SITE_HEADROOM} above the
 *   floor. Contents, floor area, volume and the room key are counted exactly as {@link RoomScanner} counts them.</li>
 * </ol>
 * Pure and stateless; the world is seen through a {@link BlockView}.
 */
public final class OpenSiteScanner {
	private OpenSiteScanner() {}

	/** The scan for a building of {@code type}: an open site when it may be open, else the room scanner's. */
	public static RoomScan scanFor(BuildingType type, BlockView view, Pos marker, Dir outward) {
		return type.mayBeOpen() ? scan(view, marker, outward) : RoomScanner.scanFromMarker(view, marker, outward);
	}

	public static RoomScan scan(BlockView raw, Pos marker, Dir outward) {
		RoomScan room = RoomScanner.scanFromMarker(raw, marker, outward);
		if (room.enclosed()) return room;
		for (RoomProblem p : room.problems()) if (p.kind() == Kind.NOT_LOADED) return room;
		BlockView view = GroundWalk.markerPassable(raw, marker);
		return new Site(view, marker, outward).read();
	}

	private static final class Site {
		final BlockView view;
		final Pos marker;
		final Dir outward;
		final int r = Balance.OPEN_SITE_RADIUS;
		/** column to the feet of the walk's first visit */
		final Map<Long, Pos> ground = new LinkedHashMap<>();
		final Set<Long> refused = new HashSet<>();
		final List<Pos> seeds = new ArrayList<>();
		/** Columns a step from which reached an unloaded area: an edge like the box's, and no verdict if the site touches one. */
		final Map<Long, Pos> unloadedNext = new HashMap<>();
		Pos notLoaded;

		Site(BlockView view, Pos marker, Dir outward) {
			this.view = view;
			this.marker = marker;
			this.outward = outward;
		}

		boolean inBox(long col) {
			int x = GroundWalk.columnX(col), z = GroundWalk.columnZ(col);
			return Math.abs(x - marker.x()) <= r && Math.abs(z - marker.z()) <= r;
		}

		boolean onEdge(long col) {
			int x = GroundWalk.columnX(col), z = GroundWalk.columnZ(col);
			return Math.abs(x - marker.x()) == r || Math.abs(z - marker.z()) == r || falls.contains(col);
		}

		/** Columns a walker falls off (a drop deeper than it climbs back): an edge of the area, like the box's. */
		final Set<Long> falls = new HashSet<>();

		/** Yards that are only open because they run into an unloaded area: maybe closed, maybe not. */
		final Set<Long> unknown = new HashSet<>();

		boolean roofed(long col) {
			Pos f = ground.get(col);
			return f != null && !view.openToSky(f.x(), f.y(), f.z());
		}

		Pos unloadedPos() { return unloadedNext.values().iterator().next(); }

		RoomScan failed(RoomProblem p) {
			return new RoomScan(marker, null, null, false, 0, 0, Map.of(), List.of(p), Set.of(), Set.of(), Long.MAX_VALUE);
		}

		RoomScan read() {
			walk();
			if (notLoaded != null) return failed(new RoomProblem(Kind.NOT_LOADED, notLoaded));
			Set<Long> gaps = closedGaps();
			Set<Long> outside = outsideYards(gaps);
			Set<Long> site = siteColumns(outside);
			// a yard that runs off into the open is outside whatever lies in the unloaded area; the site and a yard it would take may not
			// reach an unloaded area (no verdict this time, as for a room)
			for (Pos s : seeds) if (unknown.contains(GroundWalk.column(s.x(), s.z()))) return failed(new RoomProblem(Kind.NOT_LOADED, unloadedPos()));
			for (long c : site) {
				if (unloadedNext.containsKey(c)) return failed(new RoomProblem(Kind.NOT_LOADED, unloadedNext.get(c)));
				Pos f = ground.get(c);
				for (Dir d : GroundWalk.HORIZONTAL) {
					if (unknown.contains(GroundWalk.column(f.x() + d.dx, f.z() + d.dz))) return failed(new RoomProblem(Kind.NOT_LOADED, unloadedPos()));
				}
			}
			if (site.isEmpty()) return failed(new RoomProblem(Kind.NOT_ENCLOSED, marker));
			for (long c : site) {
				int x = GroundWalk.columnX(c), z = GroundWalk.columnZ(c);
				if (Math.abs(x - marker.x()) == r || Math.abs(z - marker.z()) == r) return failed(new RoomProblem(Kind.TOO_BIG, null));
			}
			return air(site);
		}

		/** 1. The ground a walker reaches from the four sides of the post. */
		void walk() {
			Pos post = marker.offset(outward.opposite());
			Dir[] sides = {outward.opposite(), outward, outward.clockwise(), outward.counterClockwise()};
			ArrayDeque<Pos> queue = new ArrayDeque<>();
			for (Dir side : sides) {
				for (int dy : new int[] {0, -1, 1}) {
					Pos p = post.offset(side);
					p = new Pos(p.x(), p.y() + dy, p.z());
					GroundWalk.Step s = GroundWalk.settle(view, p);
					if (s instanceof GroundWalk.Unloaded u) {
						notLoaded = u.at();
						return;
					}
					if (!(s instanceof GroundWalk.Feet f)) continue;
					long k = GroundWalk.column(f.at().x(), f.at().z());
					if (!inBox(k)) continue;
					seeds.add(f.at());
					if (ground.putIfAbsent(k, f.at()) == null) queue.add(f.at());
					break;
				}
			}
			while (!queue.isEmpty()) {
				Pos cur = queue.poll();
				for (Dir d : GroundWalk.HORIZONTAL) {
					long nk = GroundWalk.column(cur.x() + d.dx, cur.z() + d.dz);
					if (ground.containsKey(nk) || !inBox(nk)) continue;
					GroundWalk.Step s = GroundWalk.step(view, cur, d);
					if (s instanceof GroundWalk.Unloaded u) {
						unloadedNext.putIfAbsent(GroundWalk.column(cur.x(), cur.z()), u.at());
						continue;
					}
					if (s == GroundWalk.Stop.FALL) {
						falls.add(GroundWalk.column(cur.x(), cur.z()));
						continue;
					}
					if (s == GroundWalk.Stop.BLOCKED) {
						refused.add(nk);
						continue;
					}
					Pos at = ((GroundWalk.Feet) s).at();
					ground.put(nk, at);
					queue.add(at);
				}
			}
			refused.removeAll(ground.keySet());
		}

		/** 2. Walkable columns that sit in a gap of at most OPEN_SITE_GAP blocks between two refused columns, straight or diagonal. */
		Set<Long> closedGaps() {
			int[][] lines = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
			int g = Balance.OPEN_SITE_GAP;
			Set<Long> out = new HashSet<>();
			for (long c : ground.keySet()) {
				int x = GroundWalk.columnX(c), z = GroundWalk.columnZ(c);
				line:
				for (int[] l : lines) {
					for (int a = 1; a <= g; a++) {
						if (!refused.contains(GroundWalk.column(x - a * l[0], z - a * l[1]))) continue;
						for (int b = 1; a + b <= g + 1; b++) {
							if (refused.contains(GroundWalk.column(x + b * l[0], z + b * l[1]))) {
								out.add(c);
								break line;
							}
						}
					}
				}
			}
			return out;
		}

		/** 3. The unroofed yards (split by refused columns, roofs and closed gaps) that reach the edge or are too big. */
		Set<Long> outsideYards(Set<Long> gaps) {
			Set<Long> outside = new HashSet<>();
			Set<Long> seen = new HashSet<>();
			for (long start : ground.keySet()) {
				if (seen.contains(start) || gaps.contains(start) || roofed(start)) continue;
				List<Long> yard = new ArrayList<>();
				boolean open = false, unloaded = false;
				ArrayDeque<Long> queue = new ArrayDeque<>();
				queue.add(start);
				seen.add(start);
				while (!queue.isEmpty()) {
					long c = queue.poll();
					yard.add(c);
					if (onEdge(c)) open = true;
					if (unloadedNext.containsKey(c)) unloaded = true;
					Pos f = ground.get(c);
					for (Dir d : GroundWalk.HORIZONTAL) {
						long nk = GroundWalk.column(f.x() + d.dx, f.z() + d.dz);
						if (seen.contains(nk) || !ground.containsKey(nk) || gaps.contains(nk) || roofed(nk)) continue;
						GroundWalk.Step s = GroundWalk.step(view, f, d);
						if (!(s instanceof GroundWalk.Feet)) continue;
						seen.add(nk);
						queue.add(nk);
					}
				}
				if (open || yard.size() > Balance.OPEN_SITE_MAX_YARD) {
					outside.addAll(yard);
				} else if (unloaded) {
					outside.addAll(yard);
					unknown.addAll(yard);
				}
			}
			return outside;
		}

		/** 4. From the marker's sides over the ground that is not an outside yard. */
		Set<Long> siteColumns(Set<Long> outside) {
			Set<Long> site = new LinkedHashSet<>();
			ArrayDeque<Long> queue = new ArrayDeque<>();
			for (Pos s : seeds) {
				long k = GroundWalk.column(s.x(), s.z());
				if (!outside.contains(k) && site.add(k)) queue.add(k);
			}
			while (!queue.isEmpty()) {
				long c = queue.poll();
				Pos f = ground.get(c);
				for (Dir d : GroundWalk.HORIZONTAL) {
					long nk = GroundWalk.column(f.x() + d.dx, f.z() + d.dz);
					if (site.contains(nk) || outside.contains(nk) || !ground.containsKey(nk)) continue;
					GroundWalk.Step s = GroundWalk.step(view, f, d);
					if (!(s instanceof GroundWalk.Feet)) continue;
					site.add(nk);
					queue.add(nk);
				}
			}
			return site;
		}

		/** 5. The site's air, its contents and its floor, as a room's. */
		RoomScan air(Set<Long> site) {
			Map<Long, Integer> floorY = new HashMap<>();
			for (long c : site) floorY.put(c, ground.get(c).y());
			LongMap interior = new LongMap(256);
			LongMap shell = new LongMap(256);
			LongMap recorded = new LongMap(64);
			Map<String, List<Pos>> contents = new LinkedHashMap<>();
			ArrayDeque<Pos> queue = new ArrayDeque<>();
			Pos start = null;
			for (long c : site) {
				Pos f = ground.get(c);
				if (start == null) start = f;
				if (interior.putIfAbsent(f.pack(), 0)) {
					record(contents, recorded, f, view.cell(f));
					queue.add(f);
				}
			}
			for (Pos s : seeds) if (site.contains(GroundWalk.column(s.x(), s.z()))) { start = s; break; }
			while (!queue.isEmpty()) {
				Pos cur = queue.poll();
				for (Dir d : Dir.values()) {
					int nx = cur.x() + d.dx, ny = cur.y() + d.dy, nz = cur.z() + d.dz;
					long nk = Pos.pack(nx, ny, nz);
					if (interior.containsKey(nk) || shell.containsKey(nk)) continue;
					Cell cell = view.cell(nx, ny, nz);
					if (cell.kind() == CellKind.UNLOADED) return failed(new RoomProblem(Kind.NOT_LOADED, new Pos(nx, ny, nz)));
					Integer fy = floorY.get(GroundWalk.column(nx, nz));
					boolean ours = fy != null && (!view.openToSky(nx, ny, nz) || (ny >= fy && ny <= fy + Balance.OPEN_SITE_HEADROOM));
					if (cell.kind() == CellKind.SOLID) {
						shell.putIfAbsent(nk, 0);
						if (!cell.contents().isEmpty() || cell.partner() != null) record(contents, recorded, new Pos(nx, ny, nz), cell);
						continue;
					}
					if (!ours) continue;
					interior.putIfAbsent(nk, 0);
					if (!cell.contents().isEmpty() || cell.partner() != null) record(contents, recorded, new Pos(nx, ny, nz), cell);
					if (interior.size() > Balance.ROOM_MAX_AIR) return failed(new RoomProblem(Kind.TOO_BIG, null));
					queue.add(new Pos(nx, ny, nz));
				}
			}
			return new RoomScan(marker, null, start, true, interior.size(), floorArea(interior, shell), contents, List.of(),
					Set.of(interior.boxedKeys()), Set.of(shell.boxedKeys()), interior.minKey());
		}

		void record(Map<String, List<Pos>> contents, LongMap recorded, Pos at, Cell cell) {
			if (recorded.putIfAbsent(at.pack(), 0)) add(contents, at, cell);
			Dir partner = cell.partner();
			if (partner != null) {
				Pos other = at.offset(partner);
				if (recorded.putIfAbsent(other.pack(), 0)) add(contents, other, view.cell(other));
			}
		}

		static void add(Map<String, List<Pos>> contents, Pos at, Cell cell) {
			for (String key : cell.contents()) contents.computeIfAbsent(key, k -> new ArrayList<>()).add(at);
		}

		int floorArea(LongMap interior, LongMap shell) {
			LongMap columns = new LongMap(64);
			interior.forEachKey(k -> {
				Pos p = Pos.unpack(k);
				long below = Pos.pack(p.x(), p.y() - 1, p.z());
				if (interior.containsKey(below)) return;
				if (shell.containsKey(below) || view.cell(p.x(), p.y() - 1, p.z()).kind() != CellKind.OPEN) {
					columns.putIfAbsent(Pos.pack(p.x(), 0, p.z()), 0);
				}
			});
			return columns.size();
		}
	}
}
