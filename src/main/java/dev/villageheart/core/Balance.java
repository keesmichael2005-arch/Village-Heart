package dev.villageheart.core;

/** The one place for tunable numbers (DESIGN section 12). */
public final class Balance {
	private Balance() {}

	/** Blocks around the Heart that count as the village (DESIGN section 1, tunable). */
	public static final int CLAIM_RADIUS = 80;

	/** How far a vanilla raid reaches. Hired workers shelter only inside this of the raid centre (M25). */
	public static final int RAID_REACH = 96;

	/** Blank Markers crafted from 8 planks around an item frame (DESIGN section 3.1, tunable). */
	public static final int BLANK_MARKER_YIELD = 1;

	/** Largest room (air cells) a building, or an open site, may enclose (DESIGN section 3.2, tunable). 4096 until the Tavern (Kees, #116). */
	public static final int ROOM_MAX_AIR = 15000;

	/** Claim radius of the two outdoor sites that sit far from the Heart (DESIGN section 2). */
	public static final int OUTDOOR_SITE_RADIUS = 128;

	/** One building is re-checked every this many ticks, round-robin (DESIGN section 3.2). */
	public static final int VALIDATION_INTERVAL_TICKS = 20;
	/** Immediate checks (placement, use, dependents) per tick. */
	public static final int MAX_PRIORITY_CHECKS_PER_TICK = 1;

	public static final int MINESHAFT_MIN_DEPTH = 12;
	public static final int MINESHAFT_MIN_RAILS = 8;
	/** A Mineshaft links to a Mine within this many blocks. */
	public static final int MINESHAFT_LINK_RANGE = 48;
	/** Horizontal (Chebyshev) reach of the shaft fill. */
	public static final int SHAFT_RADIUS = 16;
	/** Cap on the cells the shaft fill visits. */
	public static final int SHAFT_MAX_AIR = 4096;

	// ---- open job sites (#61) ------------------------------------------------------------------------
	/** How far (horizontally, Chebyshev) from the marker an open site is looked at; an open yard that reaches this far is not closed in. */
	public static final int OPEN_SITE_RADIUS = 24;
	/** Gaps in walls or fences up to this many blocks wide are treated as closed (a gate, a barn door). */
	public static final int OPEN_SITE_GAP = 3;
	/** An unroofed yard bigger than this many floor blocks (about 22 x 22) is not closed in: a walled village, or a GameTest area in its barrier box, is not one big camp. */
	public static final int OPEN_SITE_MAX_YARD = 512;
	/** Air above the floor that belongs to an unroofed part of a site: the feet cell and this many above it. */
	public static final int OPEN_SITE_HEADROOM = 2;
	/** A walker drops at most this many blocks; a deeper drop is a way out of a site or a pen (whoever falls is gone), not a wall. */
	public static final int WALK_MAX_DROP = 3;

	// ---- Rancher, Barn and Pens (#61) ----------------------------------------------------------------
	/** A pen is at most this many floor blocks; a bigger (or open) fill is "Not fenced in". */
	public static final int PEN_MAX_AREA = 256;
	/** The pen limit is one animal per this many floor blocks, between {@link #PEN_MIN_ANIMALS} and {@link #PEN_MAX_ANIMALS}. Babies count. */
	public static final int PEN_BLOCKS_PER_ANIMAL = 4;
	public static final int PEN_MAX_ANIMALS = 12;
	/** The player puts the first two in; a pen never drops below this. */
	public static final int PEN_MIN_ANIMALS = 2;
	/** A Pen links to the nearest Barn within this many blocks ("No Barn nearby"). */
	public static final int PEN_LINK_RANGE = 48;
	/** The rancher plans every this many ticks. */
	public static final int RANCHER_PLAN_TICKS = 20;
	/** Feeding, shearing and hitting reach (blocks, eye to the animal's position). */
	public static final double RANCHER_REACH = 2.5;
	/** Ticks between two hits of a cull (a player's sword cooldown is about 12). */
	public static final int RANCHER_HIT_TICKS = 20;
	/** After the feeding the rancher waits at most this long for the pairs to breed before it culls anyway (love lasts 600 ticks). */
	public static final int RANCHER_BREED_WAIT_TICKS = 700;
	/** A baby this close to growing up is waited for before the morning feeding, so yesterday's babies are adults this morning. */
	public static final int RANCHER_GROW_WAIT_TICKS = 1200;
	/** The cull keeps at least this many adults, so the pen can breed again tomorrow. */
	public static final int RANCHER_MIN_ADULTS = 2;
	/** Durability the weapon loses per animal culled: the hunter's 5 per trip, kept (owner, #61). */
	public static final int RANCHER_WEAR_PER_CULL = 5;
	/** Durability the shears lose per sheep (vanilla). */
	public static final int RANCHER_SHEARS_WEAR = 1;
	/** A walk to a pen, an animal or an item gives up after this long. */
	public static final int RANCHER_WALK_TICKS = 400;

	public static final int TRAINING_YARD_RADIUS = 6;
	public static final int TRAINING_YARD_MIN_DUMMIES = 2;

	/** Length of a Minecraft day in ticks. */
	public static final int DAY_TICKS = 24000;
	/**
	 * Worker day (DESIGN section 4, tunable). Wake until {@link #WORK_START}, work until {@link #WORK_END}, meet at the bell until
	 * {@link #HOME_START}, go home until {@link #SLEEP_START}, then sleep. Guards keep their own shifts.
	 */
	public static final int WORK_START = 1000;
	/** Work stops and the meeting starts. Late-day job deadlines ({@code *_DONE_BY}, last descent, last fetch) are counted from here. */
	public static final int WORK_END = 9000;
	public static final int MEET_START = WORK_END;
	/**
	 * At the bell meeting a villager within this many blocks (across) of the bell mills about with Minecraft's own meeting behaviour
	 * (strolls near the bell, walks up to another villager and chats); one farther off is walked back to its spot on the route planner (#92).
	 */
	public static final int MEET_RADIUS = 8;
	public static final int HOME_START = 11000;
	public static final int SLEEP_START = 12000;
	/** Players who must be in bed to skip the night (or a thunderstorm). One, whatever the server's sleep percentage says (Kees, 2026-12-05). */
	public static final int SLEEPERS_TO_SKIP_NIGHT = 1;
	/** A worker carrying this many full stacks' worth walks to Storage. */
	public static final int WORKER_CARRY_STACKS = 1;
	/** Standing at a Storage chest, one carried item goes in every this many ticks (a quarter of a second). */
	public static final int DEPOSIT_TICKS_PER_ITEM = 5;
	/**
	 * A villager the player fired walks to Storage to empty its pockets (#117). One still on the way (or still waiting for Storage to be read)
	 * this long (5 minutes) after the errand began drops what it carries at its feet, so it is never stuck on the errand.
	 */
	public static final int CLEAN_OUT_MAX_TICKS = 6000;
	/**
	 * A worker putting goods in a Storage chest may stand this many blocks lower than the chest, beside it: 1 reaches the top chest of a
	 * two-high stack from the floor (#76).
	 */
	public static final int CHEST_REACH_BELOW = 1;
	/** The job-block reservation pass runs this often. */
	public static final int RESERVATION_INTERVAL_TICKS = 20;
	/** A worker counts as "at" its job block within this many blocks (3D). */
	public static final double JOB_BLOCK_REACH = 1.5;
	/** The morning stroll (#29): in the wake-up hour a hired worker strolls only within this many blocks (flat) of its job block. */
	public static final int MORNING_STROLL_RADIUS = 8;
	/** The system refreshes the storage alert every this many ticks (DESIGN section 6). */
	public static final int STOCKPILE_REFRESH_TICKS = 20;
	/** A short spilling deposit keeps the "Storage full" alert up for this many ticks. */
	public static final int STORAGE_FULL_HOLD_TICKS = 200;
	/** A Storage is "unknown" while a room building within this many blocks has no cached scan yet (after a restart). */
	public static final int STOCKPILE_NEIGHBOUR_RANGE = 32;

	// ---- jobs (M9) ----
	/** Vanilla 1.21.11 mining speed per tool tier ({@code ToolMaterial}), indexed by {@code ToolTier.ordinal()}: wood, stone, copper, gold, iron, diamond, netherite. */
	public static final double[] VANILLA_TOOL_SPEED = {2, 4, 5, 12, 6, 8, 9};
	/** Vanilla speed is divided by this to get the work multiplier (wood 1.0, stone 2.0, ...): the ratios between tiers are vanilla's. */
	public static final double TOOL_SPEED_DIVISOR = 2.0;
	/** Work speed multiplier per tool tier = vanilla speed / 2: wood 1.0, stone 2.0, copper 2.5, gold 6.0, iron 3.0, diamond 4.0, netherite 4.5. */
	public static final double[] TOOL_SPEED = toolSpeeds();

