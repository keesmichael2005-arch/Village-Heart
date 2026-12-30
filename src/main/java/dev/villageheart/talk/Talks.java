package dev.villageheart.talk;

import dev.villageheart.core.Balance;
import dev.villageheart.core.ClaimGeometry;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.talk.Conversation;
import dev.villageheart.core.talk.Situation;
import dev.villageheart.core.talk.TalkLevel;
import dev.villageheart.core.talk.TalkMemory;
import dev.villageheart.core.talk.TalkRules;
import dev.villageheart.core.talk.Voice;
import dev.villageheart.core.talk.VoiceLine;
import dev.villageheart.core.worker.DaySchedule;
import dev.villageheart.core.worker.WorkerData;
import dev.villageheart.food.DietAttachments;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.worker.Celebrations;
import dev.villageheart.worker.WorkWeather;
import dev.villageheart.worker.WorkerAttachments;
import dev.villageheart.worker.WorkerBrain;
import dev.villageheart.worker.Workers;
import dev.villageheart.world.VillageClaims;
import dev.villageheart.world.VillageSystem;
import dev.villageheart.world.VillageSystems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Villagers talk (#162): the server decides who says which recorded line and tells the players near enough to hear it. The rules (what fits
 * the moment, the gaps, the pick) are in {@code core/talk}. A villager only turns its head and speaks: its walk and its work go on. Two
 * villagers that stopped to greet or chat anyway may have a conversation ({@link #converse}). Runtime only: nothing is saved.
 *
 * <p>A player counts as Off until its client has told its setting, so a client without the mod gets nothing.
 */
public final class Talks implements VillageSystem {
	public static final Talks INSTANCE = new Talks();

	/** A villager speaking: until when, and whom it looks at (null in a conversation: the pair faces each other already). */
	private record Speech(Villager villager, long until, @Nullable ServerPlayer to, @Nullable EntityTracker look) {}

	/** A conversation under way. */
	private static final class Chat {
		final Villager starter, other;
		final List<Conversation.Cue> cues;
		final long start, end;
		int next;

		Chat(Villager starter, Villager other, Conversation chat, long now) {
			this.starter = starter;
			this.other = other;
			this.cues = chat.cues();
			this.start = now;
			this.end = now + chat.ticks();
		}

		boolean has(Villager v) { return starter == v || other == v; }
	}

	private static final TalkMemory MEMORY = new TalkMemory();
	private static final Map<UUID, TalkLevel> LEVELS = new HashMap<>();
	private static final List<Speech> SPEECHES = new ArrayList<>();
	private static final List<Chat> CHATS = new ArrayList<>();
	/** Where each player stood last tick: how it moved (a shove). */
	private static final Map<UUID, Vec3> STOOD = new HashMap<>();
	/** Its own dice: the villagers' and the world's stay as they were without talking. */
	private static final RandomSource RANDOM = RandomSource.create();

	private Talks() {}

	public static void register() {
		PayloadTypeRegistry.playS2C().register(TalkPayload.TYPE, TalkPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(TalkSettingPayload.TYPE, TalkSettingPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TalkSettingPayload.TYPE, (p, ctx) -> setLevel(ctx.player(), TalkLevel.byOrdinal(p.level())));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.getPlayer().getUUID()));
		ServerLifecycleEvents.SERVER_STARTING.register(server -> clear());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> clear());
		VillageSystems.register("villageheart:talk", INSTANCE);
	}

	/** The player's setting, as its client told it. */
	public static void setLevel(ServerPlayer player, TalkLevel level) { LEVELS.put(player.getUUID(), level); }

	public static TalkLevel level(ServerPlayer player) { return LEVELS.getOrDefault(player.getUUID(), TalkLevel.OFF); }

	private static void forget(UUID player) {
		LEVELS.remove(player);
		STOOD.remove(player);
		MEMORY.forget(player);
	}

	/** Also between tests. */
	public static void clear() {
		LEVELS.clear();
		STOOD.clear();
		SPEECHES.clear();
		CHATS.clear();
		MEMORY.clear();
	}

	/** True while the villager says a line or has a conversation: its ordinary "hrmm" is not played. */
	public static boolean talking(Villager v) {
		for (Speech s : SPEECHES) if (s.villager() == v) return true;
		return conversing(v);
	}

	/** True while the villager has a conversation with another one. */
	public static boolean conversing(Villager v) {
		for (Chat c : CHATS) if (c.has(v)) return true;
		return false;
	}

	@Override
	public void tick(MinecraftServer server, VillageState village) {
		ServerLevel level = Workers.levelOf(server, village.heart());
		if (level == null) return;
		long now = level.getGameTime();
		runChats(level, now);
		SPEECHES.removeIf(s -> !goesOn(s, now));
		for (ServerPlayer p : List.copyOf(level.players())) {
			Vec3 at = p.position(), before = STOOD.put(p.getUUID(), at);
			TalkLevel setting = level(p);
			if (setting == TalkLevel.OFF || !p.isAlive() || p.isSpectator()) continue;
			if (before != null && shoved(server, village, level, p, at.subtract(before), setting, now)) continue;
			if ((now + p.getId()) % Balance.TALK_SCAN_TICKS == 0) lookRound(server, village, level, p, setting, now);
		}
	}

	// ---- to the player

	/** Whether the speech goes on; while it does the speaker's head is turned to its player, whatever its walk or work looks at. */
	private static boolean goesOn(Speech s, long now) {
		Villager v = s.villager();
		var brain = v.getBrain();
		boolean on = now < s.until() && v.isAlive() && !v.isRemoved() && !v.isSleeping();
		boolean look = s.to() != null && s.to().isAlive() && !s.to().isRemoved() && s.to().level() == v.level();
		if (on && look) {
			brain.setMemory(MemoryModuleType.LOOK_TARGET, s.look());
			v.getLookControl().setLookAt(s.to());
		} else if (s.look() != null && brain.getMemory(MemoryModuleType.LOOK_TARGET).orElse(null) == s.look()) {
			brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
		}
		return on;
	}

	/** The player walks into a villager that may speak: it says so at once. */
	private static boolean shoved(MinecraftServer server, VillageState village, ServerLevel level, ServerPlayer p, Vec3 moved, TalkLevel setting, long now) {
		if (p.isPassenger() || moved.horizontalDistanceSqr() < Balance.TALK_SHOVE_SPEED * Balance.TALK_SHOVE_SPEED) return false;
		if (!MEMORY.playerReady(p.getUUID(), Situation.SHOVED, setting, now)) return false;
		for (Villager v : level.getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(0.1, 0, 0.1), v -> maySpeak(village, level, v))) {
			if (TalkRules.shoves(moved.x, moved.z, v.getX() - p.getX(), v.getZ() - p.getZ())
					&& say(level, p, v, situation(server, village, level, v, true), now)) return true;
		}
		return false;
	}

	/** Of the villagers in plain sight within {@link Balance#TALK_RANGE}, the one with the most pressing thing to say (then the nearest) speaks. */
	private static void lookRound(MinecraftServer server, VillageState village, ServerLevel level, ServerPlayer p, TalkLevel setting, long now) {
		// in a raid and after a won one the gap is the shortest: while even that one runs there is nothing to look for
		boolean raid = village.threats().underAttack() || Celebrations.any();
		if (!MEMORY.playerReady(p.getUUID(), raid ? Situation.RAID : Situation.PASS, setting, now)) return;
		double r = Balance.TALK_RANGE;
		record Candidate(Villager villager, Situation situation) {}
		List<Candidate> near = new ArrayList<>();
		for (Villager v : level.getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(r), v -> maySpeak(village, level, v))) {
			if (v.distanceTo(p) > r || !v.hasLineOfSight(p)) continue;
			Situation s = situation(server, village, level, v, false);
			if (MEMORY.playerReady(p.getUUID(), s, setting, now) && MEMORY.villagerReady(v.getUUID(), s, now)) near.add(new Candidate(v, s));
		}
		near.sort(Comparator.comparing(Candidate::situation).thenComparingDouble(c -> c.villager().distanceToSqr(p)));
		for (Candidate c : near) if (say(level, p, c.villager(), c.situation(), now)) return;
	}

	/** An awake adult of the village, hired or not, that is not trading and not talking already. */
	private static boolean maySpeak(VillageState village, ServerLevel level, Villager v) {
		return v.isAlive() && !v.isBaby() && !v.isSleeping() && !v.isTrading() && !v.isSilent() && !talking(v)
				&& (ClaimGeometry.inClaim(village.heart(), VillageClaims.locate(level, v.blockPosition())) || village.worker(v.getUUID()).isPresent());
	}

	private static Situation situation(MinecraftServer server, VillageState village, ServerLevel level, Villager v, boolean shoved) {
		Optional<WorkerData> worker = WorkerAttachments.get(v);
		boolean problem = village.worker(v.getUUID()).map(r -> TalkRules.problem(Workers.status(server, r))).orElse(false);
		boolean hungry = worker.map(d -> !d.needs().fed()).orElseGet(() -> !DietAttachments.read(v, village.claimedAtGameTime()).fed());
		boolean night = TalkRules.night(worker.isPresent() ? WorkerBrain.phaseFor(v, level) : DaySchedule.phaseAt(level.getDayTime()));
		return Situation.of(village.threats().underAttack(), Celebrations.marked(v), shoved, problem, hungry, raining(level, v), night);
	}

	/** Rain, not snow, and not the dry weather of a desert. */
	private static boolean raining(ServerLevel level, Villager v) {
		BlockPos at = v.blockPosition();
		return WorkWeather.precipitating(level, v)
				&& level.getBiome(at).value().getPrecipitationAt(at, level.getSeaLevel()) == Biome.Precipitation.RAIN;
	}

	private static boolean say(ServerLevel level, ServerPlayer p, Villager v, Situation situation, long now) {
		if (clashes(level, v)) return false;
		Optional<VoiceLine> line = MEMORY.pick(p.getUUID(), VoiceBook.lines().pool(situation, Voice.of(v.getUUID())), RANDOM.nextDouble());
		if (line.isEmpty()) return false;
		SPEECHES.add(new Speech(v, now + line.get().ticks(), p, new EntityTracker(p, true)));
		MEMORY.spoke(v.getUUID(), now);
		for (ServerPlayer l : listeners(level, v)) {
			MEMORY.used(l.getUUID(), line.get());
			// the one spoken to, and whoever stands near enough to feel spoken to
			if (l == p || l.distanceTo(v) <= Balance.TALK_ALONE_RANGE) MEMORY.heard(l.getUUID(), situation, now, RANDOM.nextDouble());
			HeartNetwork.send(l, new TalkPayload(v.getId(), line.get().id()));
		}
		return true;
	}

	/** The players near enough to hear the villager whose setting is not Off. */
	private static List<ServerPlayer> listeners(ServerLevel level, Villager v) {
		return level.players().stream().filter(p -> level(p) != TalkLevel.OFF && p.distanceTo(v) <= Balance.TALK_HEAR_RANGE).toList();
	}

	/** Somebody else is talking and a player is near both. */
	private static boolean clashes(ServerLevel level, Villager v) {
		List<Villager> others = new ArrayList<>();
		for (Speech s : SPEECHES) others.add(s.villager());
		for (Chat c : CHATS) {
			others.add(c.starter);
			others.add(c.other);
		}
		if (others.isEmpty()) return false;
		for (ServerPlayer p : listeners(level, v)) {
			for (Villager o : others) if (o != v && o.level() == level && TalkRules.clash(p.distanceTo(v), p.distanceTo(o))) return true;
		}
		return false;
	}

	// ---- to each other

	/**
	 * Two hired villagers have just stopped to greet or chat: with a player near enough to hear it they may have a recorded conversation that
	 * fits their voices. Returns how many ticks the two should stay for it, 0 for none (an ordinary greeting).
	 */
	public static int converse(Villager a, Villager b, long now) {
		if (!(a.level() instanceof ServerLevel level) || LEVELS.isEmpty()) return 0;
		Optional<VillageState> village = VillageClaims.current(level.getServer());
		if (village.isEmpty() || village.get().threats().underAttack()) return 0;
		if (!maySpeak(village.get(), level, a) || !maySpeak(village.get(), level, b)) return 0;
		if (!MEMORY.villagerRested(a.getUUID(), now) || !MEMORY.villagerRested(b.getUUID(), now)) return 0;
		List<ServerPlayer> near = listeners(level, a);
		// everyone who would hear it must be due one: at most one conversation a gap for each player
		if (near.isEmpty() || !near.stream().allMatch(p -> MEMORY.chatReady(p.getUUID(), level(p), now))) return 0;
		if (clashes(level, a) || clashes(level, b)) return 0;
		ServerPlayer nearest = near.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(a))).orElseThrow();
		Optional<Conversation.Casting> cast = MEMORY.pickChat(nearest.getUUID(), VoiceBook.lines().conversations(), Voice.of(a.getUUID()),
				Voice.of(b.getUUID()), RANDOM.nextDouble());
		if (cast.isEmpty()) return 0;
		Conversation chat = cast.get().chat();
		CHATS.add(cast.get().firstStarts() ? new Chat(a, b, chat, now) : new Chat(b, a, chat, now));
		MEMORY.spoke(a.getUUID(), now);
		MEMORY.spoke(b.getUUID(), now);
		for (ServerPlayer p : near) MEMORY.heardChat(p.getUUID(), chat, now);
		return chat.stopTicks();
	}

	/** The villager's conversation is over before its end (the greeting broke off): its next parts are not said. */
	public static void stopConversing(Villager v) { CHATS.removeIf(c -> c.has(v)); }

	private static void runChats(ServerLevel level, long now) {
		CHATS.removeIf(c -> {
			for (Villager v : List.of(c.starter, c.other)) if (!v.isAlive() || v.isRemoved() || v.level() != level || v.isSleeping()) return true;
			while (c.next < c.cues.size() && now - c.start >= c.cues.get(c.next).at()) {
				Conversation.Cue cue = c.cues.get(c.next++);
				Villager v = cue.starter() ? c.starter : c.other;
				for (ServerPlayer p : listeners(level, v)) HeartNetwork.send(p, new TalkPayload(v.getId(), cue.line().id()));
			}
			return now >= c.end;
		});
	}
}
