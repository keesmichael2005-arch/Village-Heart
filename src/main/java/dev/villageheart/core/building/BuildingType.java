package dev.villageheart.core.building;

import dev.villageheart.core.Tier;

import java.util.Optional;

import static dev.villageheart.core.Tier.HAMLET;
import static dev.villageheart.core.Tier.TOWN;
import static dev.villageheart.core.Tier.VILLAGE;
import static dev.villageheart.core.building.BuildingKind.OUTDOOR_SITE;
import static dev.villageheart.core.building.BuildingKind.ROOM;

/**
 * Every building and outdoor site. The single source for registration, assets, recipes and (later) validation. Saves name a building by
 * {@link #id()}, never by ordinal. The Hunting Lodge and the Hunting Flag were retired with the Hunter (#61): their records are dropped on
 * load ({@link dev.villageheart.core.LegacySave}).
 */
public enum BuildingType {
	HOUSE("house", "House", HAMLET, ROOM, Ring.uniform("#minecraft:planks", "minecraft:white_wool"), null),
	STORAGE("storage", "Storage", HAMLET, ROOM, Ring.uniform("#minecraft:planks", "minecraft:chest"), null),
	FARMHOUSE("farmhouse", "Farmhouse", HAMLET, ROOM, Ring.uniform("minecraft:dirt", "minecraft:wheat"), null),
	LUMBER_CAMP("lumber_camp", "Lumber Camp", HAMLET, ROOM, Ring.withTool("#minecraft:logs", "minecraft:stone_axe", "minecraft:stick"), null),
	KITCHEN("kitchen", "Kitchen", HAMLET, ROOM, Ring.uniform("minecraft:cobblestone", "minecraft:coal"), null),
	BUILDERS_HUT("builders_hut", "Builder's Hut", VILLAGE, ROOM, Ring.uniform("minecraft:brick", "minecraft:ladder"), null),
	MINE("mine", "Mine", VILLAGE, ROOM, Ring.withTool("minecraft:cobblestone", "minecraft:stone_pickaxe", "minecraft:rail"), null),
	BARRACKS("barracks", "Barracks", VILLAGE, ROOM, Ring.uniform("minecraft:cobblestone", "minecraft:iron_ingot"), null),
	MARKET("market", "Market", VILLAGE, ROOM, Ring.uniform("minecraft:white_wool", "minecraft:emerald"), null),
	SMITHY("smithy", "Smithy", TOWN, ROOM, Ring.uniform("minecraft:iron_ingot", "minecraft:smooth_stone"), null),
	MINESHAFT("mineshaft", "Mineshaft", VILLAGE, OUTDOOR_SITE, Ring.uniform("minecraft:rail", "minecraft:torch"), "mine"),
	TRAINING_YARD("training_yard", "Training Yard", VILLAGE, OUTDOOR_SITE, Ring.uniform("minecraft:hay_block", "minecraft:wooden_sword"), "barracks"),
	CHOPPING_FLAG("chopping_flag", "Chopping Flag", HAMLET, OUTDOOR_SITE, Ring.uniform("#minecraft:logs", "#minecraft:saplings"), "lumber_camp"),
	/** The Rancher's workplace (#61): a Blank Marker with hay bales in the corners and leads on the edges. */
	BARN("barn", "Barn", VILLAGE, ROOM, Ring.uniform("minecraft:hay_block", "minecraft:lead"), null),
	/** A fenced pen of one kind of animal, linked to the nearest Barn (#61). */
	PEN("pen", "Pen", VILLAGE, OUTDOOR_SITE, Ring.uniform("#minecraft:wooden_fences", "minecraft:wheat"), "barn"),
	/** Where hired workers spend the evening (#116): tables, a note block, a jukebox. Nobody is hired into it. */
	TAVERN("tavern", "Tavern", VILLAGE, ROOM, Ring.uniform("minecraft:oak_log", "minecraft:barrel"), null);

	private final String id;
	private final String displayName;
	private final Tier tier;
	private final BuildingKind kind;
	private final Ring ring;
	private final String parentId;

	BuildingType(String id, String displayName, Tier tier, BuildingKind kind, Ring ring, String parentId) {
		this.id = id;
		this.displayName = displayName;
		this.tier = tier;
		this.kind = kind;
		this.ring = ring;
		this.parentId = parentId;
	}

	/** Snake_case and stable: part of save data and of every asset path. */
	public String id() { return id; }
	public String displayName() { return displayName; }
	public Tier tier() { return tier; }
	public BuildingKind kind() { return kind; }
	public Ring ring() { return ring; }
	public Optional<BuildingType> parent() { return parentId == null ? Optional.empty() : byId(parentId); }
	public String parentId() { return parentId; }
	/** Block id, item id, recipe id and texture base name, e.g. {@code lumber_camp_marker}. */
	public String markerId() { return id + "_marker"; }

	/**
	 * A job building or Storage that may be open (#61): a barn with big open doors or a fenced camp registers. The site is the roofed part
	 * around the marker plus whatever walls and fences close in ({@link dev.villageheart.core.room.OpenSiteScanner}). House and Barracks
	 * stay fully enclosed rooms behind a door (DESIGN 3.2).
	 */
	public boolean mayBeOpen() { return kind == ROOM && this != HOUSE && this != BARRACKS; }

	public static Optional<BuildingType> byId(String id) {
		for (BuildingType t : values()) if (t.id.equals(id)) return Optional.of(t);
		return Optional.empty();
	}
}
