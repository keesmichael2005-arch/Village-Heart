package dev.villageheart.appeal;

import dev.villageheart.building.Buildings;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.economy.PayResult;
import dev.villageheart.economy.VillageDawn;
import net.minecraft.server.MinecraftServer;

/** Village appeal (#134), the glue: at each dawn every House is checked (and so scored) again. Server thread only. */
public final class VillageAppeal {
	public static final String ID = "villageheart:appeal";

	private VillageAppeal() {}

	public static void register() {
		VillageDawn.register(ID, VillageAppeal::onDawn);
	}

	static void onDawn(MinecraftServer server, VillageState village, long day, PayResult wages) {
		Buildings.requestType(server, BuildingType.HOUSE);
	}
}
