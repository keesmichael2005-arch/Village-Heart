package dev.villageheart.gametest;

import static dev.villageheart.gametest.BuildingTestSupport.YARD;

import dev.villageheart.core.Rank;
import dev.villageheart.core.economy.PayResult;
import dev.villageheart.core.heart.Overview;
import dev.villageheart.core.history.HistoryRow;
import dev.villageheart.core.history.Series;
import dev.villageheart.core.history.VillageHistory;
import dev.villageheart.core.market.TripResult;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.gametest.HeartTestSupport.Sent;
import dev.villageheart.heart.net.HistoryPayload;
import dev.villageheart.heart.net.HistoryRequestPayload;
import dev.villageheart.people.PeopleBook;
import dev.villageheart.world.VillageClaims;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;

/** The village's history (#139) in the world: a real dawn writes a row, and only a player who may read the Heart gets it, when asked for. */
public class HistoryGameTests {
	private static MinecraftServer server(GameTestHelper h) { return h.getLevel().getServer(); }

	private static VillageHistory history(GameTestHelper h) { return VillageClaims.data(server(h)).history(); }

	private static HistoryRow last(GameTestHelper h) {
		List<HistoryRow> rows = history(h).rows();
		h.assertFalse(rows.isEmpty(), "the dawn wrote a row");
		return rows.get(rows.size() - 1);
	}

	private static void value(GameTestHelper h, HistoryRow r, Series s, int want) {
		h.assertValueEqual(want, r.value(s).orElse(-1), s.id());
	}

	private static List<HistoryPayload> historyTo(List<Sent> sent, ServerPlayer p) {
		return sent.stream().filter(s -> s.player().equals(p.getUUID()) && s.payload() instanceof HistoryPayload).map(s -> (HistoryPayload) s.payload()).toList();
	}

	private static void ask(ServerPlayer p) {
		HeartTestSupport.send(p, HistoryRequestPayload.CODEC, new HistoryRequestPayload(p.containerMenu.containerId));
	}