	private static double[] toolSpeeds() {
		double[] m = new double[VANILLA_TOOL_SPEED.length];
		for (int i = 0; i < m.length; i++) m[i] = VANILLA_TOOL_SPEED[i] / TOOL_SPEED_DIVISOR;
		return m;
	}
	/** Work speed multiplier per worker level 1..3 (M15 raises levels). */
	public static final double[] LEVEL_SPEED = {1.0, 1.25, 1.5};
	/** Speed of a job whose tool is optional and missing. */
	public static final double NO_TOOL_SPEED = 0.5;
	/** Work units (ticks at multiplier 1.0) per felled log: a stone axe (x2.0) fells a log in 40 ticks (anchored on stone; wood 80). */
	public static final double BASE_TICKS_PER_LOG = 80;
	/** A tree counts only with this many face contacts with natural (non-persistent) leaves. */
	public static final int TREE_MIN_LEAF_CONTACTS = 3;
	public static final int MAX_TREE_LOGS = 192;
	public static final int MAX_TREE_WIDTH = 17;
	public static final int MAX_TREE_HEIGHT = 48;
	/** Trees within this many blocks (xz) of the chopping flag, and within +-LUMBER_DY in y. */
	public static final int LUMBER_RADIUS = 32;
	public static final int LUMBER_DY = 16;
	/** The lumberjack stands within this many blocks of the tree base to chop (3D). */
	public static final double CHOP_REACH = 3.0;
	/** A tree behind its own leaves (the canopy blocks the ground up to the trunk) is chopped from the nearest spot a path leads to, within this. */
	public static final double CHOP_CLOSEST = 8.0;
	/** No new tree is started after this day time (drops would despawn before they are collected). */
	public static final int LUMBER_LAST_FELL = 5000;
	public static final int REPLANT_FALLBACK_TICKS = 6000;
	public static final int REPLANT_EXPIRY_DAYS = 3;
	/** Saplings a lumberjack keeps besides the ones the open replant spots need. */
	public static final int SAPLING_RESERVE = 4;
	/** Cell reads a tree search may spend per worker tick. */
	public static final int TREE_SEARCH_READS_PER_TICK = 2048;
	/** A swept tree list is reused for this many ticks. */
	public static final int TREE_INDEX_TTL = 1200;
	/** A tree the worker could not reach is skipped for this many ticks. */
	public static final int TREE_BLACKLIST_TICKS = 6000;
	/** Unreachable: the best distance did not improve by 1 block in this many ticks. There is no total walk time cap. */
	public static final int WALK_STALL_TICKS = 200;
	/** Hired pathfinding will not step down more than this many blocks (2 or more is banned). */
	public static final int PATH_MAX_DROP = 1;
	/** Minecraft's own walker plans the last few blocks from a route's end (and an unhired walk) at most this far. */
	public static final int WALK_RANGE = 48;
	/** Vanilla path cost of a water cell for a hired villager on a hop of its walk (vanilla's own is 8). */
	public static final float WORKER_WATER_MALUS = 32.0F;

	// ---- Village walking: a hired walk plans one route over a live 3D map of every spot a villager can stand in (core/walk, #79) ----
	/** Price of a step onto natural ground, where a road, path, stairs or bridge step costs 1: high enough that a road that connects always wins. */
	public static final int WALK_GROUND_COST = 30;
	/** Price of a step into water: far dearer than ground, so water is walked only when there is no dry way. */
	public static final int WALK_WATER_COST = 600;
	/**
	 * Price of a step into a cave (natural ground under a natural roof). A route never enters a cave or water while a dry way on the surface
	 * exists (planned first); after that a cave is dearer than water, so it is used only when there is no other way (Kees: never a short cut
	 * through a cave).
	 */
	public static final int WALK_CAVE_COST = 2000;
	/**
	 * Each walker's own line (#93, replacing keep right): a level step onto a road or bridge cell of a way two or more wide costs up to this
	 * many tenths of a road step more, the farther the cell is from the walker's own line across the way (a share of its width, fixed by the
	 * villager's id and drifting gently square by square: {@code WalkCosts#offLine}). So walkers going the same way spread over the width
	 * instead of walking nose to tail. Small beside {@link #WALK_GROUND_COST}: a road that connects still wins.
	 */
	public static final int WALK_LANE_COST = 4;
	/**
	 * Each hired villager's own small preference among roads (#79 phase 3): up to this many tenths of a road step more on the road cells of
	 * each 8 x 8 square, fixed by the villager's id, so villagers spread over parallel roads of about the same length.
	 */
	public static final int WALK_VARY_COST = 1;
	/** Extra price for each block a step climbs. */
	public static final int WALK_CLIMB_COST = 1;
	/**
	 * Each hired villager's own walk speed (#94): the base walk speed times a factor from 1 - this to 1 + this, fixed by the villager's id.
	 * Work paces (the builder's 3.5 s a block) are not walk speed and stay as they are.
	 */
	public static final double WALK_SPEED_SPREAD = 0.08;
	/** On a walk, a hired villager's head turns to a villager or player this many blocks away or nearer (#94). */
	public static final double WALK_LOOK_RANGE = 6.0;
	/** Two hired walkers passing this many blocks apart or nearer may stop and greet each other (#94). */
	public static final double GREET_RANGE = 3.0;
	/** The chance two passing walkers greet each other, once per encounter. */
	public static final double GREET_CHANCE = 0.25;
	/** A greeting stops both walkers for this many ticks, from the first to the second (2 to 3 seconds). */
	public static final int GREET_TICKS_MIN = 40;
	public static final int GREET_TICKS_MAX = 60;
	/** A villager greets at most once in this many ticks (2 minutes). */
	public static final int GREET_COOLDOWN = 2400;
	/** A villager standing idle at its workstation fidgets every this many ticks, from the first to the second (6 to 15 seconds; #94). */
	public static final int FIDGET_MIN = 120;
	public static final int FIDGET_MAX = 300;
	/** A fidget step goes to a free cell at most this many blocks (across, each way) from the stand, and back. */
	public static final int FIDGET_STEP = 2;
	/** A route is walked in hops about this many blocks long, each by Minecraft's own walker. */
	public static final int WALK_HOP_BLOCKS = 10;
	/** A spot a hop failed on is gone round for this many ticks (3 minutes). */
	public static final int WALK_BLOCKED_TICKS = 3600;
	/** Failed hops in a row (each re-planned round the spot) before the walker backs up along its trail instead. */
	public static final int WALK_REPLANS = 6;
	/** The trail a walker can back up along: its last this many blocks. */
	public static final int WALK_TRAIL_BLOCKS = 64;
	/** A chunk's walk map holds the spots from this many blocks below its lowest top block (basements, cellars) to just above its highest. */
	public static final int WALK_MAP_DEPTH = 20;
	/** Map columns the slow sweep reads again each tick (it catches block changes the hook missed). */
	public static final int WALK_SWEEP_COLUMNS_PER_TICK = 256;
	/** Changed map columns read again each tick at most (the rest wait for the next tick). A change that does not alter a block's shape or kind (a crop growing) is not counted. */
	public static final int WALK_DIRTY_COLUMNS_PER_TICK = 1024;
	/** Map pieces (16 x 16 columns) built each tick at most. */
	public static final int WALK_MAP_PIECES_PER_TICK = 4;
	/** The map is kept around each village Heart this many chunks out. */
	public static final int WALK_MAP_HEART_CHUNKS = CLAIM_RADIUS / 16 + 2;
	/** Route plans per game tick, over all villagers. */
	public static final int WALK_PLANS_PER_TICK = 2;
	/** A route is searched in the box around its two ends grown by this many blocks... */
	public static final int WALK_PLAN_MARGIN = 48;
	/** ...but the box is at most about this many blocks on a side (unless the two ends are farther apart). */
	public static final int WALK_PLAN_MAX_SIDE = 400;
	/**
	 * Two ends farther apart than this on either axis are not planned between (a Storage of another village, a stale target): no map
	 * pieces are built for a box that size. Well over the widest village walk (the planner's perf village is three claims across).
	 */
	public static final int WALK_PLAN_MAX_SPAN = 1000;
	/** A route plan looks at no more cells than this. */
	public static final int WALK_PLAN_MAX_NODES = 200_000;
	/** A target that is no spot on the walk map, nor beside one (in a block, below the map), ends the route at the nearest spot this many blocks across. */
	public static final int WALK_END_RADIUS = 8;
	/** The Guide's "lay a path" step: a road within this many blocks of two valid buildings links them. */
	public static final int WALK_LINK_REACH = 6;
	/** An open Heart screen sends a fresh snapshot at most this often (and only when it changed). */
	public static final int HEART_REFRESH_TICKS = 20;
	/** Heart screen actions per player: token bucket capacity and ticks per refilled token. */
	public static final int HEART_RATE_CAPACITY = 8;
	public static final int HEART_RATE_REFILL_TICKS = 5;
	/** The Heart key (J), opening the screen from anywhere: presses per player, token bucket capacity and ticks per refilled token. */
	public static final int HEART_OPEN_RATE_CAPACITY = 3;
	public static final int HEART_OPEN_RATE_REFILL_TICKS = 10;
	/** #146: a second break of the claimed Heart by the same player within this many ticks releases the village (Kees, 2026-12-20: 10 s). */
	public static final int HEART_BREAK_CONFIRM_TICKS = 200;
	/** #146: a lost Packed Heart whose old spot is taken goes to the nearest free cell within this many blocks of it. */
	public static final int HEART_HOME_SEARCH_RADIUS = 16;
	/** Death-log rows kept on the village (M25). Older rows drop; {@code nextSeq} and {@code inClaimLogged} do not. */
	public static final int DEATH_LOG_MAX = 32;
	/** How often a tracked raid re-reads waves, raiders and guards. The raid's status is read every tick. */
	public static final int RAID_CHECK_TICKS = 20;
	/** How close a sheltering worker must get, and how far it may drift before it walks again. */
	public static final double SHELTER_ARRIVE = 1.5;
	public static final double SHELTER_DRIFT = 4;
	public static final int SHELTER_REPATH_TICKS = 100;
	/** A sheltering villager chooses its shelter again this often. Choosing scans every building and nearby villager. */
	public static final int SHELTER_PICK_TICKS = 20;
	/** #118: inside its shelter room a villager walks to another cell of the room every this many ticks, plus up to the spread. */
	public static final int SHELTER_STROLL_TICKS = 60;
	public static final int SHELTER_STROLL_SPREAD = 80;
	/** Total XP at which a worker reaches level 2 and 3 (DESIGN section 4; {@code JobLevels.xpForNext} and {@code TierRules.levelFromXp} read them). */
	public static final int LEVEL_2_XP = 100;
	public static final int LEVEL_3_XP = 300;

