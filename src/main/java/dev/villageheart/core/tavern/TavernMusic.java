package dev.villageheart.core.tavern;

import dev.villageheart.core.Balance;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The music at the tavern (#116). One night in {@link Balance#TAVERN_PERFORMER_NIGHTS} (a roll of the day and the tavern) a random goer
 * performs at the note block from {@link Balance#TAVERN_PERFORM_START} until {@link Balance#TAVERN_LEAVE}. Whenever nobody performs in the
 * tavern hours ({@link Balance#TAVERN_MEET_END} to {@link Balance#TAVERN_LEAVE}), the tavern's empty jukebox plays Stal.
 */
public final class TavernMusic {
	private TavernMusic() {}

	/** True on the nights this tavern (its marker, packed) has a performer. */
	public static boolean performerNight(long day, long tavern) {
		return Math.floorMod(TavernEvening.mix(tavern ^ TavernEvening.mix(day + 0x5EED_7AE7L)), (long) Balance.TAVERN_PERFORMER_NIGHTS) == 0;
	}

	/** Tonight's performer among the goers at the tavern (by the day; the order of the list does not matter), or empty when there are none. */
	public static Optional<UUID> performer(List<UUID> goers, long day) {
		if (goers.isEmpty()) return Optional.empty();
		List<UUID> sorted = new ArrayList<>(goers);
		sorted.sort(null);
		int i = (int) Math.floorMod(TavernEvening.mix(day * 31 + 0x91A7L), (long) sorted.size());
		return Optional.of(sorted.get(i));
	}

	/** True while tonight's performer plays: a performer night, from {@link Balance#TAVERN_PERFORM_START} until {@link Balance#TAVERN_LEAVE}. */
	public static boolean performs(long dayTime, boolean performerNight) {
		long t = Math.floorMod(dayTime, (long) Balance.DAY_TICKS);
		return performerNight && t >= Balance.TAVERN_PERFORM_START && t < Balance.TAVERN_LEAVE;
	}

	/** True when the tavern's empty jukebox plays Stal: tavern hours and nobody performing. */
	public static boolean jukeboxPlays(long dayTime, boolean someonePerforms) {
		long t = Math.floorMod(dayTime, (long) Balance.DAY_TICKS);
		return !someonePerforms && t >= Balance.TAVERN_MEET_END && t < Balance.TAVERN_LEAVE;
	}
}
