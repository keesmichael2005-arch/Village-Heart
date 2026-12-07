package dev.villageheart.core.walk;

/**
 * The trail a walker came by: its last positions, one for each block it moved, at most {@code capacity} of them. A walker with no route
 * forward, or below the surface, walks back along it to the last spot on the map and plans again.
 */
public final class Trail {
	private final long[] ring;
	private int head; // index of the next write
	private int size;

	public Trail(int capacity) { ring = new long[Math.max(1, capacity)]; }

	public int size() { return size; }

	public void clear() { size = 0; }

	/** Records where the walker stands, when it is at least a block from the last recorded spot. */
	public void record(int x, int y, int z) {
		if (size > 0) {
			long last = ring[(head - 1 + ring.length) % ring.length];
			if (Math.max(Math.abs(unpackX(last) - x), Math.max(Math.abs(unpackY(last) - y), Math.abs(unpackZ(last) - z))) < 1) return;
		}
		ring[head] = pack(x, y, z);
		head = (head + 1) % ring.length;
		if (size < ring.length) size++;
	}

	/** The spot {@code back} records before the newest (0 is the newest), packed with {@link #pack}. */
	public long back(int back) {
		if (back < 0 || back >= size) throw new IndexOutOfBoundsException(back);
		return ring[(head - 1 - back + 2 * ring.length) % ring.length];
	}

	/** Forgets the {@code n} newest records (the walker walked back past them). */
	public void dropNewest(int n) {
		int k = Math.min(n, size);
		size -= k;
		head = (head - k + ring.length) % ring.length;
	}

	public static long pack(int x, int y, int z) {
		return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
	}

	public static int unpackX(long p) { return (int) (p >> 38); }

	public static int unpackZ(long p) { return (int) (p << 26 >> 38); }

	public static int unpackY(long p) { return (int) (p << 52 >> 52); }
}
