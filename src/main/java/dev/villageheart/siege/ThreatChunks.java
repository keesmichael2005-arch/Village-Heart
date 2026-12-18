package dev.villageheart.siege;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.Balance;
import dev.villageheart.core.siege.ChunkHolds;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * The chunks the zombie siege (its spawn cells) and a pending raid (the ring vanilla spawns on) need loaded and entity-ticking (#107).
 * They were force-loaded with {@code setChunkForced} and never let go, so they stayed loaded and ticking for good and were saved
 * with the world. Now each is held by this mod's own ticket: the same level as a force-load, never saved, let go by its owner when
 * the siege or the raid is over, and running out {@link Balance#THREAT_CHUNK_TICKET_TICKS} after its last refresh if the owner
 * never gets there (a claim broken mid-siege).
 */
public final class ThreatChunks {
	public enum Owner { SIEGE, RAID }

	/** Loads and simulates like vanilla's {@code FORCED} ({@code FLAG_PERSIST} left out), with a timeout. */
	public static final TicketType TICKET = new TicketType(Balance.THREAT_CHUNK_TICKET_TICKS,
			TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
	/** {@code addTicketWithRadius} puts the ticket at level 33 - radius: 31 is entity-ticking, the level of a force-load. */
	private static final int RADIUS = 2;

	private static final ChunkHolds<Owner> HOLDS = new ChunkHolds<>(Owner.class);
	private static ServerLevel level;

	private ThreatChunks() {}

	public static void register() {
		Registry.register(BuiltInRegistries.TICKET_TYPE, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "threat_chunk"), TICKET);
		// Tickets go with the server; only the bookkeeping is left to drop.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			HOLDS.releaseAll();
			level = null;
		});
	}

	/** Loads the chunk now and keeps it entity-ticking for {@code owner}. */
	public static void hold(ServerLevel in, Owner owner, int cx, int cz) {
		if (level != null && level != in) releaseAll();
		level = in;
		in.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, true);
		if (HOLDS.add(owner, cx, cz)) in.getChunkSource().addTicketWithRadius(TICKET, new ChunkPos(cx, cz), RADIUS);
	}

	/** Called every tick while {@code owner} still needs its chunks: refreshes their tickets every {@link Balance#THREAT_CHUNK_REFRESH_TICKS}. */
	public static void keep(ServerLevel in, Owner owner) {
		if (level != in || in.getGameTime() % Balance.THREAT_CHUNK_REFRESH_TICKS != 0) return;
		for (long k : HOLDS.held(owner)) {
			in.getChunkSource().addTicketWithRadius(TICKET, new ChunkPos(ChunkHolds.x(k), ChunkHolds.z(k)), RADIUS);
		}
	}

	/** {@code owner} is done: the chunks no other owner holds lose their ticket. */
	public static void release(Owner owner) {
		if (level == null) return;
		remove(HOLDS.release(owner));
	}

	public static void releaseAll() {
		if (level == null) return;
		remove(HOLDS.releaseAll());
	}

	public static Set<Long> held(Owner owner) { return HOLDS.held(owner); }

	private static void remove(List<Long> chunks) {
		for (long k : chunks) level.getChunkSource().removeTicketWithRadius(TICKET, new ChunkPos(ChunkHolds.x(k), ChunkHolds.z(k)), RADIUS);
		if (HOLDS.isEmpty()) level = null;
	}
}
