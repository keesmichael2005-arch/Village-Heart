package dev.villageheart.market;

/** Test-only switches for the caravan (#91), reset by {@code VillageTestSupport.reset}. Production never sets them. */
public final class CaravanTestSwitch {
	private CaravanTestSwitch() {}

	/** Non-null: every trip is robbed (true) or never robbed (false), whatever the seeded roll says. */
	public static volatile Boolean forceRobbery;
	/** True: the caravan leaves the world at departure, without the walk out. */
	public static volatile boolean instantLeave;

	public static void reset() {
		forceRobbery = null;
		instantLeave = false;
	}
}
