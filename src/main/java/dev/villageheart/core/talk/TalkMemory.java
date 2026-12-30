package dev.villageheart.core.talk;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * What has been said (#162): when each player last heard a line and which lines, and when each villager last spoke. Runtime only, never saved.
 */
public final class TalkMemory {
	private static final class Listener {
		long lineAt = Long.MIN_VALUE, shovedAt = Long.MIN_VALUE, chatAt = Long.MIN_VALUE;
		/** Varies the gap after the last line. */
		double roll = 0.5;
		/** The lines heard, by pool, the latest last; and the conversations. */
		final Map<String, List<String>> lines = new HashMap<>();
		final List<Integer> chats = new ArrayList<>();
	}

	private final Map<UUID, Listener> listeners = new HashMap<>();
	private final Map<UUID, Long> spoke = new HashMap<>();

	private Listener listener(UUID player) { return listeners.computeIfAbsent(player, k -> new Listener()); }

	private static boolean over(long since, long gap, long now) { return since == Long.MIN_VALUE || now - since >= gap; }

	// ---- the gaps

	/** The player's gap for a line of this situation is over. Never with the setting Off. */
	public boolean playerReady(UUID player, Situation situation, TalkLevel level, long now) {
		if (level == TalkLevel.OFF) return false;
		Listener l = listeners.get(player);
		return l == null || over(situation == Situation.SHOVED ? l.shovedAt : l.lineAt, TalkRules.gap(situation, level, l.roll), now);
	}

	/** The villager has not spoken for {@link Balance#TALK_VILLAGER_GAP}; in a raid and when shoved it always may. */
	public boolean villagerReady(UUID villager, Situation situation, long now) {
		return situation == Situation.RAID || situation == Situation.SHOVED || villagerRested(villager, now);
	}

	public boolean villagerRested(UUID villager, long now) { return over(spoke.getOrDefault(villager, Long.MIN_VALUE), Balance.TALK_VILLAGER_GAP, now); }

	/** The player may hear another conversation. Never with the setting Off. */
	public boolean chatReady(UUID player, TalkLevel level, long now) {
		if (level == TalkLevel.OFF) return false;
		Listener l = listeners.get(player);
		return l == null || over(l.chatAt, TalkRules.chatGap(level), now);
	}

	/** A line of this situation was said to (or beside) the player: its gaps start again. {@code roll} in [0, 1) varies the next one. */
	public void heard(UUID player, Situation situation, long now, double roll) {
		Listener l = listener(player);
		l.lineAt = now;
		l.roll = roll;
		if (situation == Situation.SHOVED) l.shovedAt = now;
	}

	public void heardChat(UUID player, Conversation chat, long now) {
		Listener l = listener(player);
		l.chatAt = now;
		l.chats.remove((Integer) chat.number());
		l.chats.add(chat.number());
	}

	public void spoke(UUID villager, long now) {
		if (spoke.size() > 256) spoke.values().removeIf(at -> now - at >= Balance.TALK_VILLAGER_GAP);
		spoke.put(villager, now);
	}

	// ---- the pick

	/** The player heard this line. */
	public void used(UUID player, VoiceLine line) {
		List<String> heard = listener(player).lines.computeIfAbsent(line.situation() + "/" + line.voice(), k -> new ArrayList<>());
		heard.remove(line.id());
		heard.add(line.id());
	}

	/** One line of a pool (one situation, one voice): none of those the player heard last, half of the pool. {@code roll} in [0, 1). */
	public Optional<VoiceLine> pick(UUID player, List<VoiceLine> pool, double roll) {
		if (pool.isEmpty()) return Optional.empty();
		Listener l = listeners.get(player);
		List<String> heard = l == null ? List.of() : l.lines.getOrDefault(pool.get(0).situation() + "/" + pool.get(0).voice(), List.of());
		return choose(pool, latest(heard, pool.stream().map(VoiceLine::id).toList()), VoiceLine::id, roll);
	}

	/** A conversation for two villagers with these voices, either of them starting it, none of the player's latest ones. */
	public Optional<Conversation.Casting> pickChat(UUID player, List<Conversation> all, Voice first, Voice second, double roll) {
		List<Conversation.Casting> fits = new ArrayList<>();
		List<Integer> numbers = new ArrayList<>();
		for (Conversation c : all) {
			if (!c.fits(first, second) && !c.fits(second, first)) continue;
			numbers.add(c.number());
			if (c.fits(first, second)) fits.add(new Conversation.Casting(c, true));
			if (c.fits(second, first)) fits.add(new Conversation.Casting(c, false));
		}
		Listener l = listeners.get(player);
		return choose(fits, latest(l == null ? List.of() : l.chats, numbers), c -> c.chat().number(), roll);
	}

	/** Of the ones heard, the latest that are in this pool: half of the pool, rounded up, but never all of it. */
	private static <K> List<K> latest(List<K> heard, List<K> pool) {
		List<K> in = heard.stream().filter(pool::contains).toList();
		int n = Math.min((pool.size() + 1) / 2, pool.size() - 1);
		return in.subList(Math.max(0, in.size() - Math.max(0, n)), in.size());
	}

	private static <T, K> Optional<T> choose(List<T> from, List<K> not, java.util.function.Function<T, K> key, double roll) {
		List<T> free = from.stream().filter(t -> !not.contains(key.apply(t))).toList();
		if (free.isEmpty()) return Optional.empty();
		return Optional.of(free.get((int) Math.floor(Math.max(0, Math.min(0.999999, roll)) * free.size())));
	}

	// ---- forgetting

	public void forget(UUID player) { listeners.remove(player); }

	public void clear() {
		listeners.clear();
		spoke.clear();
	}
}
