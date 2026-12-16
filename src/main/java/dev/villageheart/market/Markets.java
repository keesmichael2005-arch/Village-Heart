package dev.villageheart.market;

import dev.villageheart.core.market.ChestLoad;
import dev.villageheart.core.market.ExportRules;
import dev.villageheart.core.market.MarketState;
import dev.villageheart.core.market.Reserves;
import dev.villageheart.core.time.DailyClock;
import dev.villageheart.stock.StackKey;
import dev.villageheart.world.VillageClaims;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The market's saved settings (M22, kept by the caravans #91): the reserves on the claim are the default export rules (days of food, and
 * the stock kept of every other item). The selling itself is the caravan's ({@link Caravans}). Server thread only.
 */
public final class Markets {
	private Markets() {}

	public static void clearRuntime() {
		MerchantJob.clearAll();
		Caravans.clearRuntime();
		CaravanTestSwitch.reset();
	}

	/** Day index of the overworld clock. */
	public static long today(ServerLevel level) { return DailyClock.dayIndex(level.getDayTime()); }

	public static MarketState state(MinecraftServer server) { return VillageClaims.data(server).market(); }

	public static void setReserves(MinecraftServer server, Reserves reserves) {
		VillageClaims.data(server).setMarket(state(server).withReserves(reserves));
		dev.villageheart.heart.HeartFacts.invalidate();
		dev.villageheart.heart.HeartMenu.markAllDirty(server);
	}

	/** What the next caravan would take of each item, by item id (the Stockpile tab's "for sale" figure). */
	public static Map<String, Long> forSale(MinecraftServer server, long demand) {
		List<ChestLoad<StackKey>> all = ExportRules.surplus(Caravans.stockGoods(server), Caravans.state(server).rules(), state(server).reserves(), demand,
				Caravans.values(server)::value, Integer.MAX_VALUE / 2);
		Map<String, Long> out = new HashMap<>();
		for (ChestLoad<StackKey> l : all) out.merge(l.id(), l.count(), Long::sum);
		return out;
	}
}
