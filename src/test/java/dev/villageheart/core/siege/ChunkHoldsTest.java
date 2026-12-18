package dev.villageheart.core.siege;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** #107: the siege and the raid ring each let go of their own chunks, and a chunk both hold stays until the second lets go. */
class ChunkHoldsTest {
	enum Owner { SIEGE, RAID }

	@Test
	void keyMatchesChunkPosAsLongForNegativeChunks() {
		long k = ChunkHolds.key(-3, 7);
		assertEquals((-3 & 0xffffffffL) | ((long) 7 << 32), k);
		assertEquals(-3, ChunkHolds.x(k));
		assertEquals(7, ChunkHolds.z(k));
		assertEquals(-113359, ChunkHolds.z(ChunkHolds.key(599695, -113359)));
	}

	@Test
	void onlyTheFirstHolderAddsATicket() {
		ChunkHolds<Owner> holds = new ChunkHolds<>(Owner.class);
		assertTrue(holds.add(Owner.SIEGE, 1, 2));
		assertFalse(holds.add(Owner.SIEGE, 1, 2), "the same owner again");
		assertFalse(holds.add(Owner.RAID, 1, 2), "a second owner");
		assertTrue(holds.add(Owner.RAID, 5, 5));
	}

	@Test
	void releaseFreesOnlyChunksNoOtherOwnerHolds() {
		ChunkHolds<Owner> holds = new ChunkHolds<>(Owner.class);
		holds.add(Owner.SIEGE, 1, 2);
		holds.add(Owner.SIEGE, 3, 4);
		holds.add(Owner.RAID, 3, 4);
		assertEquals(List.of(ChunkHolds.key(1, 2)), holds.release(Owner.SIEGE));
		assertEquals(Set.of(), holds.held(Owner.SIEGE));
		assertEquals(Set.of(ChunkHolds.key(3, 4)), holds.all());
		assertEquals(List.of(ChunkHolds.key(3, 4)), holds.release(Owner.RAID));
		assertTrue(holds.isEmpty());
		assertEquals(List.of(), holds.release(Owner.RAID), "releasing twice frees nothing");
	}

	@Test
	void releaseAllReturnsEachChunkOnce() {
		ChunkHolds<Owner> holds = new ChunkHolds<>(Owner.class);
		holds.add(Owner.SIEGE, 1, 1);
		holds.add(Owner.RAID, 1, 1);
		holds.add(Owner.RAID, 2, 2);
		assertEquals(List.of(ChunkHolds.key(1, 1), ChunkHolds.key(2, 2)), holds.releaseAll());
		assertTrue(holds.isEmpty());
	}
}
