package dev.villageheart.world;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.villageheart.core.history.HistoryRow;
import dev.villageheart.core.history.Series;
import dev.villageheart.core.history.VillageHistory;
import dev.villageheart.core.siege.ThreatState;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The village's history (#139), the flat optional key {@code history} of the world claim (beside {@code growth} and {@code caravan}: the
 * village's own two groups are full). One column per series, by the series' id, each lined up with {@code days} at its newest end. So a
 * series added later has a short or missing column in an older save, which reads as "not recorded" and never as 0; an id this version does
 * not know is skipped; and a broken column loses only itself.
 */
public final class HistoryCodecs {
	private HistoryCodecs() {}

	private static final Logger LOG = LoggerFactory.getLogger("villageheart");
	/** In a column: the series was not recorded that day. */
	static final int NOT_RECORDED = -1;
	private static final int RAID = 1, SIEGE = 2;

	private static final Codec<List<Integer>> INTS = Codec.INT_STREAM.xmap(s -> s.boxed().toList(), l -> l.stream().mapToInt(Integer::intValue));
	private static final Codec<List<Long>> LONGS = Codec.LONG_STREAM.xmap(s -> s.boxed().toList(), l -> l.stream().mapToLong(Long::longValue));

	/** A column; an unreadable one reads as empty (one WARN), which is "not recorded" on every day. */
	private static final Codec<List<Integer>> COLUMN = new Codec<>() {
		@Override public <T> DataResult<Pair<List<Integer>, T>> decode(DynamicOps<T> ops, T input) {
			DataResult<Pair<List<Integer>, T>> r = INTS.decode(ops, input);
			if (r.result().isPresent()) return r;
			LOG.warn("Village save: unreadable history column dropped ({})", r.error().map(e -> e.message()).orElse("?"));
			return DataResult.success(Pair.of(List.of(), input));
		}

		@Override public <T> DataResult<T> encode(List<Integer> column, DynamicOps<T> ops, T prefix) { return INTS.encode(column, ops, prefix); }
	};

	private static final Codec<VillageHistory.Marks> MARKS = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("deaths").forGetter(VillageHistory.Marks::deaths),
			Codec.LONG.fieldOf("trip").forGetter(VillageHistory.Marks::trip),
			Codec.INT.optionalFieldOf("raid_day", ThreatState.NO_DAY).forGetter(VillageHistory.Marks::raidDay),
			Codec.INT.optionalFieldOf("siege_day", ThreatState.NO_DAY).forGetter(VillageHistory.Marks::siegeDay)
	).apply(i, VillageHistory.Marks::new));

	private record Raw(List<Long> days, List<Integer> flags, Map<String, List<Integer>> series, Optional<VillageHistory.Marks> marks) {}

	public static final Codec<VillageHistory> HISTORY = RecordCodecBuilder.<Raw>create(i -> i.group(
			LONGS.fieldOf("days").forGetter(Raw::days),
			COLUMN.optionalFieldOf("flags", List.of()).forGetter(Raw::flags),
			Codec.unboundedMap(Codec.STRING, COLUMN).optionalFieldOf("series", Map.of()).forGetter(Raw::series),
			MARKS.lenientOptionalFieldOf("marks").forGetter(Raw::marks)
	).apply(i, Raw::new)).xmap(HistoryCodecs::read, HistoryCodecs::write);

	private static VillageHistory read(Raw r) {
		int n = r.days().size();
		List<HistoryRow> rows = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			Map<Series, Integer> values = new EnumMap<>(Series.class);
			for (Series s : Series.values()) values.put(s, at(r.series().getOrDefault(s.id(), List.of()), i, n, NOT_RECORDED));
			int flags = at(r.flags(), i, n, 0);
			rows.add(new HistoryRow(r.days().get(i), (flags & RAID) != 0, (flags & SIEGE) != 0, values));
		}
		return new VillageHistory(rows, r.marks());
	}

	/** Row {@code i} of {@code n} in a column lined up with the days at its end; {@code none} where the column does not reach. */
	private static int at(List<Integer> column, int i, int n, int none) {
		int j = column.size() - n + i;
		return j >= 0 && j < column.size() ? column.get(j) : none;
	}

	private static Raw write(VillageHistory h) {
		List<Long> days = new ArrayList<>();
		List<Integer> flags = new ArrayList<>();
		for (HistoryRow r : h.rows()) {
			days.add(r.day());
			flags.add((r.raid() ? RAID : 0) | (r.siege() ? SIEGE : 0));
		}
		Map<String, List<Integer>> series = new TreeMap<>();
		for (Series s : Series.values()) {
			List<Integer> column = new ArrayList<>();
			for (HistoryRow r : h.rows()) column.add(r.value(s).orElse(NOT_RECORDED));
			if (column.stream().anyMatch(v -> v != NOT_RECORDED)) series.put(s.id(), column);
		}
		return new Raw(days, flags, series, h.marks());
	}
}
