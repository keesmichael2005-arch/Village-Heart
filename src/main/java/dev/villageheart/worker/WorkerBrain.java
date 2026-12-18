package dev.villageheart.worker;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.mojang.datafixers.util.Pair;
import dev.villageheart.VillageHeart;
import dev.villageheart.core.raid.RaidActivity;
import dev.villageheart.core.worker.DayPhase;
import dev.villageheart.core.worker.DaySchedule;
import dev.villageheart.core.worker.MeetingRules;
import dev.villageheart.core.worker.JobType;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.needs.Housing;
import dev.villageheart.raid.VillageThreats;
import dev.villageheart.worker.job.AwayTrips;
import dev.villageheart.worker.shelter.ShelterBehaviour;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.DoNothing;
import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.behavior.InsideBrownianWalk;
import net.minecraft.world.entity.ai.behavior.InteractWith;
import net.minecraft.world.entity.ai.behavior.InteractWithDoor;
import net.minecraft.world.entity.ai.behavior.LookAtTargetSink;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.behavior.RunOne;
import net.minecraft.world.entity.ai.behavior.SetClosestHomeAsWalkTarget;
import net.minecraft.world.entity.ai.behavior.SetEntityLookTarget;
import net.minecraft.world.entity.ai.behavior.SetLookAndInteract;
import net.minecraft.world.entity.ai.behavior.ShowTradesToPlayer;
import net.minecraft.world.entity.ai.behavior.SleepInBed;
import net.minecraft.world.entity.ai.behavior.Swim;
import net.minecraft.world.entity.ai.behavior.ValidateNearbyPoi;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.ai.behavior.VillagerMakeLove;
import net.minecraft.world.entity.ai.behavior.WakeUp;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The brain of a hired villager (DESIGN section 12: brain mixin). Built from vanilla behaviours by their public factories, minus every
 * profession behaviour (job-site acquisition, validation, {@code ResetProfession}, ...), so the mod profession sticks and vanilla never
 * takes the villager's job away. The day shape comes from core's {@code DaySchedule}, applied by {@link UpdateWorkerActivity}; no vanilla
 * schedule is set.
 */
public final class WorkerBrain {
	private static final float SPEED = 0.5F;