	// ---- levels (M15) ----
	/** The highest job level an earned level may reach per tier (indexed by {@code Tier.ordinal()}): Hamlet 1, Village 2, Town 3. */
	public static final int[] LEVEL_CAPS = {1, 2, 3};
	// ---- tiers (M14) ----
	public static final int VILLAGE_POPULATION = 6, VILLAGE_WORKERS = 3, VILLAGE_FED_DAYS = 3;
	public static final int TOWN_POPULATION = 12, TOWN_WORKERS = 8, TOWN_GUARDS = 2, TOWN_FED_DAYS = 7, TOWN_DAWN_TREASURY = 32;
	/** The fed-days streak saturates here (it is shown as a text argument). */
	public static final int MAX_FED_STREAK = 9999;
	/** XP beyond level 3 has no use; XP below a capped level is banked up to here and turns into levels when the village grows. */
	public static final int MAX_BANKED_XP = LEVEL_3_XP;
	/** Thousandths of an XP per unit of work, indexed by {@code WorkUnit.ordinal()} (integers, so 0.2 never drifts). Tunable in M26. */
	private static final int[] MILLI_XP_PER_UNIT = {1000, 1000, 1000, 1000, 5000, 1000, 2000, 200, 2000, 1000};

	public static int milliXpPerUnit(dev.villageheart.core.job.WorkUnit unit) { return MILLI_XP_PER_UNIT[unit.ordinal()]; }

	public static int workUnitXpEntries() { return MILLI_XP_PER_UNIT.length; }

	/** The village's name book (M24): players it remembers by name. Ranked players are never evicted, so at most one less can be ranked. */
	public static final int MAX_KNOWN_PLAYERS = 64;
	public static final int MAX_PLAYER_NAME = 32;
	/** A building with no enclosed scan yet protects its containers within this many blocks (Chebyshev) of its marker. */
	public static final int GUARD_FALLBACK_RADIUS = 16;

	// ---- guards (M18) ----
	public static final double GUARD_BASE_DAMAGE = 1.0;
	/** Max health by level 1..3 (M18 r3 owner design: a level 1 guard has the vanilla 20, more only from levelling; tunable for M26) and bonus melee damage. */
	public static final double[] GUARD_LEVEL_HEALTH = {20, 30, 40};
	public static final double[] GUARD_LEVEL_DAMAGE = {0, 1, 2};
	public static final int DAY_DUTY_START = 0;
	public static final int NIGHT_DUTY_START = 12000;
	public static final int GUARD_DUTY_TICKS = 12000;
	public static final int GUARD_OFF_TICKS = 1000;
	public static final int GUARD_SIGHT = 24;
	/**
	 * How far past the claim edge an on-duty guard follows a raider of the tracked raid. 32 reaches the distance at which
	 * vanilla still counts a raider (about 112 from the centre); 16 left those raiders holding the wave.
	 */
	public static final int GUARD_RAID_CHASE = 32;
	/** Path length while chasing. 32 ends at a wall; 48 is the villager's own required length and reaches a gate. */
	public static final int GUARD_CHASE_PATH = 48;
	public static final int GUARD_SELF_DEFENCE_RANGE = 8;
	public static final int GUARD_SCAN_TICKS = 10;
	public static final double GUARD_CHASE_SPEED = 0.6;
	public static final int GUARD_ATTACK_COOLDOWN = 20;
	public static final int GUARD_GIVE_UP_TICKS = 200;
	public static final double GUARD_WOUNDED_BELOW = 0.3;
	public static final double GUARD_HEALED_AT = 0.8;
	/** Food ration (M18 r3): nutrition points a guard carries, the level below which it refills, ticks per bite, health per point eaten. */
	public static final int GUARD_RATION_CAP = 12;
	public static final int GUARD_RATION_REFILL_BELOW = 6;
	public static final int GUARD_EAT_TICKS = 40;
	public static final double GUARD_HEAL_PER_POINT = 1.0;
	/** A guard falls back below this fraction of its health, to a guard with at least GUARD_ALLY_HEALTHY_AT, and fights again at GUARD_HEALED_AT. */
	public static final double GUARD_RETREAT_BELOW = 0.5;
	public static final double GUARD_ALLY_HEALTHY_AT = 0.7;
	/** A guard eats only with no hostile within this many blocks. */
	public static final int GUARD_EAT_SAFE_DISTANCE = 10;
	/** Day time at which a new guard's one training day ends (dusk), and the day time from which guards are not hired (night). */
	public static final int GUARD_TRAINING_END = 12000;
	public static final int GUARD_NO_HIRE_FROM = 12000;
	/** Sparring ticks (at speed 1.0) that make one SPAR unit (1 XP). */
	public static final int SPAR_TICKS_PER_XP = 40;
	public static final int GEAR_RECHECK_TICKS = 1200;
	/** Gear with less durability left than this fraction is left for repair (shared with M19a). */
	public static final double GEAR_MIN_DURABILITY = 0.1;
	/** The guard alarm (a hostile hurt a villager in the claim) stays up this long after the last attack or hostile that hunts a villager. */
	public static final int GUARD_ALARM_HOLD_TICKS = 600;
	/** #112: after a raid victory or a siege, sheltered workers celebrate at the bell this long (30 s) from when they get there. */
	public static final int CELEBRATE_TICKS = 600;
	/** #112: a worker that has not reached the bell this long after the threat ended gives up the celebration and goes back to its day. */
	public static final int CELEBRATE_WALK_TICKS = 1200;
	/** #112: at the bell, each tick a celebrating worker jumps with a chance of 1 in this (when on the ground), cheers 1 in this, and lets off a firework 1 in this under open sky. */
	public static final int CELEBRATE_JUMP_ONE_IN = 20;
	public static final int CELEBRATE_SOUND_ONE_IN = 100;
	public static final int CELEBRATE_FIREWORK_ONE_IN = 200;
	/** #19: one hostile raises or holds the alarm for at most this long (2 minutes), counted from when it first held it. A hit still raises it. */
	public static final int GUARD_ALARM_HOSTILE_CAP_TICKS = 2400;
	/** #19: a hostile's path to its villager is planned again after this long (or at once when its target changes). */
	public static final int GUARD_ALARM_PATH_RECHECK_TICKS = 100;
	/** #19: at most this many hostiles' paths are planned in one alarm refresh (every 20 ticks); the rest wait for the next. */
	public static final int GUARD_ALARM_PATHS_PER_REFRESH = 4;
	/** #19: a hostile not seen near a guard for this long is forgotten, so its cap starts afresh if it comes back. */
	public static final int GUARD_ALARM_FORGET_TICKS = 2400;
	/** #52 archers: a fight is kept between these distances from the target (closer: step back; farther: close in), and shots within this sight. */
	public static final double ARCHER_STANDOFF_MIN = 8.0;
	public static final double ARCHER_STANDOFF_MAX = 16.0;
	public static final int ARCHER_SIGHT = 24;
	/** #52: ticks between two shots (a skeleton on Normal shoots every 20 to 40), the arrow's speed and its spread (a skeleton's on Normal is 6; a trained archer aims better). */
	public static final int ARCHER_SHOT_TICKS = 30;
	public static final float ARCHER_ARROW_VELOCITY = 1.6F;
	public static final float ARCHER_ARROW_SPREAD = 2.0F;
	/** #52: extra arrow damage by level 1..3, like the melee bonus. */
	public static final double[] ARCHER_LEVEL_ARROW_DAMAGE = {0, 1, 2};
	/** #52: an archer stays this long at a Watchtower or lamp post it mans before it walks to the next. */
	public static final int ARCHER_MAN_TICKS = 1200;
	public static final int PATROL_DWELL_TICKS = 100;
	public static final int PATROL_SKIP_TICKS = 1200;

