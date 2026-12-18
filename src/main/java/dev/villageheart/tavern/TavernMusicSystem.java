package dev.villageheart.tavern;

import dev.villageheart.core.Balance;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.tavern.TavernEvening;
import dev.villageheart.core.tavern.TavernMusic;
import dev.villageheart.core.tavern.Tunes;
import dev.villageheart.world.VillageSystem;
import dev.villageheart.world.VillageTicker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.JukeboxSongs;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The music at each tavern (#116; the rules are {@link TavernMusic}). On a performer night a goer at the tavern is picked at
 * {@link Balance#TAVERN_PERFORM_START}; it walks to the note block ({@link #stage}) and plays the night's tune there: the note block's own
 * instrument, a note every {@link Balance#TAVERN_NOTE_TICKS}, note particles over its head, its arm swinging. The other goers face it and hop
 * now and then ({@link #listen}). Whenever nobody performs in the tavern hours, an <em>empty</em> jukebox plays Stal through its own song
 * player (no disc needed) and stops at 13000 or when the performer starts. A jukebox with a player's disc in it is left alone. Runtime only.
 */
public final class TavernMusicSystem implements VillageSystem {
	public static final TavernMusicSystem INSTANCE = new TavernMusicSystem();

	private TavernMusicSystem() {}

	/** One tavern's night. */
	private static final class Night {
		long day = Long.MIN_VALUE;
		boolean performerNight;
		@Nullable UUID performer;
		/** The performer stands at the note block and plays. */
		boolean playing;
		Tunes.Tune tune;
		int step;
		long nextNoteAt;
		int notesPlayed;
		/** This system started the jukebox's song (and so may stop it). */
		boolean jukeboxOn;
		long jukeboxSince;
		ServerLevel level;
	}

	private static final Map<BlockPos, Night> NIGHTS = new HashMap<>();
	private static final Map<UUID, Villager> PERFORMERS = new HashMap<>();
	private static @Nullable Boolean performerNightForTest;

	/** Tests: every night is (true) or is not (false) a performer night; null rolls. */
	public static void setPerformerNightForTest(@Nullable Boolean night) { performerNightForTest = night; }

	public static void resetForTests() {
		NIGHTS.clear();
		PERFORMERS.clear();
		performerNightForTest = null;
	}

	/** Tests: this system plays Stal at the tavern now. */
	public static boolean jukeboxOn(BlockPos marker) {
		Night n = NIGHTS.get(marker);
		return n != null && n.jukeboxOn;
	}

	/** Tests: the notes the performer played at this tavern tonight. */
	public static int notesPlayed(BlockPos marker) {
		Night n = NIGHTS.get(marker);
		return n == null ? 0 : n.notesPlayed;
	}

	/** Tests: tonight's performer at this tavern, picked or not yet. */
	public static @Nullable UUID performerOf(BlockPos marker) {
		Night n = NIGHTS.get(marker);
		return n == null ? null : n.performer;
	}

	@Override
	public void tick(MinecraftServer server, VillageState village) {
		// outside the tavern hours there is nothing to do, unless a jukebox this system started is still to be stopped
		long tod = Math.floorMod(server.overworld().getDayTime(), (long) Balance.DAY_TICKS);
		boolean hours = tod >= Balance.TAVERN_MEET_END && tod < Balance.TAVERN_LEAVE;
		if (!hours && NIGHTS.values().stream().noneMatch(n -> n.jukeboxOn)) return;
		List<Taverns.Site> sites = Taverns.sites(server);
		if (sites.isEmpty() && NIGHTS.isEmpty()) return;
		try (var t = VillageTicker.section()) {
			Set<BlockPos> live = new HashSet<>();
			for (Taverns.Site site : sites) {
				live.add(site.marker());
				tick(site, NIGHTS.computeIfAbsent(site.marker(), k -> new Night()));
			}
			// a tavern that is gone (or no longer valid): its jukebox stops
			for (var it = NIGHTS.entrySet().iterator(); it.hasNext(); ) {
				var e = it.next();
				if (live.contains(e.getKey())) continue;
				Night n = e.getValue();
				if (n.jukeboxOn && n.level != null) stopJukebox(n.level, e.getKey(), null);
				it.remove();
			}
		}
	}

	private static void tick(Taverns.Site site, Night n) {
		ServerLevel level = site.level();
		long dayTime = level.getDayTime(), now = level.getGameTime();
		long day = TavernEvening.day(dayTime);
		n.level = level;
		if (n.day != day) {
			n.day = day;
			n.performerNight = TavernMusic.performerNight(day, site.markerPos().pack());
			n.performer = null;
			n.playing = false;
			n.tune = Tunes.of(day, site.markerPos().pack());
			n.step = 0;
			n.notesPlayed = 0;
		}
		boolean performs = TavernMusic.performs(dayTime, night(n)) && site.noteBlock() != null && stageOf(site) != null;
		if (performs && n.performer == null) {
			n.performer = pick(site, day).orElse(null);
			if (n.performer != null) dev.villageheart.people.PeopleHooks.played(level.getServer(), n.performer); // #132
		}
		Villager performer = n.performer == null ? null : PERFORMERS.get(n.performer);
		n.playing = performs && performer != null && performer.isAlive() && performer.getBrain().isActive(dev.villageheart.worker.WorkerBrain.TAVERN)
				&& atStage(performer, stageOf(site));
		if (n.playing && now >= n.nextNoteAt) playNote(level, site, n, performer, now);
		jukebox(level, site, n, dayTime, now);
	}

	private static boolean night(Night n) { return performerNightForTest != null ? performerNightForTest : n.performerNight; }

	/** Tonight's performer: one of the goers in the room now (a goer that has not come yet cannot be picked). */
	private static java.util.Optional<UUID> pick(Taverns.Site site, long day) {
		List<UUID> here = new ArrayList<>();
		AABB box = new AABB(site.marker()).inflate(32);
		for (Villager v : site.level().getEntitiesOfClass(Villager.class, box,
				x -> x.isAlive() && x.getBrain().isActive(dev.villageheart.worker.WorkerBrain.TAVERN) && site.inside(x))) {
			here.add(v.getUUID());
			PERFORMERS.put(v.getUUID(), v);
		}
		java.util.Optional<UUID> p = TavernMusic.performer(here, day);
		PERFORMERS.keySet().retainAll(p.map(Set::of).orElse(Set.of()));
		return p;
	}

	private static void playNote(ServerLevel level, Taverns.Site site, Night n, Villager performer, long now) {
		n.nextNoteAt = now + Balance.TAVERN_NOTE_TICKS;
		int note = n.tune.note(n.step++);
		if (note == Tunes.REST) return;
		BlockPos nb = site.noteBlock();
		BlockState st = level.getBlockState(nb);
		var instrument = st.is(Blocks.NOTE_BLOCK) ? st.getValue(NoteBlock.INSTRUMENT) : net.minecraft.world.level.block.state.properties.NoteBlockInstrument.HARP;
		level.playSound(null, nb, instrument.getSoundEvent().value(), SoundSource.RECORDS, 3.0F, NoteBlock.getPitchFromNote(note));
		// the note particle takes its colour from the x speed when the count is 0, as the note block's own
		level.sendParticles(ParticleTypes.NOTE, performer.getX(), performer.getY() + performer.getBbHeight() + 0.4, performer.getZ(), 0, note / 24.0, 0, 0, 1);
		level.sendParticles(ParticleTypes.NOTE, nb.getX() + 0.5, nb.getY() + 1.2, nb.getZ() + 0.5, 0, note / 24.0, 0, 0, 1);
		if (n.step % 2 == 0) performer.swing(InteractionHand.MAIN_HAND, true);
		n.notesPlayed++;
	}

	/** Stal from an empty jukebox whenever nobody performs in the tavern hours; a player's disc is left alone. */
	private static void jukebox(ServerLevel level, Taverns.Site site, Night n, long dayTime, long now) {
		BlockPos jb = site.jukebox();
		if (jb == null || !level.isLoaded(jb)) return;
		if (!(level.getBlockEntity(jb) instanceof JukeboxBlockEntity box)) {
			n.jukeboxOn = false;
			return;
		}
		if (!box.getTheItem().isEmpty()) {
			n.jukeboxOn = false; // a disc went in: vanilla plays it, we do not touch it
			return;
		}
		boolean want = TavernMusic.jukeboxPlays(dayTime, n.playing);
		var stal = level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).getOrThrow(JukeboxSongs.STAL);
		if (want) {
			boolean over = n.jukeboxOn && now - n.jukeboxSince >= stal.value().lengthInTicks();
			if (!n.jukeboxOn || over || !box.getSongPlayer().isPlaying()) {
				box.getSongPlayer().play(level, stal);
				n.jukeboxOn = true;
				n.jukeboxSince = now;
			}
			// the block entity does not tick without a disc: the notes over the jukebox are ours
			if ((now - n.jukeboxSince) % 20 == 0) {
				level.sendParticles(ParticleTypes.NOTE, jb.getX() + 0.5, jb.getY() + 1.2, jb.getZ() + 0.5, 0, level.getRandom().nextInt(4) / 24.0, 0, 0, 1);
			}
		} else if (n.jukeboxOn) {
			stopJukebox(level, jb, box);
			n.jukeboxOn = false;
		}
	}

	private static void stopJukebox(ServerLevel level, BlockPos jb, @Nullable JukeboxBlockEntity known) {
		JukeboxBlockEntity box = known;
		if (box == null) {
			if (!level.isLoaded(jb) || !(level.getBlockEntity(jb) instanceof JukeboxBlockEntity b)) return;
			box = b;
		}
		if (box.getTheItem().isEmpty() && box.getSongPlayer().isPlaying()) box.getSongPlayer().stop(level, box.getBlockState());
	}

	// ---- for the goers (TavernVisit) ---------------------------------------------------------------------------------------------------

	/** The cell the performer stands on to play: the first standable floor cell beside the note block, or null. */
	static @Nullable BlockPos stageOf(Taverns.Site site) {
		BlockPos nb = site.noteBlock();
		if (nb == null) return null;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos c = nb.relative(d);
			if (site.floor().contains(c)) return c;
		}
		return null;
	}

	private static boolean atStage(Villager v, @Nullable BlockPos stage) {
		if (stage == null) return false;
		Vec3 c = Vec3.atBottomCenterOf(stage);
		double dx = v.getX() - c.x, dz = v.getZ() - c.z;
		return dx * dx + dz * dz <= 0.81 && Math.abs(v.getY() - c.y) < 0.6;
	}

	/** Where this goer stands to perform now, or null when it does not perform now. */
	static @Nullable BlockPos stage(ServerLevel level, Villager v, Taverns.Site site) {
		Night n = NIGHTS.get(site.marker());
		if (n == null || n.performer == null || !n.performer.equals(v.getUUID())) return null;
		if (!TavernMusic.performs(level.getDayTime(), night(n))) return null;
		PERFORMERS.put(v.getUUID(), v);
		return stageOf(site);
	}

	/** The villager performing at this tavern now, or null. */
	static @Nullable Villager performer(Taverns.Site site) {
		Night n = NIGHTS.get(site.marker());
		if (n == null || !n.playing || n.performer == null) return null;
		return PERFORMERS.get(n.performer);
	}

	/** A goer standing in the tavern: while someone performs, it hops now and then. */
	static void listen(ServerLevel level, Villager v, Taverns.Site site, long now) {
		Villager p = performer(site);
		if (p == null || p == v) return;
		if (v.onGround() && v.getRandom().nextInt(Balance.TAVERN_HOP_CHANCE) == 0) v.getJumpControl().jump();
	}
}