	/**
	 * Two dawns, two rows. The first holds the Village page's numbers; the second also counts what happened in between: one birth, one death and
	 * one caravan home. Both are read back from disk the same.
	 */
	@GameTest(environment = "villageheart-gametest:history_dawn", structure = YARD, skyAccess = true, maxTicks = 3000)
	public void eachDawnWritesOneRowWithTheVillagePagesNumbers(GameTestHelper h) {
		PayResult[] pay = new PayResult[1];
		Villager[] v = new Villager[3];
		long[] firstDay = new long[1];
		GameTestSequence seq = HeartTestSupport.seed(h).thenExecute(() -> {
			BlockPos spawn = BuildingTestSupport.inside(HeartTestSupport.FARMHOUSE, 2, 0, 1);
			v[0] = WageTestSupport.hire(h, JobType.FARMER, spawn);
			v[1] = HeartTestSupport.villager(h);
			v[2] = HeartTestSupport.villager(h);
			WageTestSupport.wagesOn();
			WageTestSupport.deposit(h, 20);
			h.assertTrue(history(h).isEmpty(), "no history before the first dawn");
		});
		seq = WageTestSupport.toDawn(h, seq, pay).thenExecute(() -> {
			h.assertValueEqual(1, history(h).rows().size(), "rows after one dawn");
			HistoryRow r = last(h);
			firstDay[0] = r.day();
			h.assertValueEqual(WageTestSupport.dayIndex(h), r.day(), "the number of the day that ended");
			Overview o = HeartTestSupport.snapshot(h, Rank.OWNER).overview();
			value(h, r, Series.POPULATION, o.population());
			value(h, r, Series.POPULATION, 3);
			value(h, r, Series.WORKERS, 1);
			value(h, r, Series.BABIES, 0);
			value(h, r, Series.FOOD_DAYS, o.foodDaysTenths());
			value(h, r, Series.TREASURY, 20 - pay[0].bill());
			value(h, r, Series.WAGES, pay[0].bill());
			h.assertTrue(pay[0].bill() > 0, "a wage was due");
			value(h, r, Series.DEATHS, -1);
			value(h, r, Series.CARAVAN, -1);

			long today = PeopleBook.day(server(h));
			PeopleBook.update(server(h), p -> p.born(new UUID(0x1390, 1), "Kid", List.of(v[0].getUUID(), v[1].getUUID()), today));
			var data = VillageClaims.data(server(h));
			data.setCaravan(data.caravan().withLastResult(Optional.of(new TripResult(1, 64, 12, List.of(), 0, false, true, List.of(), 3, 0, 0))));
			v[2].kill(h.getLevel());
		});
		WageTestSupport.toDawn(h, seq, pay).thenExecute(() -> {
			h.assertValueEqual(2, history(h).rows().size(), "rows after two dawns");
			HistoryRow r = last(h);
			h.assertValueEqual(firstDay[0] + 1, r.day(), "the next day");
			value(h, r, Series.POPULATION, HeartTestSupport.snapshot(h, Rank.OWNER).overview().population());
			value(h, r, Series.BIRTHS, 1);
			value(h, r, Series.DEATHS, 1);
			value(h, r, Series.CARAVAN, 15);
			h.assertTrue(r.marked() && !r.raid() && !r.siege(), "marked for the death alone");
			try {
				h.assertValueEqual(history(h), VillageTestSupport.reload(server(h)).history(), "the saved history");
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			WageTestSupport.done(h);
		});
	}

	/** Opening the Heart sends no history; asking does, to a Resident; a Visitor is refused. Breaking the village's Heart forgets it. */
	@GameTest(environment = "villageheart-gametest:history_request", structure = YARD, skyAccess = true, maxTicks = 900)
	public void theHistoryIsSentOnlyWhenAskedForAndAllowed(GameTestHelper h) {
		VillageHistory seeded = new VillageHistory(List.of(new HistoryRow(1, true, false, Map.of(Series.TREASURY, 5)),
				new HistoryRow(2, false, false, Map.of(Series.TREASURY, 0))), Optional.of(new VillageHistory.Marks(0, 0, -1, -1)));
		ServerPlayer[] p = new ServerPlayer[2];
		@SuppressWarnings("unchecked") List<Sent>[] sent = new List[1];
		HeartTestSupport.seed(h).thenExecute(() -> {
			VillageClaims.data(server(h)).setHistory(seeded);
			p[0] = HeartTestSupport.player(h, "res", Rank.RESIDENT);
			p[1] = HeartTestSupport.player(h, "vis", Rank.VISITOR);
			sent[0] = HeartTestSupport.recorder();
			HeartTestSupport.open(h, p[0]);
			HeartTestSupport.open(h, p[1]);
		}).thenIdle(30).thenExecute(() -> {
			h.assertTrue(historyTo(sent[0], p[0]).isEmpty(), "an open Heart alone sends no history");
			ask(p[0]);
			ask(p[1]);
			h.assertValueEqual(1, historyTo(sent[0], p[0]).size(), "one answer to the Resident");
			h.assertValueEqual(seeded.rows(), historyTo(sent[0], p[0]).get(0).rows(), "the rows");
			h.assertValueEqual(p[0].containerMenu.containerId, historyTo(sent[0], p[0]).get(0).containerId(), "for the open menu");
			h.assertTrue(historyTo(sent[0], p[1]).isEmpty(), "nothing for the Visitor");
			h.assertTrue(!HeartTestSupport.resultsTo(sent[0], p[1]).isEmpty(), "who is told so");
			p[0].closeContainer();
			p[1].closeContainer();
			h.assertTrue(VillageTestSupport.breakHeart(h, BuildingTestSupport.owner(), HeartTestSupport.heartPos(h)), "the owner breaks the Heart");
			h.assertTrue(history(h).isEmpty(), "a released village keeps no history");
			HeartTestSupport.done(h);
		});
	}
}
