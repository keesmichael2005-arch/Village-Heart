package dev.villageheart.build.net;

import dev.villageheart.build.BlueprintBookActions;
import dev.villageheart.build.BlueprintUse;
import dev.villageheart.build.BuildersTableActions;
import dev.villageheart.build.Schematics;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.blueprint.MaterialList;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.core.heart.HeartLimits;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Payload registration and the server-side receivers of the Builder's Table and the Blueprint Book (common init). */
public final class BuildNetwork {
	private BuildNetwork() {}

	/** A client may ask for the list, or for one plan, this often. */
	private static final int REQUEST_TICKS = 10;
	private static final Map<UUID, Long> LIST_ASKED = new HashMap<>();
	private static final Map<UUID, Long> PLAN_ASKED = new HashMap<>();

	public static void register() {
		PayloadTypeRegistry.playS2C().register(BuildersTableSnapshotPayload.TYPE, BuildersTableSnapshotPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(GetBookPayload.TYPE, GetBookPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(CancelBuildPayload.TYPE, CancelBuildPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SelectBookBlueprintPayload.TYPE, SelectBookBlueprintPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RequestSchematicsPayload.TYPE, RequestSchematicsPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SchematicSyncPayload.TYPE, SchematicSyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SandboxActionPayload.TYPE, SandboxActionPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(NudgeBlueprintPayload.TYPE, NudgeBlueprintPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RequestPlayerPlansPayload.TYPE, RequestPlayerPlansPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RequestPlanPayload.TYPE, RequestPlanPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(PlanListPayload.TYPE, PlanListPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(PlanDataPayload.TYPE, PlanDataPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(PendingBuildsPayload.TYPE, PendingBuildsPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(GetBookPayload.TYPE,
				(p, ctx) -> BuildersTableActions.getBook(ctx.player(), p.containerId()));
		ServerPlayNetworking.registerGlobalReceiver(CancelBuildPayload.TYPE,
				(p, ctx) -> BuildersTableActions.cancel(ctx.player(), p.containerId(), p.buildId()));
		ServerPlayNetworking.registerGlobalReceiver(SelectBookBlueprintPayload.TYPE,
				(p, ctx) -> BlueprintBookActions.select(ctx.player(), p.hand(), p.blueprintId()));
		ServerPlayNetworking.registerGlobalReceiver(RequestSchematicsPayload.TYPE,
				(p, ctx) -> Schematics.send(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(SandboxActionPayload.TYPE,
				(p, ctx) -> BuildersTableActions.sandbox(ctx.player(), p.containerId(), p.action(), p.arg()));
		ServerPlayNetworking.registerGlobalReceiver(NudgeBlueprintPayload.TYPE,
				(p, ctx) -> BlueprintUse.nudge(ctx.player(), p.interactionHand(), p.dx(), p.dz()));
		ServerPlayNetworking.registerGlobalReceiver(RequestPlayerPlansPayload.TYPE, (p, ctx) -> {
			if (mayAsk(LIST_ASKED, ctx.player())) sendPlans(ctx.player());
		});
		ServerPlayNetworking.registerGlobalReceiver(RequestPlanPayload.TYPE, (p, ctx) -> sendPlan(ctx.player(), p.id()));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendPlans(handler.getPlayer()));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			LIST_ASKED.clear();
			PLAN_ASKED.clear();
			BlueprintUse.reset();
			dev.villageheart.build.PendingBuildsSync.reset();
		});
	}

	private static boolean mayAsk(Map<UUID, Long> asked, ServerPlayer player) {
		long now = player.level().getServer().getTickCount();
		Long last = asked.get(player.getUUID());
		if (last != null && now >= last && now - last < REQUEST_TICKS) return false;
		asked.put(player.getUUID(), now);
		return true;
	}

	/** After a plan was saved or deleted: everyone's book is told. */
	public static void broadcastPlans(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) sendPlans(player);
	}

	private static void sendPlans(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, PlanListPayload.TYPE)) return;
		Optional<VillageState> village = VillageClaims.current(player.level().getServer());
		List<PlanListPayload.Summary> list = new ArrayList<>();
		if (village.isPresent()) {
			for (PlayerPlan plan : village.get().playerPlans()) {
				if (list.size() >= PlayerBlueprintCapture.MAX_PLANS) break;
				list.add(summary(plan));
			}
		}
		HeartNetwork.send(player, new PlanListPayload(list));
	}

	private static PlanListPayload.Summary summary(PlayerPlan plan) {
		List<String> lines = new ArrayList<>();
		for (MaterialList.Line l : plan.materials().lines()) {
			if (lines.size() >= PlanListPayload.MAX_LINES) break;
			lines.add(HeartLimits.cut(l.material().words(l.count()), 60));
		}
		return new PlanListPayload.Summary(HeartLimits.cut(plan.id(), HeartLimits.MAX_ID), HeartLimits.cut(plan.name(), HeartLimits.MAX_NAME),
				plan.width(), plan.height(), plan.depth(), plan.hashCode(), lines);
	}

	private static void sendPlan(ServerPlayer player, String id) {
		if (!mayAsk(PLAN_ASKED, player) || !ServerPlayNetworking.canSend(player, PlanDataPayload.TYPE)) return;
		VillageClaims.current(player.level().getServer())
				.flatMap(v -> PlayerBlueprintCapture.byId(v.playerPlans(), id))
				.ifPresent(plan -> HeartNetwork.send(player, new PlanDataPayload(plan, plan.hashCode())));
	}
}
