package dev.villageheart.core.worker;

import dev.villageheart.core.Tier;
import dev.villageheart.core.building.BuildingRequirements;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.job.ToolKind;
import dev.villageheart.core.job.ToolRequirement;
import java.util.Optional;

/**
 * The nine jobs of DESIGN section 3.4: id, display name, the building that offers it and the content key of its job block. Saves and
 * packets name a job by {@link #id()}, never by ordinal. The Hunter (id {@code hunter}) was retired for the Rancher (#61): an old save
 * that names it loads as jobless ({@link dev.villageheart.core.LegacySave}).
 */
public enum JobType {
	FARMER("farmer", "Farmer", BuildingType.FARMHOUSE, BuildingRequirements.COMPOSTER),
	LUMBERJACK("lumberjack", "Lumberjack", BuildingType.LUMBER_CAMP, BuildingRequirements.CHOPPING_BLOCK),
	COOK("cook", "Cook", BuildingType.KITCHEN, BuildingRequirements.SMOKER),
	BUILDER("builder", "Builder", BuildingType.BUILDERS_HUT, BuildingRequirements.BUILDERS_TABLE),
	MINER("miner", "Miner", BuildingType.MINE, BuildingRequirements.STONECUTTER),
	GUARD("guard", "Guard", BuildingType.BARRACKS, BuildingRequirements.GRINDSTONE),
	MERCHANT("merchant", "Merchant", BuildingType.MARKET, BuildingRequirements.MARKET_STALL),
	BLACKSMITH("blacksmith", "Blacksmith", BuildingType.SMITHY, BuildingRequirements.BLAST_FURNACE),
	RANCHER("rancher", "Rancher", BuildingType.BARN, BuildingRequirements.FEED_TROUGH);

	private final String id;
	private final String displayName;
	private final BuildingType building;
	private final String jobBlockKey;

	JobType(String id, String displayName, BuildingType building, String jobBlockKey) {
		this.id = id;
		this.displayName = displayName;
		this.building = building;
		this.jobBlockKey = jobBlockKey;
	}

	/** Snake_case and stable: part of save data, profession ids and asset paths. */
	public String id() { return id; }
	public String displayName() { return displayName; }
	public BuildingType building() { return building; }
	/** Namespaced block id of the job block, the room scanner's content key. */
	public String jobBlockKey() { return jobBlockKey; }
	public Tier tier() { return building.tier(); }

	/** The tool this job works with (DESIGN section 5), or empty for jobs that need none. */
	public Optional<ToolRequirement> tool() {
		return switch (this) {
			case LUMBERJACK -> Optional.of(new ToolRequirement(ToolKind.AXE, true));
			case MINER -> Optional.of(new ToolRequirement(ToolKind.PICKAXE, true));
			case RANCHER -> Optional.of(new ToolRequirement(ToolKind.AXE_OR_SWORD, true));
			case FARMER -> Optional.of(new ToolRequirement(ToolKind.HOE, ToolRequirement.Mode.BONUS));
			default -> Optional.empty();
		};
	}

	public static Optional<JobType> byId(String id) {
		for (JobType t : values()) if (t.id.equals(id)) return Optional.of(t);
		return Optional.empty();
	}
}
