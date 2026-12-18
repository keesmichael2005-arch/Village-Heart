package dev.villageheart.core.tavern;

import dev.villageheart.core.room.Pos;
import dev.villageheart.core.room.RoomContents;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The tables of a tavern (#116): a wooden fence with a pressure plate directly on top. Seats are out of scope: villagers stand round them. */
public final class TavernTables {
	private TavernTables() {}

	/** The fence of every table among a scan's contents, in the order the fences were found. */
	public static List<Pos> find(Map<String, List<Pos>> contents) {
		List<Pos> fences = contents.getOrDefault(RoomContents.WOODEN_FENCE, List.of());
		List<Pos> plates = contents.getOrDefault(RoomContents.PRESSURE_PLATE, List.of());
		if (fences.isEmpty() || plates.isEmpty()) return List.of();
		Set<Long> plateKeys = new HashSet<>();
		for (Pos p : plates) plateKeys.add(p.pack());
		List<Pos> out = new ArrayList<>();
		for (Pos f : fences) if (plateKeys.contains(f.above().pack())) out.add(f);
		return out;
	}
}
