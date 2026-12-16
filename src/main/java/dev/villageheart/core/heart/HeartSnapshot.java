package dev.villageheart.core.heart;

import dev.villageheart.core.Rank;
import java.util.List;
import java.util.Objects;

/**
 * Everything one viewer's Heart screen shows. Holds only records, lists, strings, enums and primitives (no arrays), so
 * {@code equals} is the refresh dedupe: the server sends a new snapshot only when it differs from the last one sent.
 * Built for one viewer: a Visitor's snapshot has no details in it at all, and only a viewer who manages ranks gets {@code members}.
 */
public record HeartSnapshot(Rank viewerRank, Overview overview, List<VillagerRow> villagers, int moreVillagers,
		List<JobChoice> jobChoices, List<BuildingRow> buildings, int moreBuildings, Stock stock,
		List<MemberRow> members, int moreMembers, List<BuildRow> builds, List<String> guideDone, List<String> guideNeeds, TradeView trade) {
	/** Without the Trade tab (the shape before the caravans, #91). */
	public HeartSnapshot(Rank viewerRank, Overview overview, List<VillagerRow> villagers, int moreVillagers, List<JobChoice> jobChoices,
			List<BuildingRow> buildings, int moreBuildings, Stock stock, List<MemberRow> members, int moreMembers, List<BuildRow> builds,
			List<String> guideDone, List<String> guideNeeds) {
		this(viewerRank, overview, villagers, moreVillagers, jobChoices, buildings, moreBuildings, stock, members, moreMembers, builds, guideDone,
				guideNeeds, TradeView.EMPTY);
	}

	public HeartSnapshot withTrade(TradeView t) {
		return new HeartSnapshot(viewerRank, overview, villagers, moreVillagers, jobChoices, buildings, moreBuildings, stock, members, moreMembers,
				builds, guideDone, guideNeeds, t);
	}

	/** Without the guide (the shape before the guide tab). */
	public HeartSnapshot(Rank viewerRank, Overview overview, List<VillagerRow> villagers, int moreVillagers, List<JobChoice> jobChoices,
			List<BuildingRow> buildings, int moreBuildings, Stock stock, List<MemberRow> members, int moreMembers, List<BuildRow> builds) {
		this(viewerRank, overview, villagers, moreVillagers, jobChoices, buildings, moreBuildings, stock, members, moreMembers, builds,
				List.of(), List.of());
	}

	/** Without builds (the shape before M20). */
	public HeartSnapshot(Rank viewerRank, Overview overview, List<VillagerRow> villagers, int moreVillagers, List<JobChoice> jobChoices,
			List<BuildingRow> buildings, int moreBuildings, Stock stock, List<MemberRow> members, int moreMembers) {
		this(viewerRank, overview, villagers, moreVillagers, jobChoices, buildings, moreBuildings, stock, members, moreMembers, List.of());
	}

	public HeartSnapshot {
		Objects.requireNonNull(viewerRank, "viewerRank");
		Objects.requireNonNull(overview, "overview");
		Objects.requireNonNull(stock, "stock");
		Objects.requireNonNull(trade, "trade");
		villagers = List.copyOf(villagers);
		jobChoices = List.copyOf(jobChoices);
		buildings = List.copyOf(buildings);
		members = List.copyOf(members);
		builds = List.copyOf(builds);
		guideDone = List.copyOf(guideDone);
		guideNeeds = List.copyOf(guideNeeds);
	}
}
