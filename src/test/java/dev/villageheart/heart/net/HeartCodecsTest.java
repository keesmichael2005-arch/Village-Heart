package dev.villageheart.heart.net;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Rank;
import dev.villageheart.core.Tier;
import dev.villageheart.core.heart.ActivityKind;
import dev.villageheart.core.heart.AlertCode;
import dev.villageheart.core.heart.AlertLine;
import dev.villageheart.core.heart.BuildingRow;
import dev.villageheart.core.heart.DeathRow;
import dev.villageheart.core.heart.DetailKind;
import dev.villageheart.core.heart.GoalLine;
import dev.villageheart.core.heart.HeartLimits;
import dev.villageheart.core.heart.HeartSnapshot;
import dev.villageheart.core.heart.JobChoice;
import dev.villageheart.core.heart.MemberRow;
import dev.villageheart.core.heart.MoodView;
import dev.villageheart.core.heart.NeedsFlags;
import dev.villageheart.core.heart.Overview;
import dev.villageheart.core.heart.PeopleView;
import dev.villageheart.core.heart.PersonPage;
import dev.villageheart.core.heart.RowStatus;
import dev.villageheart.core.heart.Severity;
import dev.villageheart.core.heart.Stock;
import dev.villageheart.core.heart.StockLine;
import dev.villageheart.core.heart.TextLine;
import dev.villageheart.core.heart.VillagerRow;
import dev.villageheart.core.mood.MoodKind;
import dev.villageheart.core.mood.MoodReason;
import dev.villageheart.core.mood.VillageMood;
import dev.villageheart.core.stock.StorageAlert;
import dev.villageheart.heart.HeartOpenData;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

class HeartCodecsTest {
	private static <T> T roundTrip(StreamCodec<ByteBuf, T> codec, T value) {
		ByteBuf buf = Unpooled.buffer();
		codec.encode(buf, value);
		T back = codec.decode(buf);
		assertEquals(0, buf.readableBytes(), "everything written was read");
		return back;
	}

	private static int encodedSize(HeartSnapshot s) {
		ByteBuf buf = Unpooled.buffer();
		HeartCodecs.SNAPSHOT.encode(buf, s);
		return buf.readableBytes();
	}

	private static UUID id(int n) { return new UUID(7, n); }

	private static HeartSnapshot full() {
		TextLine t = new TextLine("gui.villageheart.heart.alert.x", "%s buildings need attention", List.of("2"));
		Overview o = new Overview("Owner", Tier.VILLAGE, Optional.of(Tier.TOWN),
				List.of(new GoalLine(new TextLine("g", "Goal"), 3, 5, false)), 9, 7, 2, 4, 2, 3, 33, 12, -1,
				List.of(new AlertLine(AlertCode.STORAGE_FULL, Severity.WARNING, t),
						new AlertLine(AlertCode.WORKPLACE_INVALID, Severity.DANGER, new TextLine("k", "f"))), 1,
				List.of(new DeathRow("Ada", "farmer", "minecraft:vindicator", 1, true)), 4L);
		List<VillagerRow> v = List.of(
				new VillagerRow(id(1), "Ada", "farmer", "villageheart:farmer", 2, 150, 300, NeedsFlags.of(true, false, true),
						ActivityKind.WORKING, true, false, true, true),
				new VillagerRow(id(2), "Bram", "", "minecraft:none", 0, 0, 0, NeedsFlags.UNKNOWN, ActivityKind.AWAY, false, true,
						false, false),
				new VillagerRow(id(3), "Cy", "lumberjack", "villageheart:lumberjack", 1, 150, 100, NeedsFlags.of(true, true, true),
						ActivityKind.WORKING, false, false, false, true, true));
		List<BuildingRow> b = List.of(new BuildingRow("house", -5, 64, 1_000_000, RowStatus.INVALID,
				List.of(new TextLine("a", "b"), new TextLine("c", "d")), 3, DetailKind.HOMES, 2, 0));
		Stock s = new Stock(List.of(new StockLine("minecraft:bread", 1L << 40, 5), new StockLine("minecraft:oak_log", 64, 0)), 4,
				(1L << 40) + 64, 5L << 40, 2, 1, 4, 30, 108, StorageAlert.FULL);
		return new HeartSnapshot(Rank.STEWARD, o, v, 3, List.of(new JobChoice("farmer", 0, false), new JobChoice("mason", 1, true)),
				b, 2, s, List.of(new MemberRow(id(1), "Olga", Rank.OWNER, true), new MemberRow(id(2), "Bea", Rank.STEWARD, false)), 3);
	}

