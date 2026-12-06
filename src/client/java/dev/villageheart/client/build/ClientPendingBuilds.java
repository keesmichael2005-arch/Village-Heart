package dev.villageheart.client.build;

import dev.villageheart.build.net.PendingBuildsPayload;
import dev.villageheart.core.blueprint.PendingBuilds;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** The placed-but-unfinished village plans the server last told this client about (it only does while the Blueprint Book is held). */
@Environment(EnvType.CLIENT)
public final class ClientPendingBuilds {
	private ClientPendingBuilds() {}

	private static List<PendingBuilds.Entry> builds = List.of();

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(PendingBuildsPayload.TYPE, (payload, ctx) -> builds = List.copyOf(payload.builds()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> builds = List.of());
	}

	public static List<PendingBuilds.Entry> all() { return builds; }
}
