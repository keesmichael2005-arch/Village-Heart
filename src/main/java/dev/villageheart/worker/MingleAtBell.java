package dev.villageheart.worker;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.datafixers.util.Pair;
import dev.villageheart.core.walk.Trail;
import dev.villageheart.core.walk.WalkMap;
import dev.villageheart.core.worker.MeetingMingle;
import dev.villageheart.worker.walk.WalkMaps;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.behavior.RunOne;
import net.minecraft.world.entity.ai.behavior.SocializeAtBell;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * Milling about at the bell meeting (#92): Minecraft's own meeting behaviour ({@code VillagerGoalPackages.getMeetPackage}) for a hired
 * villager that has arrived at its spot and stays within {@code MEET_RADIUS} of the bell ({@link MeetAtBell#mingling}). It socialises
 * (vanilla's {@link SocializeAtBell}: walks up to a villager nearby), strolls to open cells near the bell ({@link Stroll}, in place of
 * vanilla's 40-block {@code StrollAroundPoi}), and chats face to face with the villager it walked up to ({@link Chat}, in place of
 * vanilla's {@code TradeWithVillager}, which throws food from one villager to the other and would move goods out of a worker's cargo
 * before the deposit). Vanilla's {@code GiveGiftToHero} and {@code SetWalkTargetFromBlockMemory} are left out: the route planner walks a
 * villager back to the bell ({@link MeetAtBell}). Looking at and showing trades to a player stay in the MEET activity as in vanilla.
 */
public final class MingleAtBell {
	/** Vanilla's stroll speed at the meeting. */
	private static final float STROLL_SPEED = 0.4F;
	/** Vanilla's speed when two villagers walk up to each other to chat. */
	private static final float CHAT_SPEED = 0.5F;
	/** Two chatting villagers stop this many blocks apart (vanilla's). */
	private static final int CHAT_CLOSE = 2;

	private MingleAtBell() {}

	/** The milling-about behaviours of the MEET activity, with their priorities (vanilla's). */
	static List<Pair<Integer, BehaviorControl<? super Villager>>> behaviours() {
		Chat chat = new Chat();
		return List.of(
				WorkerBrain.p(2, when(new RunOne<>(ImmutableList.of(Pair.of(when(SocializeAtBell.create(), MingleAtBell::mayWalkUp), 2), Pair.of(new Stroll(), 2))))),
				WorkerBrain.p(3, when(chat)));
	}

	/** It may walk up to another villager: not resting from a chat, and not on a stroll (a stroll is walked to its end first). */
	static boolean mayWalkUp(ServerLevel level, Villager v, long now) {
		return Chat.ready(level, v, now) && !v.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET);
	}

	/** Tests: {@code v}'s next stroll is due at game time {@code at}. */
	public static void setStrollDueForTest(Villager v, long at) { Stroll.NEXT_AT.put(v, at); }

	/** True while {@code v} is in a chat, its own or another's with it (tests read it). */
	public static boolean chatting(Villager v) { return Chat.chatting(v, v.level().getGameTime()); }

	/** {@code inner}, run only while the villager mills about ({@link MeetAtBell#mingling}); stopped as soon as it does not. */
	static BehaviorControl<Villager> when(BehaviorControl<? super Villager> inner) { return when(inner, (level, v, now) -> true); }

	/** A condition on a villager at a tick. */
	interface Ready {
		boolean test(ServerLevel level, Villager v, long now);
	}

	/** {@code inner}, run only while the villager mills about and {@code ready} holds when it would start. */
	static BehaviorControl<Villager> when(BehaviorControl<? super Villager> inner, Ready ready) {
		return new BehaviorControl<>() {
			@Override
			public Behavior.Status getStatus() { return inner.getStatus(); }

			@Override
			public boolean tryStart(ServerLevel level, Villager v, long now) {
				return MeetAtBell.mingling(level, v) && ready.test(level, v, now) && inner.tryStart(level, v, now);
			}

			@Override
			public void tickOrStop(ServerLevel level, Villager v, long now) {
				if (inner.getStatus() == Behavior.Status.RUNNING && !MeetAtBell.mingling(level, v)) inner.doStop(level, v, now);
				else inner.tickOrStop(level, v, now);
			}

			@Override
			public void doStop(ServerLevel level, Villager v, long now) { inner.doStop(level, v, now); }

			@Override
			public String debugString() { return "MingleAtBell(" + inner.debugString() + ")"; }
		};
	}

	/**
	 * A stroll near the bell: to an open cell within the meeting radius ({@link MeetingMingle#strollCells}), else to a spot Minecraft picks
	 * nearby when it is within the radius. Walked by Minecraft's own walker (the WALK_TARGET memory, as vanilla's stroll). Every 6 to 15
	 * seconds at most.
	 *
	 * <p>One that is due during a chat waits for the chat to end, and one that never got going (no path, stopped at once) is tried again
	 * after {@link MeetingMingle#STROLL_RETRY_TICKS}: both were lost before, with their whole wait (#123).
	 */
	static final class Stroll extends Behavior<Villager> {
		/** Longer than Minecraft's walker keeps at one walk target (250 ticks): the stroll ends when its walk does. */
		private static final int MAX_TICKS = 300;
		/** When each villager's next stroll is due (none: now). Runtime only. */
		private static final java.util.Map<Villager, Long> NEXT_AT = new java.util.WeakHashMap<>();
		private long startedAt;
		private int wait;
		private Vec3 from;
		/** The walk target this stroll set: it lasts as long as that one stands. */
		private WalkTarget walk;

		Stroll() {
			super(ImmutableMap.of(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_ABSENT), MAX_TICKS);
		}

		/** On the ground only: Minecraft finds no path for a villager in the air (hopping at the bell). */
		@Override
		protected boolean checkExtraStartConditions(ServerLevel level, Villager v) {
			return level.getGameTime() >= NEXT_AT.getOrDefault(v, Long.MIN_VALUE) && v.onGround() && !Chat.chatting(v, level.getGameTime());
		}

		@Override
		protected boolean canStillUse(ServerLevel level, Villager v, long now) {
			return walk != null && v.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == walk;
		}

		@Override
		protected void stop(ServerLevel level, Villager v, long now) {
			double went = v.position().subtract(from).horizontalDistance();
			double left = walk == null ? Double.MAX_VALUE : walk.getTarget().currentPosition().subtract(v.position()).horizontalDistance();
			NEXT_AT.put(v, MeetingMingle.nextStrollAt(startedAt, wait, now, went, left));
			walk = null;
		}

		@Override
		protected void start(ServerLevel level, Villager v, long now) {
			startedAt = now;
			wait = 120 + v.getRandom().nextInt(180);
			from = v.position();
			walk = null;
			Optional<BlockPos> bell = MeetAtBell.bell(level, v);
			if (bell.isEmpty()) return;
			BlockPos b = bell.get();
			List<Long> cells = MeetingMingle.strollCells(WalkMaps.map(level), b.getX(), b.getY(), b.getZ());
			long c = MeetingMingle.pickStroll(cells, v.getX(), v.getZ(), v.getRandom().nextDouble());
			// #132: friends drift together: now and then the stroll goes to the cell beside a friend milling about here
			Villager friend = v.getRandom().nextBoolean() ? friendHere(level, v) : null;
			if (friend != null) {
				long near = MeetingMingle.nearestTo(cells, friend.getX(), friend.getZ());
				if (near != WalkMap.NONE) c = near;
			}
			Vec3 to;
			if (c != WalkMap.NONE) to = new Vec3(Trail.unpackX(c) + 0.5, Trail.unpackY(c), Trail.unpackZ(c) + 0.5);
			else {
				// no map round the bell yet: a spot Minecraft picks, when it is near the bell
				to = LandRandomPos.getPos(v, 8, 6);
				if (to == null || !MeetingMingle.near(to.x - (b.getX() + 0.5), to.y - b.getY(), to.z - (b.getZ() + 0.5))) return;
			}
			walk = new WalkTarget(to, STROLL_SPEED, 0); // to the cell itself
			v.getBrain().setMemory(MemoryModuleType.WALK_TARGET, walk);
		}
	}

	/** A friend of {@code v} milling about at the meeting within the meeting radius, or null. */
	static Villager friendHere(ServerLevel level, Villager v) {
		for (Villager o : level.getEntitiesOfClass(Villager.class, v.getBoundingBox().inflate(dev.villageheart.core.Balance.MEET_RADIUS * 2.0),
				o -> o != v && o.isAlive())) {
			if (dev.villageheart.people.PeopleBook.friends(level.getServer(), v.getUUID(), o.getUUID()) && MeetAtBell.mingling(level, o)) return o;
		}
		return null;
	}

	/**
	 * Two villagers chat: the one it walked up to ({@code INTERACTION_TARGET}, set by {@link SocializeAtBell}) and it walk up to each other,
	 * face each other ({@link BehaviorUtils#lockGazeAndWalkToEachOther}, as vanilla's {@code TradeWithVillager}) and say something (the
	 * villager's own ambient sound), 3 to 5 seconds; nothing changes hands. With a player near enough to hear it two hired villagers may have a
	 * recorded conversation (#162, {@link dev.villageheart.talk.Talks#converse}): the chat then lasts until it is over. A player left as the interaction target after walking off is
	 * forgotten, so the villager can socialise again.
	 */
	static final class Chat extends Behavior<Villager> {
		/**
		 * After a chat neither villager is drawn into another for this long at least (to twice that): both stroll in between, and the one
		 * standing nearest the bell is not talked to by everyone in turn.
		 */
		private static final int CHAT_REST_TICKS = 200;
		/** Until when each villager rests from chatting. Runtime only. */
		private static final java.util.Map<Villager, Long> REST_UNTIL = new java.util.WeakHashMap<>();
		/** The last tick each villager was in a chat, its own or another's with it. Runtime only. */
		private static final java.util.Map<Villager, Long> CHATTED_AT = new java.util.WeakHashMap<>();
		private boolean spoke;
		/** Until when this chat's conversation (#162) lasts; 0 for none. */
		private long talkUntil;

		/** In a chat now, on either side of it (the other's brain may tick after this one, so its last tick counts too). */
		static boolean chatting(Villager v, long now) {
			Long at = CHATTED_AT.get(v);
			return at != null && now - at <= 1 && now >= at;
		}

		private static void markChatting(Villager v, LivingEntity other, long now) {
			CHATTED_AT.put(v, now);
			if (other instanceof Villager o) CHATTED_AT.put(o, now);
		}

		/** Free to chat again: its last chat, either side of it, ended a while ago. */
		static boolean ready(ServerLevel level, Villager v, long now) {
			Long until = REST_UNTIL.get(v);
			return until == null || now >= until || until - now > 2 * CHAT_REST_TICKS;
		}

		Chat() {
			super(ImmutableMap.of(MemoryModuleType.INTERACTION_TARGET, MemoryStatus.VALUE_PRESENT), 60, 100);
		}

		private static Optional<LivingEntity> target(Villager v) { return v.getBrain().getMemory(MemoryModuleType.INTERACTION_TARGET); }

		/**
		 * A villager to chat with: alive, within 8 blocks, and either unhired or milling about at the meeting itself (a guard on duty or a
		 * worker on its way is never pulled off its walk).
		 */
		private static boolean valid(ServerLevel level, Villager v) {
			Optional<LivingEntity> t = target(v);
			if (t.isEmpty() || !(t.get() instanceof Villager o) || o == v || !o.isAlive() || o.distanceTo(v) > 8) return false;
			if (WorkerAttachments.isWorker(o) && !MeetAtBell.mingling(level, o)) return false;
			return BehaviorUtils.targetIsValid(v.getBrain(), MemoryModuleType.INTERACTION_TARGET, EntityType.VILLAGER);
		}

		@Override
		protected boolean checkExtraStartConditions(ServerLevel level, Villager v) {
			Optional<LivingEntity> t = target(v);
			if (t.isPresent() && t.get().getType() != EntityType.VILLAGER && (!t.get().isAlive() || t.get().distanceTo(v) > 8)) {
				v.getBrain().eraseMemory(MemoryModuleType.INTERACTION_TARGET);
				return false;
			}
			// #132: villagers who dislike each other do not chat
			boolean disliked = t.isPresent() && dev.villageheart.people.PeopleBook.dislike(level.getServer(), v.getUUID(), t.get().getUUID());
			if (disliked || !valid(level, v) || !(t.get() instanceof Villager o && ready(level, o, level.getGameTime()))) {
				// someone it cannot chat with (a worker busy elsewhere, or one that just chatted): forgotten, so it can socialise again
				if (t.isPresent() && t.get().getType() == EntityType.VILLAGER) v.getBrain().eraseMemory(MemoryModuleType.INTERACTION_TARGET);
				return false;
			}
			return true;
		}

		@Override
		protected boolean canStillUse(ServerLevel level, Villager v, long now) { return valid(level, v); }

		@Override
		protected void start(ServerLevel level, Villager v, long now) {
			spoke = false;
			talkUntil = 0;
			target(v).ifPresent(t -> {
				markChatting(v, t, now);
				BehaviorUtils.lockGazeAndWalkToEachOther(v, t, CHAT_SPEED, CHAT_CLOSE);
			});
		}

		@Override
		protected void tick(ServerLevel level, Villager v, long now) {
			Optional<LivingEntity> t = target(v);
			if (t.isEmpty()) return;
			markChatting(v, t.get(), now);
			double d = t.get().distanceTo(v);
			if (d <= 5) BehaviorUtils.lockGazeAndWalkToEachOther(v, t.get(), CHAT_SPEED, CHAT_CLOSE);
			if (!spoke && d <= CHAT_CLOSE + 0.5) {
				spoke = true;
				int talk = t.get() instanceof Villager o && WorkerAttachments.isWorker(v) && WorkerAttachments.isWorker(o)
						? dev.villageheart.talk.Talks.converse(v, o, now) : 0;
				if (talk > 0) talkUntil = now + talk;
				else v.playAmbientSound();
				// #132: a chat at the bell
				dev.villageheart.people.PeopleBook.event(level.getServer(), v.getUUID(), t.get().getUUID(), dev.villageheart.core.people.RelationEvent.BELL_CHAT);
			}
		}

		/** A chat with a conversation ends with it, neither sooner nor later. */
		@Override
		protected boolean timedOut(long now) { return talkUntil > 0 ? now >= talkUntil : super.timedOut(now); }

		@Override
		protected void stop(ServerLevel level, Villager v, long now) {
			if (talkUntil > 0) dev.villageheart.talk.Talks.stopConversing(v); // broken off: the parts left are not said
			talkUntil = 0;
			Optional<LivingEntity> other = target(v);
			v.getBrain().eraseMemory(MemoryModuleType.INTERACTION_TARGET);
			v.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET); // the chat is over: free to stroll
			long until = now + CHAT_REST_TICKS + v.getRandom().nextInt(CHAT_REST_TICKS);
			REST_UNTIL.put(v, until);
			if (other.isPresent() && other.get() instanceof Villager o) {
				REST_UNTIL.put(o, until);
				// the other one stops walking up to this one (a walk of its own elsewhere goes on)
				if (o.getBrain().getMemory(MemoryModuleType.WALK_TARGET).map(w -> w.getTarget() instanceof net.minecraft.world.entity.ai.behavior.EntityTracker et
						&& et.getEntity() == v).orElse(false)) o.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
			}
		}
	}
}
