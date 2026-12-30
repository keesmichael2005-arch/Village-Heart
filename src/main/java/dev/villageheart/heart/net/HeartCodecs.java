package dev.villageheart.heart.net;

import dev.villageheart.core.Rank;
import dev.villageheart.core.Tier;
import dev.villageheart.core.appeal.AppealHint;
import dev.villageheart.core.appeal.AppealPart;
import dev.villageheart.core.blueprint.BuildStatus;
import dev.villageheart.core.heart.ActivityKind;
import dev.villageheart.core.heart.BuildRow;
import dev.villageheart.core.heart.AlertCode;
import dev.villageheart.core.heart.AlertLine;
import dev.villageheart.core.heart.AppealRow;
import dev.villageheart.core.heart.AppealView;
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
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Wire codecs of the Heart screen snapshot. Hand written (the records have more fields than {@code StreamCodec.composite}
 * takes). Every string and list is bounded, so a hostile or broken peer cannot make us allocate without limit: decoding
 * something over a bound throws {@link DecoderException}. Items travel as id strings, so no registry access is needed.
 */
public final class HeartCodecs {
	private HeartCodecs() {}

	private static <T> StreamCodec<ByteBuf, T> codec(Function<ByteBuf, T> decode, BiConsumer<ByteBuf, T> encode) {
		return new StreamCodec<>() {
			@Override public T decode(ByteBuf buf) { return decode.apply(buf); }

			@Override public void encode(ByteBuf buf, T value) { encode.accept(buf, value); }
		};
	}

	private static <E extends Enum<E>> StreamCodec<ByteBuf, E> enumCodec(Class<E> type) {
		E[] values = type.getEnumConstants();
		return codec(buf -> {
			int i = ByteBufCodecs.VAR_INT.decode(buf);
			if (i < 0 || i >= values.length) throw new DecoderException("bad " + type.getSimpleName() + " ordinal " + i);
			return values[i];
		}, (buf, e) -> ByteBufCodecs.VAR_INT.encode(buf, e.ordinal()));
	}