	/** Worker has handed in its tools and is walking home; no sleeping yet (SleepInBed has no darkness check). */
	public static final Activity GO_HOME = Registry.register(BuiltInRegistries.ACTIVITY,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "go_home"), new Activity("go_home"));

	/** Indoors for a raid or a siege. Not a guard activity: guards are called to duty instead. */
	public static final Activity SHELTER = Registry.register(BuiltInRegistries.ACTIVITY,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "shelter"), new Activity("shelter"));

	/** #112, #118: at the bell after a won raid or a siege, hired and unhired villagers alike. Not a guard activity. */
	public static final Activity CELEBRATE = Registry.register(BuiltInRegistries.ACTIVITY,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "celebrate"), new Activity("celebrate"));

	/** Beside the workstation while it is precipitating during work time. Not a guard activity. */
	public static final Activity RAIN = Registry.register(BuiltInRegistries.ACTIVITY,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "rain"), new Activity("rain"));

	/** The evening at the tavern (#116): walk there after the bell meeting, stand at a table, eat dinner, listen to the music. */
	public static final Activity TAVERN = Registry.register(BuiltInRegistries.ACTIVITY,
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "tavern"), new Activity("tavern"));

	/** Brains installed by {@link #install}, so the worker system can notice a worker running a vanilla brain. */
	private static final java.util.Map<Brain<?>, JobType> INSTALLED = new WeakHashMap<>();

	private WorkerBrain() {}

	/** Touch the class during mod init so the activity is registered before any brain is built. */
	public static void register() {}

	/** True when the villager's brain was built by {@link #install} for the job it has now (a guard brain and a farmer brain differ). */
	public static boolean isWorkerBrain(Villager v) {
		JobType built;
		synchronized (INSTALLED) {
			built = INSTALLED.get(v.getBrain());
		}
		return built != null && built == WorkerAttachments.get(v).map(WorkerData::job).orElse(null);
	}

	/**
	 * The activity this worker should be in now: a guard follows its shift (M18), every other job shelters or follows the day.
	 * Precipitation during work time waits at the workplace, after a drop-off that is already walking, and after raid shelter.
	 */
	public static Activity activityFor(Villager v, ServerLevel level) {
		if (dev.villageheart.worker.guard.Guards.isGuard(v)) return dev.villageheart.worker.guard.Guards.activityFor(v, level);
		DayPhase phase = phaseFor(v, level);
		if (shouldShelter(v, level, phase)) return SHELTER;
		// #112: out of shelter after a won raid or a siege: to the bell to celebrate, then back to the day
		if (Celebrations.celebrating(v, level, VillageThreats.underAttack(level.getServer()), phase)) return CELEBRATE;
		if (MeetingRules.stayAsleep(phase, v.isSleeping())) return Activity.REST;
		// Rain stands them at the workplace during work only. A drop-off already walking finishes first.
		// A striker or someone with no workplace keeps wandering, and the meeting and the walk home stay on the clock.
		if (WorkWeather.waiting(level, v) && !Workers.tripRunning(v) && !Workers.shouldWander(level, v)) return RAIN;
		return activityFor(phase);
	}

	/**
	 * The part of the day for this worker: the day clock, and in the evening with a tavern in the village its own evening plan (#116: the
	 * meeting ends at 10000; a tavern-goer stays at the tavern until 13000, a home-goer goes home).
	 */
	public static DayPhase phaseFor(Villager v, ServerLevel level) {
		long dayTime = level.getDayTime();
		long t = Math.floorMod(dayTime, (long) dev.villageheart.core.Balance.DAY_TICKS);
		// #132: an Early Riser starts work earlier and leaves the tavern sooner, a Night Owl starts later
		dev.villageheart.core.people.Traits traits = dev.villageheart.people.PeopleBook.traits(v);
		int workStart = dev.villageheart.core.people.TraitEffects.workStart(traits);
		// the plans differ only between the end of work and 13000: no tavern lookup the rest of the day
		if (t < dev.villageheart.core.Balance.WORK_END || t >= dev.villageheart.core.Balance.TAVERN_LEAVE) return DaySchedule.phaseAt(dayTime, workStart);
		return dev.villageheart.core.tavern.TavernEvening.phaseAt(dayTime, dev.villageheart.tavern.Taverns.plan(level, v), workStart,
				dev.villageheart.core.people.TraitEffects.tavernLeave(traits));
	}

	/**
	 * Hired non-guards go indoors while a tracked raid is still within reach, or a siege is running.
	 * A sleeper who already has a home stays in bed, and a worker who is away stays on the trip.
	 */
	private static boolean shouldShelter(Villager v, ServerLevel level, DayPhase phase) {
		boolean siege = dev.villageheart.world.VillageClaims.current(level.getServer()).map(s -> s.threats().siege().isPresent()).orElse(false);
		return RaidActivity.shelter(VillageThreats.nearRaid(level, v.blockPosition()) || siege, phase, AwayTrips.isAway(v), Housing.home(v).isPresent());
	}

	/** #118: a raid is near this villager, or a siege is on: it shelters (a miner underground comes up first). */
	public static boolean threatened(Villager v, ServerLevel level) {
		boolean siege = dev.villageheart.world.VillageClaims.current(level.getServer()).map(s -> s.threats().siege().isPresent()).orElse(false);
		return siege || VillageThreats.nearRaid(level, v.blockPosition());
	}

	/** The activity a worker should be in at this day time. */
	public static Activity activityFor(long dayTime) { return activityFor(DaySchedule.phaseAt(dayTime)); }

	/** The activity of a part of the day. */
	public static Activity activityFor(DayPhase phase) {
		return switch (phase) {
			case WAKE -> Activity.IDLE;
			case WORK -> Activity.WORK;
			case MEET -> Activity.MEET;
			case GO_HOME -> GO_HOME;
			case SLEEP -> Activity.REST;
			case TAVERN -> TAVERN;
		};
	}

	/** Vanilla's bed rule ({@code VillagerGoalPackages.validateBedPoi} is private): a bed that nobody is lying in. */
	static boolean bedIsFree(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.is(BlockTags.BEDS) && !state.getValue(BedBlock.OCCUPIED);
	}

	public static Pair<Integer, BehaviorControl<? super Villager>> p(int priority, BehaviorControl<? super Villager> b) {
		return Pair.of(priority, b);
	}

	public static Pair<Integer, BehaviorControl<? super Villager>> look() {
		return p(5, new RunOne<>(ImmutableList.of(
				Pair.of(SetEntityLookTarget.create(EntityType.VILLAGER, 8.0F), 2),
				Pair.of(SetEntityLookTarget.create(EntityType.PLAYER, 8.0F), 2),
				Pair.of(new DoNothing(30, 60), 8))));
	}

	public static void install(Villager villager, Brain<Villager> brain) {
		JobType job = WorkerAttachments.get(villager).map(WorkerData::job).orElse(null);
		if (job == JobType.GUARD) {
			dev.villageheart.worker.guard.GuardBrain.install(villager, brain);
			synchronized (INSTALLED) {
				INSTALLED.put(brain, job);
			}
			return;
		}
		Holder<VillagerProfession> profession = villager.getVillagerData().profession();
		brain.addActivity(Activity.CORE, ImmutableList.of(
				p(0, new Swim<>(0.8F)),
				p(0, InteractWithDoor.create()),
				p(0, new dev.villageheart.defence.GateTraffic()),
				p(0, new LookAtTargetSink(45, 90)),
				p(0, new WorkerPanicTrigger()),
				p(0, WakeUp.create()),
				// No ReactToBell: a hired worker follows its day and the SHELTER activity. The bell rung when a raid or siege starts
				// would otherwise send it into vanilla's HIDE after the raid, and with no bed in reach nothing ends that.
				p(1, new MoveToTargetSink()),
				p(9, new NearbyHome()),
				p(10, AcquirePoi.create(h -> h.is(PoiTypes.HOME), MemoryModuleType.HOME, false, Optional.of((byte) 14), WorkerBrain::bedIsFree)),
				p(10, AcquirePoi.create(h -> h.is(PoiTypes.MEETING), MemoryModuleType.MEETING_POINT, true, Optional.of((byte) 14)))));

		brain.addActivity(Activity.IDLE, ImmutableList.of(
				p(50, new dev.villageheart.worker.pocket.ToolErrand()),
				p(2, new RunOne<>(ImmutableList.of(
						Pair.of(InteractWith.of(EntityType.VILLAGER, 8, AgeableMob::canBreed, AgeableMob::canBreed, MemoryModuleType.BREED_TARGET, SPEED, 2), 1),
						// #29: a stroll near the job block, not vanilla's village-bound one (and not after whoever it looks at): the random walk
						// over the whole village took workers 40 blocks and more from their workplace before work began
						Pair.of(new MorningStrollBehaviour(), 2),
						Pair.of(new DoNothing(30, 60), 1)))),
				p(3, SetLookAndInteract.create(EntityType.PLAYER, 4)),
				p(3, new GateBehavior<>(ImmutableMap.of(), ImmutableSet.of(MemoryModuleType.BREED_TARGET),
						GateBehavior.OrderPolicy.ORDERED, GateBehavior.RunningPolicy.RUN_ONE,
						ImmutableList.of(Pair.of(new VillagerMakeLove(), 1)))),
				look(),
				p(99, new UpdateWorkerActivity())));

		brain.addActivity(Activity.WORK, ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder()
				.add(p(0, new ClaimStroll()))
				.addAll(JobBehaviours.work(villager))
				.add(look())
				.add(p(99, new UpdateWorkerActivity()))
				.build());

		// the meeting (#92): arrive at the own spot on the route planner, then Minecraft's own meeting behaviour near the bell
		brain.addActivity(Activity.MEET, ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder()
				.add(p(1, new DepositTrip()))
				.add(p(2, new MeetAtBell()))
				.addAll(MingleAtBell.behaviours())
				.add(p(10, new ShowTradesToPlayer(400, 1600)))
				.add(p(10, SetLookAndInteract.create(EntityType.PLAYER, 4)))
				.add(look())
				.add(p(99, new UpdateWorkerActivity()))
				.build());

		brain.addActivity(GO_HOME, ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder()
				.add(p(0, new dev.villageheart.worker.pocket.ToolErrand()))
				.addAll(JobBehaviours.goHome(villager))
				.add(p(2, new GoHomeWalk()))
				.add(p(3, ValidateNearbyPoi.create(h -> h.is(PoiTypes.HOME), MemoryModuleType.HOME)))
				.add(homeless())
				.add(look())
				.add(p(99, new UpdateWorkerActivity()))
				.build());

		// the evening at the tavern (#116): the tool back into the worker's own chest first, then walk there, stand at a table, eat,
		// listen; deposit trips of the meeting finish first
		brain.addActivity(TAVERN, ImmutableList.of(
				p(0, new dev.villageheart.worker.pocket.ToolErrand()),
				p(2, new dev.villageheart.tavern.TavernVisit()),
				p(10, SetLookAndInteract.create(EntityType.PLAYER, 4)),
				p(99, new UpdateWorkerActivity())));

		brain.addActivity(Activity.REST, ImmutableList.of(
				p(2, new GoHomeWalk()),
				p(3, ValidateNearbyPoi.create(h -> h.is(PoiTypes.HOME), MemoryModuleType.HOME)),
				p(3, new SleepInBed()),
				homeless(),
				look(),
				p(99, new UpdateWorkerActivity())));

		brain.addActivity(Activity.PANIC, VillagerGoalPackages.getPanicPackage(profession, SPEED));
		brain.addActivity(Activity.PRE_RAID, VillagerGoalPackages.getPreRaidPackage(profession, SPEED));
		brain.addActivity(Activity.RAID, VillagerGoalPackages.getRaidPackage(profession, SPEED));
		brain.addActivity(Activity.HIDE, VillagerGoalPackages.getHidePackage(profession, SPEED));
		brain.addActivity(SHELTER, ImmutableList.of(
				p(2, new ShelterBehaviour()),
				p(99, new UpdateWorkerActivity())));
		brain.addActivity(CELEBRATE, ImmutableList.of(
				p(2, new CelebrateAtBell()),
				look(),
				p(99, new UpdateWorkerActivity())));
		brain.addActivity(RAIN, ImmutableList.of(
				p(2, new GoToJobBlock()),
				p(3, new FidgetAtJobBlock()),
				look(),
				p(99, new UpdateWorkerActivity())));
		brain.setCoreActivities(ImmutableSet.of(Activity.CORE));
		brain.setDefaultActivity(Activity.IDLE);
		Activity start = villager.level() instanceof ServerLevel sl ? activityFor(villager, sl) : activityFor(villager.level().getDayTime());
		brain.setActiveActivityIfPossible(start);
		synchronized (INSTALLED) {
			INSTALLED.put(brain, job);
		}
	}

	/** Without a bed: wander inside, as vanilla does. */
	private static Pair<Integer, BehaviorControl<? super Villager>> homeless() {
		return p(5, new RunOne<>(ImmutableMap.of(MemoryModuleType.HOME, MemoryStatus.VALUE_ABSENT), ImmutableList.of(
				Pair.of(SetClosestHomeAsWalkTarget.create(SPEED), 1),
				Pair.of(InsideBrownianWalk.create(SPEED), 4),
				Pair.of(new DoNothing(20, 40), 2))));
	}
}
