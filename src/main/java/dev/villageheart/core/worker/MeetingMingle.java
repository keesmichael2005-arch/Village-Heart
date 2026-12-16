package dev.villageheart.core.worker;

import dev.villageheart.core.walk.WalkMap;
import java.util.List;

/** Stub: the bell meeting's milling about (#92). */
public final class MeetingMingle {
	public static final double BESIDE_BELL = 1.5;
	public static final double STROLL_MIN = 2.0;

	private MeetingMingle() {}

	public static boolean near(double dx, double dy, double dz) { return false; }

	public static boolean tooFar(double dx, double dy, double dz) { return false; }

	public static List<Long> strollCells(WalkMap map, int bx, int by, int bz) { return List.of(); }

	public static long pickStroll(List<Long> cells, double x, double z, double roll) { return WalkMap.NONE; }
}