	@Test void roundTripFullSnapshot() {
		HeartSnapshot s = full();
		assertEquals(s, roundTrip(HeartCodecs.SNAPSHOT, s));
	}

	/** #134: the appeal of the village and of each House, with every hint, and none at all. */
	@Test void appealRoundTrips() {
		HeartSnapshot f = full();
		var view = new dev.villageheart.core.heart.AppealView(56, 62, 50, 38, 51);
		Overview o = f.overview().withAppeal(view);
		assertEquals(view, roundTrip(HeartCodecs.OVERVIEW, o).appeal());
		assertEquals(o, roundTrip(HeartCodecs.OVERVIEW, o));
		assertEquals(dev.villageheart.core.heart.AppealView.NONE, roundTrip(HeartCodecs.OVERVIEW, f.overview()).appeal());
		List<Optional<dev.villageheart.core.heart.AppealRow>> rows = new ArrayList<>();
		rows.add(Optional.empty());
		rows.add(Optional.of(new dev.villageheart.core.heart.AppealRow(100, Optional.empty())));
		for (var part : dev.villageheart.core.appeal.AppealPart.values()) {
			rows.add(Optional.of(new dev.villageheart.core.heart.AppealRow(62, Optional.of(new dev.villageheart.core.appeal.AppealHint(part, 3, 14)))));
		}
		for (var appeal : rows) {
			BuildingRow row = new BuildingRow("house", 1, 2, 3, RowStatus.VALID, List.of(), 0, DetailKind.HOMES, 1, 0, appeal);
			assertEquals(appeal, roundTrip(HeartCodecs.BUILDING_ROW, row).appeal());
		}
	}

	/** #133: the village's mood, with every complaint, without one, and with nobody. */
	@Test void villageMoodRoundTrips() {
		Overview o = full().overview();
		assertEquals(VillageMood.NONE, roundTrip(HeartCodecs.OVERVIEW, o).mood());
		List<VillageMood> all = new ArrayList<>(List.of(new VillageMood(OptionalInt.of(0), Optional.empty()), new VillageMood(OptionalInt.of(100), Optional.empty())));
		for (MoodKind k : MoodKind.values()) all.add(new VillageMood(OptionalInt.of(62), Optional.of(new VillageMood.Complaint(k, 3))));
		for (VillageMood m : all) assertEquals(m, roundTrip(HeartCodecs.OVERVIEW, o.withMood(m)).mood());
	}

	/** #133: a villager's mood on its page: every reason with its names, both signs, and none for the remembered. */
	@Test void aVillagersMoodRoundTrips() {
		var page = new PersonPage(id(1), "Ada", "farmer", 2, PeopleView.PersonRow.WORKER, 9, 1, 2, 0, List.of(), List.of(), List.of(), List.of(), "", List.of());
		assertEquals(Optional.empty(), roundTrip(HeartCodecs.PERSON_PAGE, page).mood());
		List<MoodReason> reasons = new ArrayList<>();
		for (MoodKind k : MoodKind.values()) reasons.add(new MoodReason(k, k.ordinal() % 2 == 0 ? 15 : -30, k == MoodKind.FRIENDS ? List.of("Bram", "Til", "Os") : List.of("2")));
		MoodView mood = new MoodView(72, reasons, 1);
		assertEquals(reasons, mood.reasons(), "every kind at once is under the cap");
		assertEquals(Optional.of(mood), roundTrip(HeartCodecs.PERSON_PAGE, page.withMood(mood)).mood());
	}

