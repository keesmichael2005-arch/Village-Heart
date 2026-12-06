package dev.villageheart.client.build;

import dev.villageheart.build.BlueprintItem;
import dev.villageheart.build.net.PlanDataPayload;
import dev.villageheart.build.net.PlanListPayload;
import dev.villageheart.build.net.RequestPlanPayload;
import dev.villageheart.core.blueprint.PlayerPlan;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jetbrains.annotations.Nullable;

/** What this client knows of the village's saved plans: the list the server sends, and the blocks of the plans it has asked for. */
@Environment(EnvType.CLIENT)
public final class ClientPlayerPlans {
	private ClientPlayerPlans() {}

	private static final int ASK_AGAIN_TICKS = 40;

	private record Cached(int rev, PlayerPlan plan) {}

	private static List<PlanListPayload.Summary> list = List.of();
	private static final Map<String, Cached> PLANS = new HashMap<>();
	private static final Map<String, Long> ASKED = new HashMap<>();
	private static long ticks;

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(PlanListPayload.TYPE, (payload, ctx) -> {
			list = List.copyOf(payload.plans());
			PLANS.keySet().removeIf(id -> summary(id).isEmpty());
		});
		ClientPlayNetworking.registerGlobalReceiver(PlanDataPayload.TYPE, (payload, ctx) ->
				PLANS.put(payload.plan().id(), new Cached(payload.rev(), payload.plan())));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			list = List.of();
			PLANS.clear();
			ASKED.clear();
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> ticks++);
		BlueprintItem.planMaterials = id -> summary(id).map(PlanListPayload.Summary::materials).orElse(List.of());
	}

	public static List<PlanListPayload.Summary> all() { return list; }

	public static Optional<PlanListPayload.Summary> summary(String id) {
		for (PlanListPayload.Summary s : list) if (s.id().equals(id)) return Optional.of(s);
		return Optional.empty();
	}

	/** The blocks of a saved plan, or null while they are on the way (this asks for them). */
	@Nullable
	public static PlayerPlan plan(String id) {
		Optional<PlanListPayload.Summary> summary = summary(id);
		if (summary.isEmpty()) return null;
		Cached have = PLANS.get(id);
		if (have != null && have.rev() == summary.get().rev()) return have.plan();
		Long last = ASKED.get(id);
		if ((last == null || ticks - last >= ASK_AGAIN_TICKS) && ClientPlayNetworking.canSend(RequestPlanPayload.TYPE)) {
			ASKED.put(id, ticks);
			ClientPlayNetworking.send(new RequestPlanPayload(id));
		}
		return null;
	}
}
