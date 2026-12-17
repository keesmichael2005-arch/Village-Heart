package dev.villageheart.tavern;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import org.jetbrains.annotations.Nullable;

/** The music at the tavern (#116). */
public final class TavernMusic {
	private TavernMusic() {}

	/** Where this goer stands to perform tonight, or null when it does not perform now. */
	static @Nullable BlockPos stage(ServerLevel level, Villager v, Taverns.Site site) { return null; }

	/** The villager performing at this tavern now, or null. */
	static @Nullable Villager performer(Taverns.Site site) { return null; }

	/** A goer standing at its spot hears the music. */
	static void listen(ServerLevel level, Villager v, Taverns.Site site, long now) {}

	/** A goer left the tavern. */
	static void leave(Villager v) {}
}