	// ---- gates (M18) ----
	/** A hostile mob within this many blocks of a closed gate keeps workers from opening it (an engaged guard may). */
	public static final int GATE_HOSTILE_RANGE = 8;
	/** A gate a villager opened stays open at least this long, and is closed at the latest after the longer limit (a safety net). */
	public static final int GATE_MIN_OPEN_TICKS = 5;
	public static final int GATE_MAX_OPEN_TICKS = 400;
	/** The keeper looks at the gates it opened every this many ticks. */
	public static final int GATE_KEEPER_TICKS = 5;

	// ---- builder and blueprints (M20) ----
	/**
	 * Work-clock units per action (clearing a cell, placing a block): 70 at speed 1.0 = one block per 3.5 seconds at level 1, 2.8 s at level 2,
	 * 2.3 s at level 3. Owner decision 2026-11-12 (M26): slower than the first 20 (one block a second); outside docs/M26-bounds.md's 10..30 on purpose.
	 */
	public static final double BUILD_TICKS_PER_BLOCK = 70;
	/** The builder acts on a cell within this distance (3D, feet to cell centre, no line of sight). */
	public static final double BUILD_REACH = 7.0;
	/** A fetch trip takes one stack's worth of materials ... */
	public static final double BUILDER_FETCH_LOAD = 1.0;
	/** ... or fills this many inventory slots. */
	public static final int BUILDER_FETCH_SLOTS = 4;
	/**
	 * The builder's crafting (docs/plans/blueprint-book-only.md). Work-clock units, like {@link #BUILD_TICKS_PER_BLOCK}: at speed 1.0 a craft
	 * at the crafting table takes 40 ticks (2 s), whatever the batch, and each item smelted takes the furnace's own 200 ticks. They scale with
	 * the builder's level the way a placed block does.
	 */
	public static final double BUILD_CRAFT_UNITS = 40;
	public static final double BUILD_SMELT_UNITS = 200;
	/** The most items one crafting order makes (a stack). */
	public static final int BUILD_CRAFT_MAX_ITEMS = 64;
	/** Inventory slots one order's raw materials and fuel may take, so the products fit beside them. */
	public static final int BUILD_CRAFT_SLOTS = 4;
	/** The builder crafts and smelts from within this distance of the station (the Cook's smoker stand is 1.6). */
	public static final double BUILD_STATION_REACH = 1.8;
	/** The build system re-works the reservations this often. */
	public static final int BUILD_REFRESH_TICKS = 100;
	/** Ticks a player waits between two blueprints taken from a Builder's Table. */
	public static final int BLUEPRINT_TAKE_COOLDOWN = 10;
	public static final int BUILD_BLOCKED_RETRY_TICKS = 100;
	public static final int BUILD_IN_THE_WAY_TICKS = 100;
	public static final int BUILD_UNREACHABLE_RETRY_TICKS = 600;
	// ---- defence blueprints (M21) ----
	/** The longest wall or gate line in one blueprint, in blocks. */
	public static final int MAX_WALL_LENGTH = 32;
	/** The shortest gate: a 3-wide opening needs a post on each side. */
	public static final int GATE_MIN_LENGTH = 5;
	/** Ticks between two checks that the recorded lamp posts and watchtowers still stand. */
	public static final int DEFENCE_REFRESH_TICKS = 200;
	/** Recorded defence sites per village. A site cap, not a wall-length cap (M25: 64 was too small for a ring). */
	public static final int MAX_DEFENCE_SITES = 128;
	/** Hit points of one cobblestone defence cell (M25). A crack stores damage 1..HP_STONE-1. */
	public static final int HP_STONE = 12;
	/** Hit points of one fence-gate defence cell (M25). Two vindicator hits open it. */
	public static final int HP_GATE = 8;
	/** Cracked cells plus breaches kept for one village. Past this, the least-damaged crack is dropped. */
	public static final int MAX_DAMAGED_CELLS = 4096;
	/** Creeper breach: the target cell and the one above or below it. The splash uses {@link #CREEPER_RADIUS}. */
	public static final int CREEPER_CORE_DAMAGE = 16;
	/** Splash radius of a breaching creeper, in blocks. A powered creeper uses the wider radius; the hole stays two cells. */
	public static final int CREEPER_RADIUS = 3;
	public static final int CREEPER_RADIUS_POWERED = 6;
	public static final int CRACK_RESEND_TICKS = 200;
	public static final int DAMAGE_FLUSH_TICKS = 200;
	/** Seen wall and gate cells before zombies are lured. One wall piece is not an enclosure. */
	public static final int LURE_MIN_WALL_CELLS = 150;
	public static final int MAX_LURED = 24;
	public static final int LURE_RADIUS = 112;
	public static final int LURE_REPATH_TICKS = 60;
	public static final int LURE_NIGHT_START = 13000;
	public static final int LURE_NIGHT_END = 23000;
	public static final int MAX_SIEGE_PATHS_PER_TICK = 2;
	public static final int CREEPER_SEEK_RADIUS = 24;
	public static final int SIEGE_GRACE_DAYS = 5;
	public static final int SIEGE_GAP_DAYS = 3;
	public static final int THREAT_REST_DAYS = 2;
	public static final int RAID_GRACE_DAYS = 7;
	public static final int RAID_GAP_DAYS = 5;
	public static final int RAID_LOADED_TICKS = 600;
	public static final int THREAT_PLAYER_RANGE = 96;
	public static final int RAID_ROLL_TICK = 1000;
	public static final int SIEGE_ROLL_TICK = 13000;
	/** The day tick at which a rolled siege spawns its first zombie. */
	public static final int SIEGE_SPAWN_TICK = 18000;
	public static final int PENDING_START_MIN = 2000;
	public static final int PENDING_START_MAX = 11000;
	public static final int EARLY_RAID_WAVES = 2;
	public static final int RAID_FULL_GUARDS = 4;
	public static final int REWARD_CAP = 40;
	public static final int SIEGE_SPAWN_MIN = 32;
	public static final int SIEGE_SPAWN_PAD = 12;
	public static final int BREACH_NOTICE_TICKS = 1200;
	/**
	 * #107: a chunk the siege or the raid ring loads is held by a ticket that runs out this many loaded ticks after its last refresh,
	 * so a hold the code forgets to let go still ends. Never saved with the world.
	 */
	public static final int THREAT_CHUNK_TICKET_TICKS = 1200;
	/** How often a held threat chunk's ticket is refreshed while it is still needed. Well under {@link #THREAT_CHUNK_TICKET_TICKS}. */
	public static final int THREAT_CHUNK_REFRESH_TICKS = 200;
	// ---- raid and siege warnings (owner, 2026-11-11) ----
	/** Chat warnings spread over this many ticks before a pending raid or siege starts. A raid is only rolled at {@link #RAID_ROLL_TICK}, so its window can be shorter. */
	public static final int WARNING_LEAD_TICKS = 6000;
	/** A title is on screen this long (ticks): fade in, stay, fade out. */
	public static final int THREAT_TITLE_FADE_IN = 10;
	public static final int THREAT_TITLE_STAY = 70;
	public static final int THREAT_TITLE_FADE_OUT = 20;
	// ---- stuck raiders: the only removal of a raider that is allowed (owner, 2026-11-11) ----
	/** No progress toward the village for this long, with nobody near, makes a raider glow. */
	public static final int STUCK_RAIDER_TICKS = 12000;
	/** A glowing raider that is still stuck this much later flees (is removed with a smoke puff). */
	public static final int STUCK_FLEE_GRACE_TICKS = 1200;
	/** A villager, guard, golem or player this close means the raider is not hiding. */
	public static final double STUCK_HELPER_RANGE = 16.0;
	/** Getting this much closer to the Heart (blocks) counts as progress. */
	public static final double STUCK_PROGRESS_BLOCKS = 2.0;
	/** A raider that hurt or was hurt this recently is fighting. */
	public static final int STUCK_COMBAT_TICKS = 600;
	public static final int STUCK_CHECK_TICKS = 20;
	/** How often unhired villagers are told to keep hiding while a raid or siege lasts. */
	public static final int SHELTER_ENFORCE_TICKS = 10;
	/** The builder repairs a breach before it starts a new build. */
	public static final boolean REPAIR_BEFORE_BUILDS = true;
	// ---- farmer (M10) ----
	/** Crops within this many blocks (xz, Euclidean) of the Farmhouse composter, and within +-FARM_DY in y. */
	public static final int FARM_RADIUS = 24;
	public static final int FARM_DY = 8;
	/** The farmer works a cell from this close (3D, to the bottom centre of the crop cell). */
	public static final double FARM_REACH = 3.0;
	/** Work units (ticks at multiplier 1.0) per action. */
	public static final double FARM_TICKS_HARVEST = 20;
	public static final double FARM_TICKS_PLANT = 10;
	public static final double FARM_TICKS_BONEMEAL = 20;
	public static final double FARM_TICKS_COMPOST = 10;
	/**
	 * Seeds, carrots and potatoes of each kind the farmer keeps for replanting (Kees, 2026-12-05: 16 of each, not a stack). The rest goes to
	 * Storage with the harvest; surplus seeds are composted only when there is nothing to harvest, collect or plant.
	 */
	public static final int SEED_RESERVE = 16;
	/** During work the farmer walks to Storage only when every dumpable crop they carry is at least this many, or one is a full stack. */
	public static final int FARM_STORAGE_MIN = 32;
	/** A full stack: one dumpable crop this large sends the farmer to Storage with everything; a seed stack this large is stashed in the Farmhouse chest. */
	public static final int FARM_STACK = 64;
	/** The farmer walks to the composter once this many seeds are surplus. */
	public static final int COMPOST_BATCH = 8;
	/** Work speed with a hoe in the Farmhouse chest (any tier); without one it is 1.0. */
	public static final double HOE_BONUS = 1.25;
	/** Food points every worker keeps for itself (bread 4, potato/carrot/beetroot 1): vanilla's breeding threshold. */
	public static final int WORKER_FOOD_KEEP = 12;
	/** Block reads per server tick for discovering farmland, and for re-reading indexed cells. */
	public static final int FIELD_SWEEP_READS_PER_TICK = 2048;
	public static final int FIELD_REFRESH_READS_PER_TICK = 512;
	/** A complete field sweep is repeated after this many ticks (new farmland). */
	public static final int FIELD_INDEX_TTL = 1200;
	/** Farm cells beyond this many per Farmhouse are ignored (nearest to a composter first). */
	public static final int MAX_FIELD_CELLS = 4096;

