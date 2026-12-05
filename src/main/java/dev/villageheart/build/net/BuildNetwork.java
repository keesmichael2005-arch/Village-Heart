package dev.villageheart.build.net;

import dev.villageheart.build.BlueprintBookActions;
import dev.villageheart.build.BlueprintUse;
import dev.villageheart.build.BuildersTableActions;
import dev.villageheart.build.Schematics;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.world.VillageClaims;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** Payload registration and the server-side receivers of the Builder's Table (common init). */
public final class BuildNetwork {
	private BuildNetwork() {}

	public static void register() {
		PayloadTypeRegistry.playS2C().register(BuildersTableSnapshotPayload.TYPE, BuildersTableSnapshotPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(TakeBlueprintPayload.TYPE, TakeBlueprintPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(CancelBuildPayload.TYPE, CancelBuildPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SelectBookBlueprintPayload.TYPE, SelectBookBlueprintPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RequestSchematicsPayload.TYPE, RequestSchematicsPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SchematicSyncPayload.TYPE, SchematicSyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SandboxActionPayload.TYPE, SandboxActionPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(NudgeBlueprintPayload.TYPE, NudgeBlueprintPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(RequestPlayerPlansPayload.TYPE, RequestPlayerPlansPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(PlayerPlansSyncPayload.TYPE, PlayerPlansSyncPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TakeBlueprintPayload.TYPE,
				(p, ctx) -> BuildersTableActions.take(ctx.player(), p.containerId(), p.blueprintId()));
		ServerPlayNetworking.registerGlobalReceiver(CancelBuildPayload.TYPE,
				(p, ctx) -> BuildersTableActions.cancel(ctx.player(), p.containerId(), p.buildId()));
		ServerPlayNetworking.registerGlobalReceiver(SelectBookBlueprintPayload.TYPE,
				(p, ctx) -> BlueprintBookActions.select(ctx.player(), p.hand(), p.blueprintId()));
		ServerPlayNetworking.registerGlobalReceiver(RequestSchematicsPayload.TYPE,
				(p, ctx) -> Schematics.send(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(SandboxActionPayload.TYPE,
				(p, ctx) -> BuildersTableActions.sandbox(ctx.player(), p.containerId(), p.action(), p.arg()));
		ServerPlayNetworking.registerGlobalReceiver(NudgeBlueprintPayload.TYPE,
				(p, ctx) -> BlueprintUse.nudge(ctx.player(), p.interactionHand(), p.ground()));
		ServerPlayNetworking.registerGlobalReceiver(RequestPlayerPlansPayload.TYPE,
				(p, ctx) -> sendPlans(ctx.player()));
	}

	static void sendPlans(net.minecraft.server.level.ServerPlayer player) {
		var village = VillageClaims.current(player.level().getServer());
		java.util.List<PlayerPlansSyncPayload.Entry> entries = new java.util.ArrayList<>();
		if (village.isPresent()) {
			for (var plan : village.get().playerPlans()) {
				entries.add(new PlayerPlansSyncPayload.Entry(plan.id(), PlayerBlueprintCapture.encode(plan)));
			}
		}
		HeartNetwork.send(player, new PlayerPlansSyncPayload(entries));
	}
}