	private static final StreamCodec<ByteBuf, Integer> INT = ByteBufCodecs.VAR_INT;
	private static final StreamCodec<ByteBuf, Long> LONG = ByteBufCodecs.VAR_LONG;
	private static final StreamCodec<ByteBuf, Boolean> BOOL = ByteBufCodecs.BOOL;
	public static final StreamCodec<ByteBuf, String> KEY = ByteBufCodecs.stringUtf8(HeartLimits.MAX_KEY);
	public static final StreamCodec<ByteBuf, String> ID = ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID);
	public static final StreamCodec<ByteBuf, String> NAME = ByteBufCodecs.stringUtf8(HeartLimits.MAX_NAME);
	public static final StreamCodec<ByteBuf, String> TEXT = ByteBufCodecs.stringUtf8(HeartLimits.MAX_TEXT);
	public static final StreamCodec<ByteBuf, String> ARG = ByteBufCodecs.stringUtf8(HeartLimits.MAX_ARG);
	/** The job id a client sends. */
	public static final StreamCodec<ByteBuf, String> JOB_ID = ByteBufCodecs.stringUtf8(HeartLimits.MAX_JOB_ID);
	public static final StreamCodec<ByteBuf, List<String>> ARGS = ARG.apply(ByteBufCodecs.list(HeartLimits.MAX_TEXT_ARGS));

	private static final StreamCodec<ByteBuf, Rank> RANK = enumCodec(Rank.class);
	private static final StreamCodec<ByteBuf, Tier> TIER = enumCodec(Tier.class);
	private static final StreamCodec<ByteBuf, Severity> SEVERITY = enumCodec(Severity.class);
	private static final StreamCodec<ByteBuf, AlertCode> ALERT_CODE = enumCodec(AlertCode.class);
	private static final StreamCodec<ByteBuf, ActivityKind> ACTIVITY = enumCodec(ActivityKind.class);
	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.GuardShiftView> SHIFT = enumCodec(dev.villageheart.core.heart.GuardShiftView.class);
	private static final StreamCodec<ByteBuf, dev.villageheart.core.guard.GuardRole> ROLE = enumCodec(dev.villageheart.core.guard.GuardRole.class);
	private static final StreamCodec<ByteBuf, RowStatus> ROW_STATUS = enumCodec(RowStatus.class);
	private static final StreamCodec<ByteBuf, DetailKind> DETAIL = enumCodec(DetailKind.class);
	private static final StreamCodec<ByteBuf, StorageAlert> STORAGE_ALERT = enumCodec(StorageAlert.class);

	public static final StreamCodec<ByteBuf, TextLine> TEXT_LINE = codec(
			buf -> new TextLine(KEY.decode(buf), TEXT.decode(buf), ARGS.decode(buf)),
			(buf, t) -> {
				KEY.encode(buf, t.key());
				TEXT.encode(buf, t.fallback());
				ARGS.encode(buf, t.args());
			});

	private static final StreamCodec<ByteBuf, List<String>> BUILD_ARGS = ByteBufCodecs.stringUtf8(HeartLimits.MAX_BUILD_ARG)
			.apply(ByteBufCodecs.list(HeartLimits.MAX_TEXT_ARGS));

	/** A text of the build system: args may be a position, so up to {@link HeartLimits#MAX_BUILD_ARG} characters (the key must say so). */
	public static final StreamCodec<ByteBuf, TextLine> BUILD_TEXT_LINE = codec(
			buf -> new TextLine(KEY.decode(buf), TEXT.decode(buf), BUILD_ARGS.decode(buf)),
			(buf, t) -> {
				KEY.encode(buf, t.key());
				TEXT.encode(buf, t.fallback());
				BUILD_ARGS.encode(buf, t.args());
			});

	private static final StreamCodec<ByteBuf, AlertLine> ALERT_LINE = codec(
			buf -> new AlertLine(ALERT_CODE.decode(buf), SEVERITY.decode(buf), TEXT_LINE.decode(buf)),
			(buf, a) -> {
				ALERT_CODE.encode(buf, a.code());
				SEVERITY.encode(buf, a.severity());
				TEXT_LINE.encode(buf, a.text());
			});

	private static final StreamCodec<ByteBuf, GoalLine> GOAL_LINE = codec(
			buf -> new GoalLine(TEXT_LINE.decode(buf), INT.decode(buf), INT.decode(buf), BOOL.decode(buf)),
			(buf, g) -> {
				TEXT_LINE.encode(buf, g.label());
				INT.encode(buf, g.have());
				INT.encode(buf, g.need());
				BOOL.encode(buf, g.met());
			});

	private static final StreamCodec<ByteBuf, List<GoalLine>> GOALS = GOAL_LINE.apply(ByteBufCodecs.list(HeartLimits.MAX_GOALS));
	private static final StreamCodec<ByteBuf, List<AlertLine>> ALERTS = ALERT_LINE.apply(ByteBufCodecs.list(HeartLimits.MAX_ALERTS));
	private static final StreamCodec<ByteBuf, Optional<Tier>> NEXT_TIER = ByteBufCodecs.optional(TIER);
	private static final StreamCodec<ByteBuf, DeathRow> DEATH_ROW = codec(
			buf -> new DeathRow(NAME.decode(buf), NAME.decode(buf), ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID).decode(buf),
					INT.decode(buf), BOOL.decode(buf)),
			(buf, d) -> {
				NAME.encode(buf, d.name());
				NAME.encode(buf, d.jobId());
				ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID).encode(buf, d.cause());
				INT.encode(buf, d.day());
				BOOL.encode(buf, d.duringRaid());
			});
	private static final StreamCodec<ByteBuf, List<DeathRow>> DEATHS = DEATH_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_DEATH_ROWS));

	/** The village's appeal (#134). */
	private static final StreamCodec<ByteBuf, AppealView> APPEAL_VIEW = codec(
			buf -> new AppealView(INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf)),
			(buf, a) -> {
				INT.encode(buf, a.village());
				INT.encode(buf, a.houses());
				INT.encode(buf, a.roads());
				INT.encode(buf, a.light());
				INT.encode(buf, a.greenery());
			});

	private static final StreamCodec<ByteBuf, MoodKind> MOOD_KIND = enumCodec(MoodKind.class);
	private static final StreamCodec<ByteBuf, Optional<VillageMood.Complaint>> COMPLAINT = ByteBufCodecs.optional(codec(
			buf -> new VillageMood.Complaint(MOOD_KIND.decode(buf), INT.decode(buf)),
			(buf, c) -> {
				MOOD_KIND.encode(buf, c.kind());
				INT.encode(buf, c.villagers());
			}));
	/** The village's mood (#133). */
	private static final StreamCodec<ByteBuf, VillageMood> VILLAGE_MOOD = codec(
			buf -> new VillageMood(BOOL.decode(buf) ? OptionalInt.of(INT.decode(buf)) : OptionalInt.empty(), COMPLAINT.decode(buf)),
			(buf, m) -> {
				BOOL.encode(buf, m.average().isPresent());
				m.average().ifPresent(v -> INT.encode(buf, v));
				COMPLAINT.encode(buf, m.complaint());
			});

	public static final StreamCodec<ByteBuf, Overview> OVERVIEW = codec(
			buf -> new Overview(NAME.decode(buf), TIER.decode(buf), NEXT_TIER.decode(buf), GOALS.decode(buf), INT.decode(buf),
					INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf),
					INT.decode(buf), INT.decode(buf), ALERTS.decode(buf), INT.decode(buf), DEATHS.decode(buf), LONG.decode(buf),
					APPEAL_VIEW.decode(buf), VILLAGE_MOOD.decode(buf)),
			(buf, o) -> {
				NAME.encode(buf, o.ownerName());
				TIER.encode(buf, o.tier());
				NEXT_TIER.encode(buf, o.nextTier());
				GOALS.encode(buf, o.goals());
				INT.encode(buf, o.population());
				INT.encode(buf, o.adults());
				INT.encode(buf, o.babies());
				INT.encode(buf, o.beds());
				INT.encode(buf, o.workers());
				INT.encode(buf, o.workerSlots());
				INT.encode(buf, o.foodDaysTenths());
				INT.encode(buf, o.treasury());
				INT.encode(buf, o.wageBill());
				ALERTS.encode(buf, o.alerts());
				INT.encode(buf, o.moreAlerts());
				DEATHS.encode(buf, o.recentDeaths());
				LONG.encode(buf, o.deathsLogged());
				APPEAL_VIEW.encode(buf, o.appeal());
				VILLAGE_MOOD.encode(buf, o.mood());
			});

	private static final StreamCodec<ByteBuf, NeedsFlags> NEEDS = codec(
			buf -> new NeedsFlags(BOOL.decode(buf), BOOL.decode(buf), BOOL.decode(buf), BOOL.decode(buf)),
			(buf, n) -> {
				BOOL.encode(buf, n.known());
				BOOL.encode(buf, n.fed());
				BOOL.encode(buf, n.housed());
				BOOL.encode(buf, n.paid());
			});

	public static final StreamCodec<ByteBuf, VillagerRow> VILLAGER_ROW = codec(
			buf -> new VillagerRow(UUIDUtil.STREAM_CODEC.decode(buf), NAME.decode(buf), ID.decode(buf), ID.decode(buf),
					INT.decode(buf), INT.decode(buf), INT.decode(buf), NEEDS.decode(buf), ACTIVITY.decode(buf), BOOL.decode(buf),
					BOOL.decode(buf), BOOL.decode(buf), BOOL.decode(buf), BOOL.decode(buf), SHIFT.decode(buf), ROLE.decode(buf)),
			(buf, v) -> {
				UUIDUtil.STREAM_CODEC.encode(buf, v.id());
				NAME.encode(buf, v.name());
				ID.encode(buf, v.jobId());
				ID.encode(buf, v.vanillaProfession());
				INT.encode(buf, v.level());
				INT.encode(buf, v.xp());
				INT.encode(buf, v.xpForNext());
				NEEDS.encode(buf, v.needs());
				ACTIVITY.encode(buf, v.activity());
				BOOL.encode(buf, v.workplaceInvalid());
				BOOL.encode(buf, v.nitwit());
				BOOL.encode(buf, v.hasTraded());
				BOOL.encode(buf, v.loaded());
				BOOL.encode(buf, v.levelCapped());
				SHIFT.encode(buf, v.shift());
				ROLE.encode(buf, v.role());
			});

	private static final StreamCodec<ByteBuf, JobChoice> JOB_CHOICE = codec(
			buf -> new JobChoice(ID.decode(buf), INT.decode(buf), BOOL.decode(buf)),
			(buf, j) -> {
				ID.encode(buf, j.jobId());
				INT.encode(buf, j.freeSlots());
				BOOL.encode(buf, j.tierLocked());
			});

	private static final StreamCodec<ByteBuf, List<TextLine>> REASONS = TEXT_LINE.apply(ByteBufCodecs.list(HeartLimits.MAX_REASONS));

	private static final StreamCodec<ByteBuf, AppealPart> APPEAL_PART = enumCodec(AppealPart.class);
	private static final StreamCodec<ByteBuf, AppealHint> APPEAL_HINT = codec(
			buf -> new AppealHint(APPEAL_PART.decode(buf), INT.decode(buf), INT.decode(buf)),
			(buf, h) -> {
				APPEAL_PART.encode(buf, h.part());
				INT.encode(buf, h.have());
				INT.encode(buf, h.need());
			});
	private static final StreamCodec<ByteBuf, Optional<AppealHint>> APPEAL_HINTS = ByteBufCodecs.optional(APPEAL_HINT);
	/** A House's appeal (#134), or none. */
	private static final StreamCodec<ByteBuf, Optional<AppealRow>> APPEAL_ROW = ByteBufCodecs.optional(codec(
			buf -> new AppealRow(INT.decode(buf), APPEAL_HINTS.decode(buf)),
			(buf, a) -> {
				INT.encode(buf, a.score());
				APPEAL_HINTS.encode(buf, a.hint());
			}));

	public static final StreamCodec<ByteBuf, BuildingRow> BUILDING_ROW = codec(
			buf -> new BuildingRow(ID.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), ROW_STATUS.decode(buf),
					REASONS.decode(buf), INT.decode(buf), DETAIL.decode(buf), INT.decode(buf), INT.decode(buf), APPEAL_ROW.decode(buf)),
			(buf, b) -> {
				ID.encode(buf, b.typeId());
				INT.encode(buf, b.x());
				INT.encode(buf, b.y());
				INT.encode(buf, b.z());
				ROW_STATUS.encode(buf, b.status());
				REASONS.encode(buf, b.reasons());
				INT.encode(buf, b.moreReasons());
				DETAIL.encode(buf, b.detail());
				INT.encode(buf, b.detailCount());
				INT.encode(buf, b.workersHere());
				APPEAL_ROW.encode(buf, b.appeal());
			});

	private static final StreamCodec<ByteBuf, BuildStatus> BUILD_STATUS = enumCodec(BuildStatus.class);

	public static final StreamCodec<ByteBuf, BuildRow> BUILD_ROW = codec(
			buf -> new BuildRow(ID.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), BUILD_STATUS.decode(buf), INT.decode(buf),
					INT.decode(buf), BUILD_TEXT_LINE.decode(buf), BUILD_TEXT_LINE.apply(ByteBufCodecs.list(HeartLimits.MAX_BUILD_MISSING)).decode(buf), NAME.decode(buf)),
			(buf, b) -> {
				ID.encode(buf, b.blueprintId());
				INT.encode(buf, b.x());
				INT.encode(buf, b.y());
				INT.encode(buf, b.z());
				BUILD_STATUS.encode(buf, b.state());
				INT.encode(buf, b.placed());
				INT.encode(buf, b.total());
				BUILD_TEXT_LINE.encode(buf, b.status());
				BUILD_TEXT_LINE.apply(ByteBufCodecs.list(HeartLimits.MAX_BUILD_MISSING)).encode(buf, b.missing());
				NAME.encode(buf, b.builderName());
			});

	private static final StreamCodec<ByteBuf, List<BuildRow>> BUILDS = BUILD_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_BUILDS));

	private static final StreamCodec<ByteBuf, StockLine> STOCK_LINE = codec(
			buf -> new StockLine(ID.decode(buf), LONG.decode(buf), INT.decode(buf), LONG.decode(buf)),
			(buf, s) -> {
				ID.encode(buf, s.itemId());
				LONG.encode(buf, s.count());
				INT.encode(buf, s.nutritionEach());
				LONG.encode(buf, s.forSale());
			});

	private static final StreamCodec<ByteBuf, List<StockLine>> STOCK_LINES = STOCK_LINE.apply(ByteBufCodecs.list(HeartLimits.MAX_STOCK_KINDS));

	public static final StreamCodec<ByteBuf, Stock> STOCK = codec(
			buf -> new Stock(STOCK_LINES.decode(buf), INT.decode(buf), LONG.decode(buf), LONG.decode(buf), INT.decode(buf),
					INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), STORAGE_ALERT.decode(buf),
					decodeReserves(buf), INT.decode(buf), INT.decode(buf)),
			(buf, s) -> {
				STOCK_LINES.encode(buf, s.items());
				INT.encode(buf, s.moreKinds());
				LONG.encode(buf, s.totalItems());
				LONG.encode(buf, s.nutrition());
				INT.encode(buf, s.storages());
				INT.encode(buf, s.unknownStorages());
				INT.encode(buf, s.containers());
				INT.encode(buf, s.freeSlots());
				INT.encode(buf, s.slots());
				STORAGE_ALERT.encode(buf, s.alert());
				INT.encode(buf, s.reserves().foodDays());
				INT.encode(buf, s.reserves().itemReserve());
				INT.encode(buf, s.soldToday());
				INT.encode(buf, s.merchants());
			});

	/** The two reserve numbers, clamped into range: a hostile server cannot make the client throw. */
	private static dev.villageheart.core.market.Reserves decodeReserves(ByteBuf buf) {
		int food = INT.decode(buf);
		int items = INT.decode(buf);
		return dev.villageheart.core.market.Reserves.clamped(food, items);
	}

	private static final StreamCodec<ByteBuf, List<VillagerRow>> VILLAGERS = VILLAGER_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_VILLAGERS));
	private static final StreamCodec<ByteBuf, List<JobChoice>> JOB_CHOICES = JOB_CHOICE.apply(ByteBufCodecs.list(HeartLimits.MAX_JOB_CHOICES));
	private static final StreamCodec<ByteBuf, List<BuildingRow>> BUILDINGS = BUILDING_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_BUILDINGS));

	public static final StreamCodec<ByteBuf, MemberRow> MEMBER_ROW = codec(
			buf -> new MemberRow(UUIDUtil.STREAM_CODEC.decode(buf), NAME.decode(buf), RANK.decode(buf), BOOL.decode(buf)),
			(buf, m) -> {
				UUIDUtil.STREAM_CODEC.encode(buf, m.id());
				NAME.encode(buf, m.name());
				RANK.encode(buf, m.rank());
				BOOL.encode(buf, m.online());
			});

	private static final StreamCodec<ByteBuf, List<MemberRow>> MEMBERS = MEMBER_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_MEMBERS));
	private static final StreamCodec<ByteBuf, List<String>> GUIDE_IDS = ID.apply(ByteBufCodecs.list(HeartLimits.MAX_GUIDE));

	private static final StreamCodec<ByteBuf, Double> DOUBLE = ByteBufCodecs.DOUBLE;

	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.TradeView.PriceRow> PRICE_ROW = codec(
			buf -> new dev.villageheart.core.heart.TradeView.PriceRow(ID.decode(buf), LONG.decode(buf), DOUBLE.decode(buf), INT.decode(buf), INT.decode(buf),
					INT.decode(buf), INT.decode(buf)),
			(buf, r) -> {
				ID.encode(buf, r.item());
				LONG.encode(buf, r.stock());
				DOUBLE.encode(buf, r.price());
				INT.encode(buf, r.arrow());
				INT.encode(buf, r.tag());
				INT.encode(buf, r.rule());
				INT.encode(buf, r.keep());
			});

	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.TradeView.OfferRow> OFFER_ROW = codec(
			buf -> new dev.villageheart.core.heart.TradeView.OfferRow(INT.decode(buf), NAME.decode(buf), ID.decode(buf), INT.decode(buf), INT.decode(buf),
					BOOL.decode(buf), INT.decode(buf)),
			(buf, r) -> {
				INT.encode(buf, r.id());
				NAME.encode(buf, r.town());
				ID.encode(buf, r.item());
				INT.encode(buf, r.count());
				INT.encode(buf, r.price());
				BOOL.encode(buf, r.onList());
				INT.encode(buf, r.tag());
			});

	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.TradeView.RumourRow> RUMOUR_ROW = codec(
			buf -> new dev.villageheart.core.heart.TradeView.RumourRow(NAME.decode(buf), ID.decode(buf), BOOL.decode(buf)),
			(buf, r) -> {
				NAME.encode(buf, r.town());
				ID.encode(buf, r.item());
				BOOL.encode(buf, r.glut());
			});

	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.TradeView.LastTrip> LAST_TRIP = codec(
			buf -> new dev.villageheart.core.heart.TradeView.LastTrip(LONG.decode(buf), LONG.decode(buf), INT.decode(buf), INT.decode(buf), BOOL.decode(buf),
					BOOL.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), LONG.decode(buf)),
			(buf, r) -> {
				LONG.encode(buf, r.trip());
				LONG.encode(buf, r.itemsSold());
				INT.encode(buf, r.emeralds());
				INT.encode(buf, r.imports());
				BOOL.encode(buf, r.robbed());
				BOOL.encode(buf, r.guarded());
				INT.encode(buf, r.dropped());
				INT.encode(buf, r.contractRewards());
				INT.encode(buf, r.contractCharges());
				LONG.encode(buf, r.postedItems());
			});

	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.TradeView.GoodRow> GOOD_ROW = codec(
			buf -> new dev.villageheart.core.heart.TradeView.GoodRow(ID.decode(buf), INT.decode(buf), INT.decode(buf)),
			(buf, r) -> {
				ID.encode(buf, r.item());
				INT.encode(buf, r.count());
				INT.encode(buf, r.delivered());
			});

	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.TradeView.ContractRow> CONTRACT_ROW = codec(
			buf -> new dev.villageheart.core.heart.TradeView.ContractRow(INT.decode(buf), BOOL.decode(buf), NAME.decode(buf), INT.decode(buf),
					GOOD_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_CONTRACT_GOODS)).decode(buf), INT.decode(buf), LONG.decode(buf)),
			(buf, r) -> {
				INT.encode(buf, r.id());
				BOOL.encode(buf, r.accepted());
				NAME.encode(buf, r.town());
				INT.encode(buf, r.difficulty());
				GOOD_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_CONTRACT_GOODS)).encode(buf, r.goods());
				INT.encode(buf, r.reward());
				LONG.encode(buf, r.dueTrip());
			});

	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.TradeView.PostedRow> POSTED_ROW = codec(
			buf -> new dev.villageheart.core.heart.TradeView.PostedRow(INT.decode(buf), ID.decode(buf), INT.decode(buf), INT.decode(buf), LONG.decode(buf),
					INT.decode(buf), DOUBLE.decode(buf), BOOL.decode(buf)),
			(buf, r) -> {
				INT.encode(buf, r.id());
				ID.encode(buf, r.item());
				INT.encode(buf, r.count());
				INT.encode(buf, r.held());
				LONG.encode(buf, r.dueTrip());
				INT.encode(buf, r.filled());
				DOUBLE.encode(buf, r.priceNow());
				BOOL.encode(buf, r.cancellable());
			});

	/** The Trade tab (#91). */
	public static final StreamCodec<ByteBuf, dev.villageheart.core.heart.TradeView> TRADE = codec(
			buf -> new dev.villageheart.core.heart.TradeView(INT.decode(buf), INT.decode(buf), LONG.decode(buf), INT.decode(buf), BOOL.decode(buf),
					INT.decode(buf), INT.decode(buf), PRICE_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_PRICES)).decode(buf), INT.decode(buf),
					OFFER_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_OFFERS)).decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf),
					RUMOUR_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_RUMOURS)).decode(buf), LAST_TRIP.decode(buf),
					CONTRACT_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_CONTRACTS)).decode(buf),
					POSTED_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_POSTED)).decode(buf)),
			(buf, t) -> {
				INT.encode(buf, t.phase());
				INT.encode(buf, t.daysLeft());
				LONG.encode(buf, t.nextTrip());
				INT.encode(buf, t.merchants());
				BOOL.encode(buf, t.sendGuard());
				INT.encode(buf, t.guards());
				INT.encode(buf, t.feePerMille());
				PRICE_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_PRICES)).encode(buf, t.prices());
				INT.encode(buf, t.morePrices());
				OFFER_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_OFFERS)).encode(buf, t.offers());
				INT.encode(buf, t.slotsUsed());
				INT.encode(buf, t.slotsMax());
				INT.encode(buf, t.shoppingCost());
				RUMOUR_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_RUMOURS)).encode(buf, t.rumours());
				LAST_TRIP.encode(buf, t.last());
				CONTRACT_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_CONTRACTS)).encode(buf, t.contracts());
				POSTED_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_TRADE_POSTED)).encode(buf, t.posted());
			});

	// ---- the Population tab (#132) ----

	public static final StreamCodec<ByteBuf, dev.villageheart.core.heart.PeopleView.MateRow> MATE_ROW = codec(
			buf -> new dev.villageheart.core.heart.PeopleView.MateRow(NAME.decode(buf), INT.decode(buf)),
			(buf, m) -> {
				NAME.encode(buf, m.name());
				INT.encode(buf, m.score());
			});
	private static final StreamCodec<ByteBuf, List<dev.villageheart.core.heart.PeopleView.MateRow>> MATES = MATE_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_MATES));

	public static final StreamCodec<ByteBuf, dev.villageheart.core.heart.PeopleView.PersonRow> PERSON_ROW = codec(
			buf -> new dev.villageheart.core.heart.PeopleView.PersonRow(UUIDUtil.STREAM_CODEC.decode(buf), NAME.decode(buf), ID.decode(buf),
					INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), MATES.decode(buf), INT.decode(buf)),
			(buf, r) -> {
				UUIDUtil.STREAM_CODEC.encode(buf, r.id());
				NAME.encode(buf, r.name());
				ID.encode(buf, r.jobId());
				INT.encode(buf, r.level());
				INT.encode(buf, r.kind());
				INT.encode(buf, r.traitA());
				INT.encode(buf, r.traitB());
				INT.encode(buf, r.team());
				MATES.encode(buf, r.mates());
				INT.encode(buf, r.day());
			});

	public static final StreamCodec<ByteBuf, dev.villageheart.core.heart.PeopleView> PEOPLE_VIEW = codec(
			buf -> new dev.villageheart.core.heart.PeopleView(PERSON_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_PEOPLE)).decode(buf), INT.decode(buf),
					PERSON_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_REMEMBERED)).decode(buf)),
			(buf, p) -> {
				PERSON_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_PEOPLE)).encode(buf, p.living());
				INT.encode(buf, p.moreLiving());
				PERSON_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_REMEMBERED)).encode(buf, p.remembered());
			});

	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.PersonPage.LinkRow> LINK_ROW = codec(
			buf -> new dev.villageheart.core.heart.PersonPage.LinkRow(UUIDUtil.STREAM_CODEC.decode(buf), NAME.decode(buf), INT.decode(buf),
					INT.decode(buf), BOOL.decode(buf)),
			(buf, l) -> {
				UUIDUtil.STREAM_CODEC.encode(buf, l.id());
				NAME.encode(buf, l.name());
				INT.encode(buf, l.relation());
				INT.encode(buf, l.score());
				BOOL.encode(buf, l.dead());
			});
	private static final StreamCodec<ByteBuf, List<String>> STORY_ARGS = NAME.apply(ByteBufCodecs.list(HeartLimits.MAX_TEXT_ARGS));
	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.PersonPage.StoryLine> STORY_LINE = codec(
			buf -> new dev.villageheart.core.heart.PersonPage.StoryLine(INT.decode(buf), INT.decode(buf), STORY_ARGS.decode(buf)),
			(buf, l) -> {
				INT.encode(buf, l.kind());
				INT.encode(buf, l.day());
				STORY_ARGS.encode(buf, l.args());
			});
	private static final StreamCodec<ByteBuf, dev.villageheart.core.heart.PersonPage.PlaceRow> PLACE_ROW = codec(
			buf -> new dev.villageheart.core.heart.PersonPage.PlaceRow(INT.decode(buf), INT.decode(buf), INT.decode(buf), ID.decode(buf),
					INT.decode(buf), INT.decode(buf), MATES.decode(buf)),
			(buf, p) -> {
				INT.encode(buf, p.x());
				INT.encode(buf, p.y());
				INT.encode(buf, p.z());
				ID.encode(buf, p.typeId());
				INT.encode(buf, p.free());
				INT.encode(buf, p.team());
				MATES.encode(buf, p.mates());
			});

	private static final StreamCodec<ByteBuf, List<String>> MOOD_ARGS = NAME.apply(ByteBufCodecs.list(HeartLimits.MAX_MOOD_ARGS));
	private static final StreamCodec<ByteBuf, MoodReason> MOOD_REASON = codec(
			buf -> new MoodReason(MOOD_KIND.decode(buf), INT.decode(buf), MOOD_ARGS.decode(buf)),
			(buf, r) -> {
				MOOD_KIND.encode(buf, r.kind());
				INT.encode(buf, r.points());
				MOOD_ARGS.encode(buf, r.args());
			});
	private static final StreamCodec<ByteBuf, List<MoodReason>> MOOD_REASONS = MOOD_REASON.apply(ByteBufCodecs.list(HeartLimits.MAX_MOOD_REASONS));
	/** A villager's mood on its page (#133); none for the remembered. */
	private static final StreamCodec<ByteBuf, Optional<MoodView>> MOOD_VIEW = ByteBufCodecs.optional(codec(
			buf -> new MoodView(INT.decode(buf), MOOD_REASONS.decode(buf), INT.decode(buf)),
			(buf, m) -> {
				INT.encode(buf, m.score());
				MOOD_REASONS.encode(buf, m.reasons());
				INT.encode(buf, m.more());
			}));

	public static final StreamCodec<ByteBuf, dev.villageheart.core.heart.PersonPage> PERSON_PAGE = codec(
			buf -> new dev.villageheart.core.heart.PersonPage(UUIDUtil.STREAM_CODEC.decode(buf), NAME.decode(buf), ID.decode(buf), INT.decode(buf),
					INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf), INT.decode(buf),
					LINK_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_FAMILY)).decode(buf), LINK_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_LINKS)).decode(buf),
					LINK_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_LINKS)).decode(buf), STORY_LINE.apply(ByteBufCodecs.list(HeartLimits.MAX_STORY)).decode(buf),
					ID.decode(buf), PLACE_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_PLACES)).decode(buf), MOOD_VIEW.decode(buf)),
			(buf, p) -> {
				UUIDUtil.STREAM_CODEC.encode(buf, p.id());
				NAME.encode(buf, p.name());
				ID.encode(buf, p.jobId());
				INT.encode(buf, p.level());
				INT.encode(buf, p.kind());
				INT.encode(buf, p.days());
				INT.encode(buf, p.traitA());
				INT.encode(buf, p.traitB());
				INT.encode(buf, p.origin());
				LINK_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_FAMILY)).encode(buf, p.family());
				LINK_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_LINKS)).encode(buf, p.friends());
				LINK_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_LINKS)).encode(buf, p.dislikes());
				STORY_LINE.apply(ByteBufCodecs.list(HeartLimits.MAX_STORY)).encode(buf, p.story());
				ID.encode(buf, p.placesJob());
				PLACE_ROW.apply(ByteBufCodecs.list(HeartLimits.MAX_PLACES)).encode(buf, p.places());
				MOOD_VIEW.encode(buf, p.mood());
			});

	/** One day of the history (#139): its day, its raid and siege marks, and each series in order (0: not recorded, else the value + 1). */
	private static final StreamCodec<ByteBuf, dev.villageheart.core.history.HistoryRow> HISTORY_ROW = codec(
			buf -> {
				long day = LONG.decode(buf);
				boolean raid = BOOL.decode(buf), siege = BOOL.decode(buf);
				java.util.Map<dev.villageheart.core.history.Series, Integer> values = new java.util.EnumMap<>(dev.villageheart.core.history.Series.class);
				for (var s : dev.villageheart.core.history.Series.values()) {
					long v = LONG.decode(buf);
					if (v < 0 || v > Integer.MAX_VALUE + 1L) throw new DecoderException("bad history value " + v);
					if (v > 0) values.put(s, (int) (v - 1));
				}
				return new dev.villageheart.core.history.HistoryRow(day, raid, siege, values);
			},
			(buf, r) -> {
				LONG.encode(buf, r.day());
				BOOL.encode(buf, r.raid());
				BOOL.encode(buf, r.siege());
				for (var s : dev.villageheart.core.history.Series.values()) {
					var v = r.value(s);
					LONG.encode(buf, v.isPresent() ? v.getAsInt() + 1L : 0L);
				}
			});
	public static final StreamCodec<ByteBuf, List<dev.villageheart.core.history.HistoryRow>> HISTORY_ROWS = HISTORY_ROW.apply(
			ByteBufCodecs.list(dev.villageheart.core.Balance.HISTORY_DAYS));

	public static final StreamCodec<ByteBuf, HeartSnapshot> SNAPSHOT = codec(
			buf -> new HeartSnapshot(RANK.decode(buf), OVERVIEW.decode(buf), VILLAGERS.decode(buf), INT.decode(buf),
					JOB_CHOICES.decode(buf), BUILDINGS.decode(buf), INT.decode(buf), STOCK.decode(buf), MEMBERS.decode(buf),
					INT.decode(buf), BUILDS.decode(buf), GUIDE_IDS.decode(buf), GUIDE_IDS.decode(buf), TRADE.decode(buf)),
			(buf, s) -> {
				RANK.encode(buf, s.viewerRank());
				OVERVIEW.encode(buf, s.overview());
				VILLAGERS.encode(buf, s.villagers());
				INT.encode(buf, s.moreVillagers());
				JOB_CHOICES.encode(buf, s.jobChoices());
				BUILDINGS.encode(buf, s.buildings());
				INT.encode(buf, s.moreBuildings());
				STOCK.encode(buf, s.stock());
				MEMBERS.encode(buf, s.members());
				INT.encode(buf, s.moreMembers());
				BUILDS.encode(buf, s.builds());
				GUIDE_IDS.encode(buf, s.guideDone());
				GUIDE_IDS.encode(buf, s.guideNeeds());
				TRADE.encode(buf, s.trade());
			});
}