	@Test void roundTripEmptyAndEveryEnum() {
		Overview o = new Overview("", Tier.TOWN, Optional.empty(), List.of(), 0, 0, 0, 0, 0, 0, -1, 0, -1, List.of(), 0);
		HeartSnapshot s = new HeartSnapshot(Rank.VISITOR, o, List.of(), 0, List.of(), List.of(), 0, Stock.EMPTY, List.of(), 0);
		assertEquals(s, roundTrip(HeartCodecs.SNAPSHOT, s));
		for (Rank r : Rank.values()) {
			HeartSnapshot x = new HeartSnapshot(r, o, List.of(), 0, List.of(), List.of(), 0, Stock.EMPTY, List.of(), 0);
			assertEquals(x, roundTrip(HeartCodecs.SNAPSHOT, x));
		}
		for (ActivityKind a : ActivityKind.values()) {
			VillagerRow row = new VillagerRow(id(1), "n", "", "x", 0, 0, 0, NeedsFlags.UNKNOWN, a, false, false, false, true);
			assertEquals(row, roundTrip(HeartCodecs.VILLAGER_ROW, row));
		}
		for (RowStatus st : RowStatus.values()) for (DetailKind d : DetailKind.values()) {
			BuildingRow row = new BuildingRow("house", 1, 2, 3, st, List.of(), 0, d, 1, 1);
			assertEquals(row, roundTrip(HeartCodecs.BUILDING_ROW, row));
		}
		for (StorageAlert a : StorageAlert.values()) {
			Stock st = new Stock(List.of(), 0, 0, 0, 0, 0, 0, 0, 0, a);
			assertEquals(st, roundTrip(HeartCodecs.STOCK, st));
		}
	}

	@Test void payloadsRoundTrip() {
		HeartSnapshotPayload snap = new HeartSnapshotPayload(5, full());
		assertEquals(snap, roundTrip(HeartSnapshotPayload.CODEC, snap));
		HeartActionResultPayload res = new HeartActionResultPayload(5, true, "message.villageheart.hire.hired", "Hired as %s.",
				List.of("Farmer"));
		assertEquals(res, roundTrip(HeartActionResultPayload.CODEC, res));
		AssignJobPayload a = new AssignJobPayload(300, id(4), "farmer", Optional.of(new BlockPos(-3, 70, 12)));
		assertEquals(a, roundTrip(AssignJobPayload.CODEC, a));
		AssignJobPayload a2 = new AssignJobPayload(0, id(4), "farmer", Optional.empty());
		assertEquals(a2, roundTrip(AssignJobPayload.CODEC, a2));
		FireWorkerPayload f = new FireWorkerPayload(2, id(9));
		assertEquals(f, roundTrip(FireWorkerPayload.CODEC, f));
		RecheckBuildingPayload r = new RecheckBuildingPayload(2, new BlockPos(1, 2, 3));
		assertEquals(r, roundTrip(RecheckBuildingPayload.CODEC, r));
		SetRankPayload sr = new SetRankPayload(7, id(5), 2);
		assertEquals(sr, roundTrip(SetRankPayload.CODEC, sr));
		SetRankPayload crafted = new SetRankPayload(7, id(5), 99);
		assertEquals(crafted, roundTrip(SetRankPayload.CODEC, crafted), "any int decodes; the server validates it");
		assertEquals(new SetRankPayload(0, id(5), -1), roundTrip(SetRankPayload.CODEC, new SetRankPayload(0, id(5), -1)));
		TransferOwnershipPayload to = new TransferOwnershipPayload(7, id(6), 1);
		assertEquals(to, roundTrip(TransferOwnershipPayload.CODEC, to));
		HeartOpenData d = new HeartOpenData(new BlockPos(4, 5, 6), full());
		assertEquals(d, roundTrip(HeartOpenData.STREAM_CODEC, d));
	}

	// ---- size ---------------------------------------------------------------------------------------------------------

	private static String s(int n) { return "€".repeat(n); }