	// ---- the Tavern (#116) -----------------------------------------------------------------------------
	/** A tavern's floor and tables (a wooden fence with a pressure plate on it); it also needs a note block, a jukebox and a light. */
	public static final int TAVERN_MIN_FLOOR = 16;
	public static final int TAVERN_MIN_TABLES = 2;
	/** Each hired worker rolls once a day (its id and the day): this share spends the evening at the tavern, the rest go home (Kees: 75 / 25). */
	public static final double TAVERN_GO_CHANCE = 0.75;
	/** With a tavern the bell meeting ends here; tavern-goers walk to the tavern, home-goers go home (DESIGN section 4). */
	public static final int TAVERN_MEET_END = 10000;
	/** Tavern-goers leave the tavern for home and bed at this day time (Kees). */
	public static final int TAVERN_LEAVE = 13000;
	/** Villagers stand at the four sides of a table; extra goers mill about in the room. */
	public static final int TAVERN_SPOTS_PER_TABLE = 4;
	/** One night in this many a random tavern-goer plays the note block; every other night the jukebox plays Stal. */
	public static final int TAVERN_PERFORMER_NIGHTS = 3;
	/** The performer plays from here until {@link #TAVERN_LEAVE}; the jukebox is quiet meanwhile. */
	public static final int TAVERN_PERFORM_START = 11300;
	/** Ticks between two notes of a tune at the note block. */
	public static final int TAVERN_NOTE_TICKS = 5;
	/** How long a goer shows eating at the tavern at dinner (a few seconds). */
	public static final int TAVERN_EAT_TICKS = 60;
	/** A listener hops about one try in this many each tick while someone plays. */
	public static final int TAVERN_HOP_CHANCE = 120;
	/** A worker who ate dinner at the tavern is Cheerful the next morning: work speed x this from {@link #CHEERFUL_START} until {@link #CHEERFUL_END}. */
	public static final double CHEERFUL_SPEED = 1.25;
	public static final int CHEERFUL_START = 1000;
	public static final int CHEERFUL_END = 6000;

	// ---- food, dinner and needs (M11) ----
	/** The whole village eats at this day time (DESIGN section 6). */
	public static final int DINNER_TICK = 11000;
	/** Nutrition a villager needs at dinner to count as fed: an adult 10, a baby half. */
	public static final int ADULT_NUTRITION = 10;
	public static final int CHILD_NUTRITION = 5;
	/** Work speed after 0, 1 and 2+ missed dinners (index = min(hungryDays, 2)). */
	public static final double[] HUNGER_SPEED = {1.0, 0.5, 0.0};
	/** Work speed of a worker without a bed in a valid House. */
	public static final double UNHOUSED_SPEED = 0.75;
	/** Housing is re-read (and workers re-homed) this often. */
	public static final int NEEDS_REFRESH_TICKS = 100;
	/** Items the village never eats (harmful, teleporting, or a player's valuables). Must equal the item tag villageheart:not_village_food (asserted by a test). */
	public static final java.util.Set<String> FOOD_NEVER_EAT = java.util.Set.of(
			"minecraft:rotten_flesh", "minecraft:spider_eye", "minecraft:poisonous_potato", "minecraft:pufferfish",
			"minecraft:suspicious_stew", "minecraft:chorus_fruit", "minecraft:golden_apple", "minecraft:enchanted_golden_apple",
			"minecraft:golden_carrot");
	/** Food a Cook (M13) turns into something better: eaten only after every prepared food. */
	public static final java.util.Set<String> FOOD_RAW = java.util.Set.of(
			"minecraft:beef", "minecraft:porkchop", "minecraft:chicken", "minecraft:mutton", "minecraft:rabbit", "minecraft:cod",
			"minecraft:salmon", "minecraft:potato");

	// ---- M16: Miner + Mineshaft ---------------------------------------------------------------------

	/** Work units one haul costs; a stone pickaxe at level 1 earns 2.0 per tick, so a haul is 2000 ticks (anchored on stone; wood 4000) (2 in-game hours) underground. */
	public static final double MINER_HAUL_UNITS = 4000;
	/** An underground miner is stepped every this many ticks. */
	public static final int MINER_STEP_TICKS = 20;
	/** Durability a pickaxe loses per completed haul. */
	public static final int MINER_WEAR_PER_HAUL = 10;
	/** No new descent from this day time on (less than 600 work ticks are left). */
	public static final int MINER_LAST_DESCENT = WORK_END - 600;
	/** After a shaft turned out unreachable the miner waits this long before it tries again. */
	public static final int MINER_RETRY_TICKS = 600;
	/** Underground steps in a row with an unreadable pickaxe chest (or an unknown depth with a haul due) before the miner comes up. */
	public static final int MINER_UNKNOWN_LIMIT = 60;
	/** A miner farther than this from the shaft marker walks to its stonecutter first (WalkTo plans at most 48 blocks). */
	public static final int MINER_FAR_FROM_SHAFT = 40;
	/** Arrived at the shaft entrance when this close; also when the pathfinder can get no nearer and the miner is within SHAFT_ENTRY_CLOSEST. */
	public static final double SHAFT_ENTRY_REACH = 2.5;
	public static final double SHAFT_ENTRY_CLOSEST = 5.0;
	/** Depth bands of the haul tables by the shaft's deepest Y: HIGH from 40, MID from 0, DEEP below. */
	public static final int BAND_HIGH_MIN_Y = 40;
	public static final int BAND_MID_MIN_Y = 0;


	// ---- self-made tools (M19a) ---------------------------------------------------------------------------------------------
	/** Work ticks at level 1 to make a tool yourself, per CraftTier (tunable; never indexed by ordinal). */
	public static final int SELF_WOODEN_TICKS = 1200, SELF_STONE_TICKS = 2400; // halved (Kees, 2026-12-16, #38)
	/** A tool is worn when less than this share of its durability is left (tunable). */
	/** The cancel check of every saved self-craft runs this often. */
	public static final int SELF_CANCEL_CHECK_TICKS = 100;
	/** Progress of a self-craft is saved this often. */
	public static final int SELF_CRAFT_SAVE_TICKS = 200;
	/** Swing, sound and particles every this many ticks of progress. */
	public static final int SELF_CRAFT_HIT_TICKS = 100;
	/** No fetch starts after this day time: it could not be committed and finished today. */
	public static final int SELF_CRAFT_LAST_FETCH = WORK_END - 300;
	/** With a smith serving, a MISSING required slot with no order for this many work ticks may be self-crafted. */
	public static final int SELF_CRAFT_FALLBACK_TICKS = 3000;
	/** Reservations of a self-craft fetch are released if the worker has not ticked for this long (unloaded, not a walk cap). */
	public static final int SELF_FETCH_TIMEOUT = 600;
	/** A building that stays registered but invalid this many work days refunds its self-crafts. */
	public static final int SELF_CRAFT_INVALID_REFUND_DAYS = 3;
	// ---- end self-made tools ----

	// ---- M12: treasury and wages ---------------------------------------------------------------------

	/** The wage run happens when the day index changes (day time 0, the first tick of a day). */
	public static final int WAGE_TICK = 0;
	/** Emeralds paid per day by worker level 1, 2, 3 (tunable). Read through {@link #wageForLevel}. */
	private static final int[] WAGES = {1, 1, 2};
	/** The most emeralds one Withdraw action takes out. */
	public static final int MAX_WITHDRAW = 64;
	/** The treasury never holds more than this (a release drops it as item entities, one per 64). */
	public static final int MAX_TREASURY = 100_000;

