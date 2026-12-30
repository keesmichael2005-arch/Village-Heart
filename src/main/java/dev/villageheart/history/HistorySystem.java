package dev.villageheart.history;

import dev.villageheart.core.VillageState;
import dev.villageheart.core.economy.PayResult;
import dev.villageheart.core.heart.HeartSnapshotBuilder;
import dev.villageheart.core.heart.VillageFacts;
import dev.villageheart.core.history.HistoryRules;
import dev.villageheart.economy.VillageDawn;
import dev.villageheart.heart.HeartFacts;
import dev.villageheart.mood.Moods;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.world.VillageSavedData;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;

/**
 * Writes one row of the village's history at each dawn (#139). The numbers are the Village page's own ({@link HeartFacts}), collected once.
 * No dawn, no row: the dawn does not come while the Heart's chunk is unloaded. Changes nothing in the game. Server thread only.
 */
public final class HistorySystem {
	public static final String ID = "villageheart:history";

	private HistorySystem() {}

	/** After the other dawn listeners, so the row holds the village as the day starts. */
	public static void register() { VillageDawn.register(ID, HistorySystem::onDawn); }

	static void onDawn(MinecraftServer server, VillageState before, long day, PayResult wages) {
		Optional<VillageFacts> collected = HeartFacts.collect(server);
		VillageState v = VillageClaims.current(server).orElse(null);
		if (collected.isEmpty() || v == null) return;
		VillageFacts f = collected.get();
		VillageSavedData data = VillageClaims.data(server);
		data.setHistory(HistoryRules.record(data.history(), new HistoryRules.Dawn(day, f.population(), v.workers().size(), f.babies(),
				HeartSnapshotBuilder.foodDaysTenths(f), v.treasury(), wages.bill(), v.people(), v.deaths().inClaimLogged(),
				data.caravan().lastResult(), v.threats().lastRaidEndDay(), v.threats().lastSiegeDay(), v.appeal().village(), Moods.average(server, v))));
	}
}