	/** Every list at its cap, every string at its cap in 3-byte characters. */
	private static HeartSnapshot worstCase() {
		TextLine t = new TextLine(s(HeartLimits.MAX_KEY), s(HeartLimits.MAX_TEXT),
				List.of(s(HeartLimits.MAX_ARG), s(HeartLimits.MAX_ARG)));
		assertEquals(HeartLimits.MAX_TEXT, t.fallback().length(), "the test really fills the caps");
		List<AlertLine> alerts = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_ALERTS; i++) alerts.add(new AlertLine(AlertCode.NO_STORAGE, Severity.DANGER, t));
		alerts.set(0, new AlertLine(AlertCode.RAID, Severity.DANGER, t));
		List<GoalLine> goals = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_GOALS; i++) goals.add(new GoalLine(t, Integer.MAX_VALUE, Integer.MAX_VALUE, true));
		List<DeathRow> deaths = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_DEATH_ROWS; i++) {
			deaths.add(new DeathRow(s(HeartLimits.MAX_NAME), s(HeartLimits.MAX_NAME), s(HeartLimits.MAX_ID), Integer.MAX_VALUE, true));
		}
		Overview o = new Overview(s(HeartLimits.MAX_NAME), Tier.TOWN, Optional.of(Tier.TOWN), goals, Integer.MIN_VALUE,
				Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
				Integer.MIN_VALUE, Integer.MIN_VALUE, alerts, Integer.MIN_VALUE, deaths, Long.MAX_VALUE)
				.withAppeal(new dev.villageheart.core.heart.AppealView(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE))
				.withMood(new VillageMood(OptionalInt.of(Integer.MIN_VALUE), Optional.of(new VillageMood.Complaint(MoodKind.FAMILY_DIED, Integer.MIN_VALUE))));
		List<VillagerRow> v = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_VILLAGERS; i++) {
			v.add(new VillagerRow(UUID.randomUUID(), s(HeartLimits.MAX_NAME), s(HeartLimits.MAX_ID), s(HeartLimits.MAX_ID),
					Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, NeedsFlags.of(true, true, true), ActivityKind.OTHER,
					true, true, true, true, true));
		}
		List<JobChoice> jobs = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_JOB_CHOICES; i++) jobs.add(new JobChoice(s(HeartLimits.MAX_ID), Integer.MIN_VALUE, true));
		List<TextLine> reasons = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_REASONS; i++) reasons.add(t);
		List<BuildingRow> b = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_BUILDINGS; i++) {
			b.add(new BuildingRow(s(HeartLimits.MAX_ID), Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, RowStatus.INVALID,
					reasons, Integer.MIN_VALUE, DetailKind.CONTAINERS, Integer.MIN_VALUE, Integer.MIN_VALUE,
					Optional.of(new dev.villageheart.core.heart.AppealRow(Integer.MIN_VALUE, Optional.of(new dev.villageheart.core.appeal.AppealHint(
							dev.villageheart.core.appeal.AppealPart.WINDOWS, Integer.MIN_VALUE, Integer.MIN_VALUE))))));
		}
		List<StockLine> items = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_STOCK_KINDS; i++) items.add(new StockLine(s(HeartLimits.MAX_ID), Long.MIN_VALUE, Integer.MIN_VALUE));
		Stock st = new Stock(items, Integer.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
				Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, StorageAlert.FULL);
		List<MemberRow> members = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_MEMBERS; i++) members.add(new MemberRow(UUID.randomUUID(), s(HeartLimits.MAX_NAME), Rank.RESIDENT, true));
		TextLine bt = new TextLine("build.villageheart." + s(HeartLimits.MAX_KEY - 19), s(HeartLimits.MAX_TEXT),
				List.of(s(HeartLimits.MAX_BUILD_ARG), s(HeartLimits.MAX_BUILD_ARG)));
		assertEquals(HeartLimits.MAX_BUILD_ARG, bt.args().get(0).length(), "the build texts keep their long args");
		List<dev.villageheart.core.heart.BuildRow> builds = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_BUILDS; i++) {
			builds.add(new dev.villageheart.core.heart.BuildRow(s(HeartLimits.MAX_ID), Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
					dev.villageheart.core.blueprint.BuildStatus.NEEDS_MATERIALS, Integer.MIN_VALUE, Integer.MIN_VALUE, bt,
					java.util.Collections.nCopies(HeartLimits.MAX_BUILD_MISSING, bt), s(HeartLimits.MAX_NAME)));
		}
		return new HeartSnapshot(Rank.OWNER, o, v, Integer.MIN_VALUE, jobs, b, Integer.MIN_VALUE, st, members, Integer.MIN_VALUE, builds);
	}

	/** #132: the Population lists at their caps travel in their own payload, well under the S2C cap, and round-trip. */
	@Test void peopleViewWorstCaseIsSmallAndRoundTrips() {
		var view = worstPeople();
		io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
		HeartCodecs.PEOPLE_VIEW.encode(buf, view);
		assertTrue(buf.readableBytes() < 512 * 1024, "the lists are " + buf.readableBytes() + " bytes");
		assertEquals(view, roundTrip(HeartCodecs.PEOPLE_VIEW, view));
	}

	/** #132: the Population tab's lists at their caps. */
	private static dev.villageheart.core.heart.PeopleView worstPeople() {
		List<dev.villageheart.core.heart.PeopleView.MateRow> mates = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_MATES; i++) mates.add(new dev.villageheart.core.heart.PeopleView.MateRow(s(HeartLimits.MAX_NAME), Integer.MIN_VALUE));
		List<dev.villageheart.core.heart.PeopleView.PersonRow> rows = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_PEOPLE; i++) {
			rows.add(new dev.villageheart.core.heart.PeopleView.PersonRow(UUID.randomUUID(), s(HeartLimits.MAX_NAME), s(HeartLimits.MAX_ID),
					Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, mates, Integer.MIN_VALUE));
		}
		return new dev.villageheart.core.heart.PeopleView(rows, Integer.MAX_VALUE, rows.subList(0, HeartLimits.MAX_REMEMBERED));
	}

	/** #132: one villager's page at its caps round-trips and stays small. */
	@Test void personPageRoundTripsAndIsSmall() {
		var mates = worstPeople().living().get(0).mates();
		List<dev.villageheart.core.heart.PersonPage.LinkRow> links = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_FAMILY; i++) links.add(new dev.villageheart.core.heart.PersonPage.LinkRow(UUID.randomUUID(), s(HeartLimits.MAX_NAME), 1, -5, true));
		List<dev.villageheart.core.heart.PersonPage.StoryLine> story = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_STORY; i++) story.add(new dev.villageheart.core.heart.PersonPage.StoryLine(3, Integer.MAX_VALUE, List.of(s(HeartLimits.MAX_NAME), s(4))));
		List<dev.villageheart.core.heart.PersonPage.PlaceRow> places = new ArrayList<>();
		for (int i = 0; i < HeartLimits.MAX_PLACES; i++) places.add(new dev.villageheart.core.heart.PersonPage.PlaceRow(-1, 2, -3, s(HeartLimits.MAX_ID), 4, -10, mates));
		var page = new dev.villageheart.core.heart.PersonPage(UUID.randomUUID(), s(HeartLimits.MAX_NAME), s(HeartLimits.MAX_ID), 3, 3, 99, 1, 2, 0, links,
				links.subList(0, HeartLimits.MAX_LINKS), links.subList(0, HeartLimits.MAX_LINKS), story, s(HeartLimits.MAX_ID), places)
				.withMood(new MoodView(Integer.MIN_VALUE, java.util.Collections.nCopies(HeartLimits.MAX_MOOD_REASONS, new MoodReason(MoodKind.FRIENDS, Integer.MIN_VALUE,
						java.util.Collections.nCopies(HeartLimits.MAX_MOOD_ARGS, s(HeartLimits.MAX_NAME)))), Integer.MAX_VALUE));
		assertEquals(HeartLimits.MAX_MOOD_REASONS, page.mood().orElseThrow().reasons().size());
		assertEquals(page, roundTrip(HeartCodecs.PERSON_PAGE, page));
		io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
		HeartCodecs.PERSON_PAGE.encode(buf, page);
		assertTrue(buf.readableBytes() < 64 * 1024, "a page is " + buf.readableBytes() + " bytes");
	}

	/** T-L1-9. A death row round-trips, a too-long cause is cut, and a fourth row is refused on the wire. */
	@Test void deathRowsRoundTripAndAreBounded() {
		DeathRow row = new DeathRow("Ada", "farmer", "minecraft:vindicator", 1, true);
		DeathRow cut = new DeathRow("N".repeat(40), "J".repeat(40), "C".repeat(80), -2, false);
		assertEquals(HeartLimits.MAX_NAME, cut.name().length());
		assertEquals(HeartLimits.MAX_NAME, cut.jobId().length());
		assertEquals(HeartLimits.MAX_ID, cut.cause().length());
		assertEquals(0, cut.day());
		Overview o = new Overview("Owner", Tier.HAMLET, Optional.empty(), List.of(), 1, 1, 0, 0, 1, 1, 0, 0, 0, List.of(), 0,
				List.of(row, cut), 2L);
		assertEquals(o, roundTrip(HeartCodecs.OVERVIEW, o));
		List<DeathRow> four = List.of(row, row, row, row);
		Overview over = new Overview("Owner", Tier.HAMLET, Optional.empty(), List.of(), 0, 0, 0, 0, 0, 0, 0, 0, 0, List.of(), 0,
				four, 4L);
		assertThrows(EncoderException.class, () -> roundTrip(HeartCodecs.OVERVIEW, over));
	}

	@Test void worstCaseSize() {
		HeartSnapshot s = worstCase();
		int size = encodedSize(s);
		System.out.println("heart snapshot worst case: " + size + " bytes (" + size / 1024 + " KiB)");
		assertTrue(size < 512 * 1024, "worst case " + size + " bytes must stay under half the 1 MiB vanilla S2C cap");
		assertEquals(s, roundTrip(HeartCodecs.SNAPSHOT, s), "and it still decodes");
	}

	@Test void buildRowsRoundTripAndAreBounded() {
		TextLine status = new TextLine("build.villageheart.needs", "Needs %s more %s", List.of("12", "planks"));
		dev.villageheart.core.heart.BuildRow row = new dev.villageheart.core.heart.BuildRow("small_house", 10, 64, -3,
				dev.villageheart.core.blueprint.BuildStatus.NEEDS_MATERIALS, 86, 172, status, List.of(status), "Ada");
		assertEquals(row, roundTrip(HeartCodecs.BUILD_ROW, row));
		Overview o = new Overview("", Tier.TOWN, Optional.empty(), List.of(), 0, 0, 0, 0, 0, 0, -1, 0, -1, List.of(), 0);
		List<dev.villageheart.core.heart.BuildRow> many = new ArrayList<>();
		for (int i = 0; i <= HeartLimits.MAX_BUILDS; i++) many.add(row);
		HeartSnapshot tooMany = new HeartSnapshot(Rank.OWNER, o, List.of(), 0, List.of(), List.of(), 0, Stock.EMPTY, List.of(), 0, many);
		assertThrows(RuntimeException.class, () -> encodedSize(tooMany));
		HeartSnapshot ok = new HeartSnapshot(Rank.OWNER, o, List.of(), 0, List.of(), List.of(), 0, Stock.EMPTY, List.of(), 0, List.of(row));
		assertEquals(ok, roundTrip(HeartCodecs.SNAPSHOT, ok));
		assertEquals(List.of(row), roundTrip(HeartCodecs.SNAPSHOT, ok).builds());
	}

	// ---- limits -------------------------------------------------------------------------------------------------------

	@Test void clientStringsAreBounded() {
		ByteBuf buf = Unpooled.buffer();
		// A 33-char job id written by a hostile client, with the same wire layout as the real payload.
		net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(buf, 1);
		net.minecraft.core.UUIDUtil.STREAM_CODEC.encode(buf, id(1));
		net.minecraft.network.codec.ByteBufCodecs.stringUtf8(1000).encode(buf, "j".repeat(HeartLimits.MAX_JOB_ID + 1));
		net.minecraft.network.codec.ByteBufCodecs.BOOL.encode(buf, false);
		assertThrows(DecoderException.class, () -> AssignJobPayload.CODEC.decode(buf));

		ByteBuf ok = Unpooled.buffer();
		net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(ok, 1);
		net.minecraft.core.UUIDUtil.STREAM_CODEC.encode(ok, id(1));
		net.minecraft.network.codec.ByteBufCodecs.stringUtf8(1000).encode(ok, "j".repeat(HeartLimits.MAX_JOB_ID));
		net.minecraft.network.codec.ByteBufCodecs.BOOL.encode(ok, false);
		assertEquals(HeartLimits.MAX_JOB_ID, AssignJobPayload.CODEC.decode(ok).jobId().length());
	}

	@Test void listsAreBounded() {
		// 101 villager rows: too many to encode and, written by a hostile peer, too many to decode.
		VillagerRow row = new VillagerRow(id(1), "n", "", "x", 0, 0, 0, NeedsFlags.UNKNOWN, ActivityKind.IDLE, false, false, false,
				true);
		List<VillagerRow> many = new ArrayList<>();
		for (int i = 0; i <= HeartLimits.MAX_VILLAGERS; i++) many.add(row);
		Overview o = new Overview("", Tier.TOWN, Optional.empty(), List.of(), 0, 0, 0, 0, 0, 0, -1, 0, -1, List.of(), 0);
		HeartSnapshot tooMany = new HeartSnapshot(Rank.OWNER, o, many, 0, List.of(), List.of(), 0, Stock.EMPTY, List.of(), 0);
		assertThrows(RuntimeException.class, () -> encodedSize(tooMany));

		ByteBuf hostile = Unpooled.buffer();
		net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(hostile, Rank.OWNER.ordinal());
		HeartCodecs.OVERVIEW.encode(hostile, o);
		net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(hostile, 1_000_000); // villager count
		assertThrows(DecoderException.class, () -> HeartCodecs.SNAPSHOT.decode(hostile));
	}

	@Test void memberListIsBounded() {
		List<MemberRow> many = new ArrayList<>();
		for (int i = 0; i <= HeartLimits.MAX_MEMBERS; i++) many.add(new MemberRow(id(i), "n", Rank.VISITOR, false));
		Overview o = new Overview("", Tier.TOWN, Optional.empty(), List.of(), 0, 0, 0, 0, 0, 0, -1, 0, -1, List.of(), 0);
		HeartSnapshot tooMany = new HeartSnapshot(Rank.OWNER, o, List.of(), 0, List.of(), List.of(), 0, Stock.EMPTY, many, 0);
		assertThrows(RuntimeException.class, () -> encodedSize(tooMany));
		List<MemberRow> exactly = many.subList(0, HeartLimits.MAX_MEMBERS);
		HeartSnapshot ok = new HeartSnapshot(Rank.OWNER, o, List.of(), 0, List.of(), List.of(), 0, Stock.EMPTY, exactly, 1);
		assertEquals(ok, roundTrip(HeartCodecs.SNAPSHOT, ok));
	}

	private static List<dev.villageheart.core.history.HistoryRow> historyRows(int n, int value) {
		List<dev.villageheart.core.history.HistoryRow> rows = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			var values = new java.util.EnumMap<dev.villageheart.core.history.Series, Integer>(dev.villageheart.core.history.Series.class);
			for (var s : dev.villageheart.core.history.Series.values()) values.put(s, value);
			rows.add(new dev.villageheart.core.history.HistoryRow(1_000_000 + i, true, true, values));
		}
		return rows;
	}

	/** #139: "not recorded" and 0 stay apart on the wire. */
	@Test void historyRoundTrip() {
		var bare = new dev.villageheart.core.history.HistoryRow(3, false, true,
				java.util.Map.of(dev.villageheart.core.history.Series.DEATHS, 0, dev.villageheart.core.history.Series.FOOD_DAYS, Integer.MAX_VALUE));
		List<dev.villageheart.core.history.HistoryRow> rows = new ArrayList<>(historyRows(2, 41));
		rows.add(bare);
		HistoryPayload p = new HistoryPayload(7, rows);
		HistoryPayload back = roundTrip(HistoryPayload.CODEC, p);
		assertEquals(p, back);
		assertTrue(back.rows().get(2).value(dev.villageheart.core.history.Series.TREASURY).isEmpty());
		assertEquals(0, back.rows().get(2).value(dev.villageheart.core.history.Series.DEATHS).orElseThrow());
		assertEquals(new HistoryRequestPayload(7), roundTrip(HistoryRequestPayload.CODEC, new HistoryRequestPayload(7)));
	}

	@Test void historyIsBounded() {
		int days = dev.villageheart.core.Balance.HISTORY_DAYS;
		ByteBuf buf = Unpooled.buffer();
		HistoryPayload.CODEC.encode(buf, new HistoryPayload(1, historyRows(days, Integer.MAX_VALUE)));
		assertTrue(buf.readableBytes() < 16 * 1024, "the worst history is " + buf.readableBytes() + " bytes");
		assertThrows(EncoderException.class, () -> HistoryPayload.CODEC.encode(Unpooled.buffer(), new HistoryPayload(1, historyRows(days + 1, 1))));
	}

	@Test void badEnumOrdinalIsRejected() {
		ByteBuf buf = Unpooled.buffer();
		net.minecraft.network.codec.ByteBufCodecs.VAR_INT.encode(buf, 99);
		assertThrows(DecoderException.class, () -> HeartCodecs.SNAPSHOT.decode(buf));
	}

	@Test void textLineIsCutToTheWireCaps() {
		TextLine t = new TextLine("k".repeat(500), "f".repeat(500), List.of("a".repeat(500), "b", "c", "d"));
		assertEquals(HeartLimits.MAX_KEY, t.key().length());
		assertEquals(HeartLimits.MAX_TEXT, t.fallback().length());
		assertEquals(HeartLimits.MAX_TEXT_ARGS, t.args().size());
		assertEquals(HeartLimits.MAX_ARG, t.args().get(0).length());
		assertEquals(t, roundTrip(HeartCodecs.TEXT_LINE, t));
	}

	@Test void treasuryPayloadRoundTripsAndEveryIntDecodes() {
		TreasuryActionPayload dep = new TreasuryActionPayload(3, false, 0);
		assertEquals(dep, roundTrip(TreasuryActionPayload.CODEC, dep));
		assertEquals(new dev.villageheart.core.heart.HeartAction.Deposit(), dep.action());
		for (int amount : new int[] {1, 64, 0, -1, 65, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
			TreasuryActionPayload w = new TreasuryActionPayload(9, true, amount);
			assertEquals(w, roundTrip(TreasuryActionPayload.CODEC, w), "amount " + amount);
			assertEquals(new dev.villageheart.core.heart.HeartAction.Withdraw(amount), w.action());
		}
	}

	@Test void newEnumValuesEncodeInASnapshot() {
		Overview o = new Overview("O", Tier.HAMLET, Optional.empty(), List.of(), 1, 1, 0, 1, 1, 1, 10, 7, 3,
				List.of(new AlertLine(AlertCode.STRIKE, Severity.DANGER, new TextLine("k", "f")),
						new AlertLine(AlertCode.TREASURY_SHORT, Severity.WARNING, new TextLine("k", "f"))), 0);
		VillagerRow striker = new VillagerRow(id(1), "A", "farmer", "x", 1, 0, 20, NeedsFlags.of(true, true, false), ActivityKind.ON_STRIKE,
				false, false, false, true, false);
		HeartSnapshot s = new HeartSnapshot(Rank.OWNER, o, List.of(striker), 0, List.of(), List.of(), 0, Stock.EMPTY, List.of(), 0, List.of());
		HeartSnapshot back = roundTrip(HeartSnapshotPayload.CODEC, new HeartSnapshotPayload(1, s)).snapshot();
		assertEquals(s, back);
		assertEquals(3, back.overview().wageBill());
		assertEquals(ActivityKind.ON_STRIKE, back.villagers().get(0).activity());
	}
}