	/** The daily wage of a worker of this level; a level below 1 reads as 1 and above 3 as 3. */
	public static int wageForLevel(int level) { return WAGES[Math.max(1, Math.min(level, WAGES.length)) - 1]; }

	// ---- M13: Cook + Kitchen --------------------------------------------------------------------------

	/** Work-clock cost of one output item: 1000 ticks per in-game hour / 8 items per hour (DESIGN 5.5) at speed 1.0. */
	public static final double COOK_TICKS_PER_ITEM = 125;
	/** Most output items one batch makes. */
	public static final int COOK_BATCH = 8;
	/** The cook starts no work that ends later than this day time (it must hand the food to Storage before dinner at 11000). */
	public static final int COOK_DONE_BY = WORK_END - 500;
	/** The cook works at its smoker from this close (3D). */
	public static final double COOK_REACH = 2.0;
	/** Ticks the cook stands at the crafting table before a CRAFT batch. */
	public static final int COOK_PREP_TICKS = 20;
	/** Ticks of slack added to the walk estimate of a batch. */
	public static final int COOK_WALK_SLACK = 100;
	/** Estimated ticks per block of straight distance walked (batch planning only). */
	public static final int COOK_WALK_TICKS_PER_BLOCK = 10;
	/** Most (key, Storage) stops of one fetch. */
	public static final int COOK_MAX_STOPS = 6;
	/** Fuel kinds in the order they are burnt: charcoal and coal before logs (building wood is protected). */
	public static final java.util.List<String> COOK_FUEL_ORDER = java.util.List.of("minecraft:charcoal", "minecraft:coal");

	// ---- M22: market ---------------------------------------------------------------------------------

	/** Work units a sale costs (600 ticks at speed 1.0, 480 at level 2, 400 at level 3). */
	public static final double MERCHANT_SALE_UNITS = 600;
	/** Emeralds a merchant (or its stall) may earn per day by level 1, 2, 3. Read through {@link #merchantDailyCap}. */
	private static final int[] MERCHANT_DAILY_CAP = {16, 20, 24};
	/** Emeralds the whole village's market earns per day, however many stalls (orchestrator decision, tunable in M26). */
	public static final int MARKET_VILLAGE_DAILY_CAP = 32;
	public static final int FOOD_RESERVE_DAYS = 3, ITEM_RESERVE = 64;
	public static final int MAX_FOOD_RESERVE_DAYS = 30, MAX_ITEM_RESERVE = 1024;
	public static final int FOOD_RESERVE_STEP = 1, ITEM_RESERVE_STEP = 16;
	/** The market's shared view of the stockpile lives this many ticks; the population count lives longer. */
	public static final int MARKET_VIEW_TTL = 20, MARKET_CENSUS_TTL = 100;
	/** WORK ticks in a row away from the stall before the merchant reports that it cannot reach it. */
	public static final int MERCHANT_STALL_PATIENCE = 600;

	public static int merchantDailyCap(int level) { return MERCHANT_DAILY_CAP[Math.max(1, Math.min(level, MERCHANT_DAILY_CAP.length)) - 1]; }

	// ---- Caravans (#91, all first guesses for playtest) ----------------------------------------------

	/** A made item is worth its ingredients times (1 + this). Packing 2x2 or 3x3 of one item gets no bonus. */
	public static final double CARAVAN_CRAFT_BONUS = 0.10;
	/** Smelting adds the value of one coal divided by this (a coal smelts 8 items). */
	public static final double CARAVAN_SMELTS_PER_COAL = 8;
	/** Most relaxation passes of the recipe valuer (recipe chains are never this deep). */
	public static final int CARAVAN_VALUE_PASSES = 32;
	/** Exchange fee on sales by merchant level 1, 2, 3 (the best level in the caravan). Read through {@link #caravanFee}. */
	private static final double[] CARAVAN_FEE = {0.02, 0.015, 0.01};
	/**
	 * Market depth: trading this many emeralds' worth of one item moves its price by a factor e (per-item steps clamped to 1/16 .. 1/2048).
	 * The village's pressure is clamped to +-{@link #CARAVAN_PRESSURE_MAX} (0.22x .. 4.5x) and keeps this share each day.
	 */
	public static final double CARAVAN_MARKET_DEPTH_EMERALDS = 32, CARAVAN_MARKET_DEPTH_MIN = 16, CARAVAN_MARKET_DEPTH_MAX = 2048;
	public static final double CARAVAN_PRESSURE_MAX = 1.5, CARAVAN_PRESSURE_FADE = 0.7, CARAVAN_PRESSURE_FORGET = 0.001;
	/** Rival-town events per cycle, and the price factor of a glut (a sale) or a shortage. */
	public static final int CARAVAN_EVENTS_MIN = 2, CARAVAN_EVENTS_MAX = 4;
	public static final double CARAVAN_GLUT_MIN = 0.6, CARAVAN_GLUT_MAX = 0.8, CARAVAN_SHORTAGE_MIN = 1.3, CARAVAN_SHORTAGE_MAX = 1.6;
	/** Pressure at which an item is tagged Flooded or In demand; a price change under this share shows no arrow. */
	public static final double CARAVAN_TAG_PRESSURE = 0.15, CARAVAN_ARROW_TOLERANCE = 0.02;

	/** Rival towns per cycle, goods each (plus this many per merchant level above 1), and what one listing is worth in emeralds. */
	public static final int CARAVAN_TOWNS_MIN = 4, CARAVAN_TOWNS_MAX = 6, CARAVAN_GOODS_MIN = 6, CARAVAN_GOODS_MAX = 12, CARAVAN_GOODS_PER_LEVEL = 1;
	public static final double CARAVAN_LISTING_EMERALDS_MIN = 3, CARAVAN_LISTING_EMERALDS_MAX = 16;

	/** Days the caravan is away; it is back on the morning of the next day, which is the next prep day (a 4-day cycle). */
	public static final int CARAVAN_TRIP_DAYS = 3;
	/** Stacks one merchant's caravan chest carries per trip (one chest). */
	public static final int CARAVAN_SLOTS_PER_MERCHANT = 27;
	/** The leaving spot is this many blocks past the claim edge; a walker within the reach of it leaves; one that cannot get there leaves after the ticks. */
	public static final int CARAVAN_LEAVE_DISTANCE = 50, CARAVAN_LEAVE_TICKS = 2400;
	public static final double CARAVAN_LEAVE_REACH = 4;
	/** The share of unguarded trips that are robbed. */
	public static final double CARAVAN_ROB_CHANCE = 0.25;

	public static double caravanFee(int level) { return CARAVAN_FEE[Math.max(1, Math.min(level, CARAVAN_FEE.length)) - 1]; }

	// ---- Caravan contracts (#91 phase 2, first guesses for playtest) -----------------------------------

	/** Contracts the towns offer at each return, and how many the village may have accepted at once. */
	public static final int CARAVAN_CONTRACT_OFFERS = 3, CARAVAN_CONTRACTS_ACCEPTED_MAX = 2;
	/** An offered contract is due on the caravan this many trips ahead (the next caravan is 1 ahead). */
	public static final int CARAVAN_CONTRACT_AHEAD_MIN = 2, CARAVAN_CONTRACT_AHEAD_MAX = 3;
	/** Reward = the goods' value at today's price x this, by difficulty: easy (Hamlet), medium (Village), hard (Town). */
	private static final double[] CARAVAN_CONTRACT_REWARD = {1.5, 2.0, 2.5};
	/** Goods per contract, and what each good is worth in emeralds, by difficulty. */
	private static final int[] CARAVAN_CONTRACT_GOODS_MIN = {1, 2, 2}, CARAVAN_CONTRACT_GOODS_MAX = {2, 3, 4};
	private static final double[] CARAVAN_CONTRACT_GOOD_EMERALDS_MIN = {4, 8, 12}, CARAVAN_CONTRACT_GOOD_EMERALDS_MAX = {10, 16, 24};
	/** One good of a contract is at most this many stacks. */
	public static final int CARAVAN_CONTRACT_MAX_STACKS = 2;
	/** The obscure blocks a Town's hard contracts ask for are worth at most this many emeralds each (so a contract asks a few of them). */
	public static final double CARAVAN_CONTRACT_OBSCURE_VALUE_MAX = 4;
	/** Part delivered: this share of the reward rate for the share delivered. Nothing delivered: a charge of this share of the reward. */
	public static final double CARAVAN_CONTRACT_PART_RATE = 0.5, CARAVAN_CONTRACT_MISS_CHARGE = 0.25;
	/** Posted contracts (the village asks the towns): at most this many at once, due at most this many caravans ahead. */
	public static final int CARAVAN_POSTED_MAX = 3, CARAVAN_POSTED_AHEAD_MAX = 3;
	/**
	 * A posted contract below today's price fills (offer / price)^this of what is open per caravan (half price: a quarter). Rare goods (the
	 * Town-tier trade goods) need this times today's price to fill in full.
	 */
	public static final double CARAVAN_POSTED_FILL_EXPONENT = 2, CARAVAN_POSTED_RARE_PREMIUM = 1.5;

	private static int tierIndex(int difficulty, int len) { return Math.max(0, Math.min(difficulty, len - 1)); }

	public static double contractReward(int difficulty) { return CARAVAN_CONTRACT_REWARD[tierIndex(difficulty, CARAVAN_CONTRACT_REWARD.length)]; }

	public static int contractGoodsMin(int difficulty) { return CARAVAN_CONTRACT_GOODS_MIN[tierIndex(difficulty, CARAVAN_CONTRACT_GOODS_MIN.length)]; }

	public static int contractGoodsMax(int difficulty) { return CARAVAN_CONTRACT_GOODS_MAX[tierIndex(difficulty, CARAVAN_CONTRACT_GOODS_MAX.length)]; }

	public static double contractGoodEmeraldsMin(int difficulty) {
		return CARAVAN_CONTRACT_GOOD_EMERALDS_MIN[tierIndex(difficulty, CARAVAN_CONTRACT_GOOD_EMERALDS_MIN.length)];
	}

	public static double contractGoodEmeraldsMax(int difficulty) {
		return CARAVAN_CONTRACT_GOOD_EMERALDS_MAX[tierIndex(difficulty, CARAVAN_CONTRACT_GOOD_EMERALDS_MAX.length)];
	}

	// ---- M19: Blacksmith / Smithy (all tunable) ------------------------------------------------------

	/** Blast-furnace ticks per ingot at level 1 (vanilla blasting cooking time). */
	public static final int SMITH_SMELT_TICKS = 100;
	/** Smith tool craft ticks at level 1, by tier. Not an array: leather sits between stone and copper in the enum, so never index by ordinal. */
	public static final int SMITH_TOOL_WOODEN = 600, SMITH_TOOL_STONE = 1200, SMITH_TOOL_COPPER = 1800, SMITH_TOOL_IRON = 2400, SMITH_TOOL_DIAMOND = 4800;
	/** Smith armour craft ticks at level 1, per piece. */
	public static final int SMITH_ARMOUR_LEATHER = 600, SMITH_ARMOUR_COPPER = 1800, SMITH_ARMOUR_IRON = 2400, SMITH_ARMOUR_DIAMOND = 4800;
	public static final int SMITH_STICK_TICKS = 20;
	public static final int SMITH_REPAIR_TICKS = 100;
	public static final int SMITH_BATCH = 8;
	/** A smelt batch or a repair must be able to finish by this day time (same offset as the cook). */
	public static final int SMITH_DONE_BY = WORK_END - 500;
	/** Heat the smith leaves in the stockpile while a cook is hired (2 coal). */
	public static final int SMITH_FUEL_RESERVE = 3200;
	public static final int SMITH_REPAIR_CARRY = 4;
	/** Diamonds that must remain after a diamond craft. Set high to forbid diamond gear. */
	public static final int SMITH_DIAMOND_RESERVE = 5;
	public static final int SMITH_CANCEL_CHECK_TICKS = 100;
	public static final int SMITH_ORPHAN_TICKS = 2000;
	public static final int SMITH_DELIVERY_BACKOFF = 1200;
	public static final int SMITH_XP_TICKS = 300;
	public static final int SMITH_CRAFT_SAVE_TICKS = 200;
	/** Added to the craft time when the smith decides a tool is worn (delivery allowance). */
	public static final int SMITH_DELIVERY_LEAD = 600;
	/** Charcoal, then coal; logs follow by id, the same order the cook uses. */
	public static final java.util.List<String> FUEL_ORDER = COOK_FUEL_ORDER;

	public static final int GOLEM_INGOTS = 36;
	public static final int GOLEM_BUILD_TICKS = 8000;
	/** No new golem build starts after this day time. */
	public static final int GOLEM_LAST_START = WORK_END - 2000;
	public static final int GOLEM_HAMMER_TICKS = 400;
	public static final int GOLEM_VILLAGERS_PER = 5;
	public static final double GOLEM_REPAIR_BELOW = 0.5;
	public static final int GOLEM_REPAIR_MIN_MISSING = 10;
	public static final int GOLEM_HEAL_PER_INGOT = 25;
	public static final int GOLEM_REPAIR_TICKS = 40;
	public static final double GOLEM_REPAIR_REACH = 3.0;
	public static final double GOLEM_WAIT_RADIUS = 1.5;
	public static final int GOLEM_WAIT_TIMEOUT = 1800;
	public static final int GOLEM_REPAIR_COOLDOWN = 1200;

	// ---- M23: population growth ----
	/** The stockpile must hold at least this many food days (adults 10, babies 5 a day) before a baby is licensed. Tunable. */
	public static final double GROWTH_MIN_FOOD_DAYS = 3.0;
	/** Licensed parents closer than this (blocks) and in sight of each other are seeded. Tunable. */
	public static final double COURTSHIP_SEED_DISTANCE = 4.0;
	/** Ticks of idle time that must still be left in both parents' IDLE window when a licensed pair is seeded (a make-love run is at most 325). */
	public static final int COURTSHIP_MARGIN = 400;
	/** Ticks of window time a licensed pair gets to meet before the licence lapses (CANNOT_MEET). */
	public static final int COURTSHIP_APPROACH_TICKS = 400;
	/** A licensed pair is seeded at most this often a day. */
	public static final int COURTSHIP_MAX_SEEDS = 3;
	/** A pair that could not meet is skipped for this many days while another pair exists. */
	public static final int FAILED_PAIR_DAYS = 3;

	// ---- #132: villager lives (traits, relationships, life story) ----
	/** Trait work speed factors (they multiply with the others in {@code Needs.speed}). */
	public static final double TRAIT_HARD_WORKER_SPEED = 1.10;
	public static final double TRAIT_LAZY_SPEED = 0.90;
	/** Quick Learner's job XP factor. */
	public static final double TRAIT_QUICK_LEARNER_XP = 1.25;
	/** Early Riser starts work this many ticks before {@link #WORK_START}, Night Owl this many after. */
	public static final int TRAIT_SHIFT_OFFSET = 500;
	/** An Early Riser leaves the Tavern at this day time (everyone else at {@link #TAVERN_LEAVE}). */
	public static final int TRAIT_EARLY_TAVERN_LEAVE = 12000;
	/** A Night Owl guard's damage factor on the night shift; a Brave guard's always. */
	public static final double TRAIT_NIGHT_OWL_DAMAGE = 1.10;
	public static final double TRAIT_BRAVE_DAMAGE = 1.10;
	/** Food factors: Glutton eats more, Light Eater less. */
	public static final double TRAIT_GLUTTON_FOOD = 1.2;
	public static final double TRAIT_LIGHT_EATER_FOOD = 0.8;
	/** Sturdy's extra max health (half-hearts). */
	public static final double TRAIT_STURDY_HEALTH = 4;
	/** Health fraction under which a wounded guard falls back: Brave later, Timid sooner (everyone else {@link #GUARD_RETREAT_BELOW}). */
	public static final double TRAIT_BRAVE_RETREAT_BELOW = 0.3;
	public static final double TRAIT_TIMID_RETREAT_BELOW = 0.7;
	/** Timid's walk speed factor on the way to shelter. */
	public static final double TRAIT_TIMID_SHELTER_SPEED = 1.15;
	/** Greeting chance factors: Chatty, Shy. */
	public static final double TRAIT_CHATTY_GREET = 2.0;
	public static final double TRAIT_SHY_GREET = 0.5;
	/** How fast relationships build: Chatty, Shy. */
	public static final double TRAIT_CHATTY_FRIENDSHIP = 1.5;
	public static final double TRAIT_SHY_FRIENDSHIP = 0.5;
	/** The Tavern chance of a Social villager (every night) and a Homebody (1 night in 4). */
	public static final double TRAIT_SOCIAL_TAVERN = 1.0;
	public static final double TRAIT_HOMEBODY_TAVERN = 0.25;
	/** Relationship events, in whole points before the Chatty/Shy factors. */
	public static final int RELATION_GREETING = 1;
	public static final int RELATION_BELL_CHAT = 2;
	public static final int RELATION_TAVERN_TABLE = 2;
	public static final int RELATION_WORKED_TOGETHER = 1;
	public static final int RELATION_RAID_TOGETHER = 5;
	/** About 1 pair in this many is a personality clash (fixed for life: their events count against them). */
	public static final int RELATION_CLASH_ONE_IN = 6;
	/** With no events a score moves 1 point toward 0 every this many days. */
	public static final int RELATION_FADE_DAYS = 2;
	/** A friend at this score or more; a dislike at this or less. */
	public static final int RELATION_FRIEND = 30;
	public static final int RELATION_DISLIKE = -30;
	/** Parent and child start here (and fade back toward it). */
	public static final int RELATION_FAMILY_START = 40;
	/** Team work speed: each liked coworker in the same building, its cap; each disliked one, its cap. */
	public static final double TEAM_LIKED_EACH = 0.05;
	public static final double TEAM_LIKED_CAP = 0.10;
	public static final double TEAM_DISLIKED_EACH = 0.10;
	public static final double TEAM_DISLIKED_CAP = 0.20;
	/** Life story entries kept per villager ("born" and "was here when the Heart was placed" always stay). */
	public static final int STORY_MAX = 40;
	/** Dead villagers the Population tab remembers. */
	public static final int REMEMBERED_MAX = 32;
	/** Villagers in the book; when it is full the one unseen the longest goes. */
	public static final int PEOPLE_MAX = 300;
	/** Pairs with a score; when full the weakest goes. */
	public static final int BONDS_MAX = 6000;
	/** How often (ticks) the people system looks for new villagers and their names. */
	public static final int PEOPLE_CENSUS_TICKS = 100;

	// ---- village appeal (#134) ------------------------------------------------------------------------
	/** Points of each House part (light, space, decoration, windows): four parts make 100. */
	public static final int APPEAL_PART_POINTS = 25;
	/** A floor cell (or a road cell outdoors) is lit at this block light or more. Block light only, so day and night score the same. */
	public static final int APPEAL_LIT_LEVEL = 8;
	/** Space: floor cells per bed at or below this give no points... */
	public static final int APPEAL_SPACE_NONE_PER_BED = 4;
	/** ...and at or above this full points, linear in between. */
	public static final int APPEAL_SPACE_FULL_PER_BED = 12;
	/** Decoration gives {@code 25 x (1 - falloff^items)}: about 4 for one item, 14 for five, 20 for ten, 24 for twenty. */
	public static final double APPEAL_DECOR_FALLOFF = 0.85;
	/** Windows: full points at one window block per this many floor cells (rounded up)... */
	public static final int APPEAL_FLOOR_PER_WINDOW = 8;
	/** ...and never fewer than this many. */
	public static final int APPEAL_WINDOWS_MIN = 2;
	/** The village's score: this share is the Houses' average, the rest is the outdoors. */
	public static final double APPEAL_HOUSES_SHARE = 0.6;
	/** Flowers and trees count within this many blocks of a road or path cell. */
	public static final int APPEAL_GREENERY_REACH = 4;
	/** Flowers and trees give {@code 100 x (1 - falloff^n)} for the outdoor part: about 40 for ten, 79 for thirty, 95 for sixty. */
	public static final double APPEAL_GREENERY_FALLOFF = 0.95;
	/** Where Plain, Cosy, Lovely and Splendid start (below the first: Bleak). */
	public static final int[] APPEAL_BAND_FROM = {20, 40, 60, 80};
	/** A House's hint names a part only when it misses at least this many points. */
	public static final double APPEAL_HINT_MIN_MISSING = 1.0;
	/** The dawn survey of the outdoors reads this many walk map pieces (16 x 16 columns) a tick. */
	public static final int APPEAL_SURVEY_PIECES_PER_TICK = 2;
	/** ...then follows this many road cells a tick to find the buildings a road joins (the Guide's rule, {@code RoadLinks})... */
	public static final int APPEAL_SURVEY_ROAD_CELLS_PER_TICK = 2000;
	/** ...at most this many road cells from one building (as the Guide's "lay a path" step)... */
	public static final int APPEAL_ROAD_MAX_CELLS = 20_000;
	/** ...then checks this many flowers and trees a tick for a road nearby. */
	public static final int APPEAL_SURVEY_GREENERY_PER_TICK = 256;
	/** A tree trunk is looked for this many blocks along each side of a ground cell (low leaves leave no cell right beside a trunk). */
	public static final int APPEAL_TREE_LOOK = 4;
	/** A tree is a log with leaves beside its trunk or on top, looked for up to this many logs up. */
	public static final int APPEAL_TREE_TRUNK_MAX = 16;
	/** #139: the village keeps the rows of its last this many recorded dawns for the Charts bookmark. */
	public static final int HISTORY_DAYS = 120;
	/** The Charts bookmark's short and middle range, in recorded days; the third shows everything kept. */
	public static final int HISTORY_RANGE_SHORT = 7, HISTORY_RANGE_MIDDLE = 30;
	/** #162, villagers talk: a villager speaks to a player this many blocks away or nearer, in plain sight. */
	public static final double TALK_RANGE = 5.0;
	/** A line is sent to (and heard by) the players within this many blocks; two villagers have a conversation only with a player this near. */
	public static final double TALK_HEAR_RANGE = 24.0;
	/** A player is spoken to about once in this many ticks (a minute), a quarter more or less... */
	public static final int TALK_PLAYER_GAP = 1200;
	public static final double TALK_PLAYER_GAP_SPREAD = 0.25;
	/** ...in a raid or a siege, and while a won one is celebrated, once in this many ticks; and when it walks into a villager, at most once in this many. */
	public static final int TALK_RAID_GAP = 200;
	public static final int TALK_SHOVED_GAP = 100;
	/** One villager speaks at most once in this many ticks (not counted in a raid or when shoved). */
	public static final int TALK_VILLAGER_GAP = 2400;
	/** A player never hears two lines at once from villagers this many blocks away or nearer. */
	public static final double TALK_ALONE_RANGE = 16.0;
	/** A player hears a conversation of two villagers at most once in this many ticks. */
	public static final int TALK_CHAT_GAP = 2400;
	/** Ticks between two parts of a conversation, and the longest the two stand still for one. */
	public static final int TALK_CHAT_PAUSE = 8;
	public static final int TALK_CHAT_MAX = 260;
	/** The setting Quiet makes a player's gaps this many times longer, Lots this many times shorter. */
	public static final int TALK_SETTING_FACTOR = 3;
	/** A player walks into a villager when it moves toward it this many blocks a tick or more (walking is 0.22, sneaking 0.07)... */
	public static final double TALK_SHOVE_SPEED = 0.1;
	/** ...and no more than this in all: a teleport is no shove. */
	public static final double TALK_SHOVE_SPEED_MAX = 1.5;
	/** The players are looked round for a villager to speak every this many ticks. */
	public static final int TALK_SCAN_TICKS = 5;

	// ---- #133: mood (0 to 100). Kees approved these numbers on 2026-12-30 (docs/plans/mood.md): do not change them without him.

	/** Everyone's mood starts here, and the reasons' points are added to it for the target. */
	public static final int MOOD_START = 50;
	public static final int MOOD_MAX = 100;
	/** Each dawn mood moves one part in this many of the way to its target (at least a point). */
	public static final int MOOD_STEP_PART = 3;
	/** Where Unhappy, Content, Happy and Joyful start (below the first: Miserable). */
	public static final int[] MOOD_BAND_FROM = {20, 40, 60, 80};
	/** Work speed per band, Miserable to Joyful. */
	public static final double[] MOOD_SPEED = {0.90, 0.95, 1.00, 1.05, 1.10};
	public static final int MOOD_COOKED_DINNER = 5;
	/** This many different foods in the last {@link #MOOD_FOOD_DINNERS} dinners give {@link #MOOD_VARIED_FOOD}. */
	public static final int MOOD_VARIED_FOODS = 3;
	public static final int MOOD_FOOD_DINNERS = 3;
	public static final int MOOD_VARIED_FOOD = 10;
	/** One missed dinner, and two or more in a row. */
	public static final int MOOD_MISSED_ONE = -15, MOOD_MISSED_MORE = -30;
	/** A House with this appeal changes nothing; up to 100 it gives up to {@link #MOOD_HOUSE_BEST}, down to 0 up to {@link #MOOD_HOUSE_WORST}, linear. */
	public static final int MOOD_HOUSE_NEUTRAL = 40;
	public static final int MOOD_HOUSE_BEST = 15, MOOD_HOUSE_WORST = -10;
	public static final int MOOD_NO_HOME = -15;
	/** Dinner at the Tavern last night: anyone, a Social villager, a Homebody. */
	public static final int MOOD_TAVERN = 10, MOOD_TAVERN_SOCIAL = 15, MOOD_TAVERN_HOMEBODY = 5;
	/** A Homebody's house points and a Glutton's food points count this many times. */
	public static final int MOOD_TRAIT_DOUBLE = 2;
	/** Each friend, for at most this many of them. */
	public static final int MOOD_FRIEND = 4, MOOD_FRIENDS_MAX = 3;
	/** Each disliked coworker in the same building, for at most this many of them. */
	public static final int MOOD_DISLIKED = -5, MOOD_DISLIKED_MAX = 3;
	public static final int MOOD_UNPAID = -20;
	/** What happened, and over how many days it fades to 0. */
	public static final int MOOD_RAID_WON = 10, MOOD_RAID_WON_DAYS = 3;
	public static final int MOOD_NEW_BABY = 15, MOOD_NEW_BABY_DAYS = 5;
	public static final int MOOD_FRIEND_DIED = -15, MOOD_FRIEND_DIED_DAYS = 5;
	public static final int MOOD_FAMILY_DIED = -25, MOOD_FAMILY_DIED_DAYS = 5;
}
