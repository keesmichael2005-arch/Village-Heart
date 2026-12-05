package dev.villageheart.build;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Rank;
import dev.villageheart.core.VillageState;
import dev.villageheart.core.blueprint.Blueprint;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.TableTexts;
import dev.villageheart.core.heart.Permission;
import dev.villageheart.core.heart.Permissions;
import dev.villageheart.heart.HeartActions;
import dev.villageheart.heart.net.HeartActionResultPayload;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.world.VillageClaims;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Server side of the Builder's Table actions (plan 3.7). Every receiver calls one of these: rate limit first (the Heart's bucket), then the
 * open menu and its village, then the rank re-read from the current village ({@link Permission#START_BLUEPRINT}), the tier and the build
 * limit, then the action and a reply the screen shows in its footer. Nothing a client sends is trusted.
 */
public final class BuildersTableActions {
	private BuildersTableActions() {}

	private static final Map<UUID, Long> LAST_TAKE = new HashMap<>();

	public static void reset() { LAST_TAKE.clear(); }

	private static BuildersTableMenu menu(ServerPlayer player, int containerId) {
		return player.containerMenu instanceof BuildersTableMenu m && m.containerId == containerId && m.nearTable(player) && m.epochCurrent() ? m : null;
	}

	private static void reply(ServerPlayer player, int containerId, boolean ok, String suffix, List<String> args) {
		HeartNetwork.send(player, new HeartActionResultPayload(containerId, ok, TableTexts.key(suffix), TableTexts.english(suffix), args));
	}

	public static void take(ServerPlayer player, int containerId, String blueprintId) {
		var server = player.level().getServer();
		long now = server.getTickCount();
		if (!HeartActions.RATE.tryAcquire(player.getUUID(), now)) {
			reply(player, containerId, false, "too_fast", List.of());
			return;
		}
		BuildersTableMenu menu = menu(player, containerId);
		Optional<VillageState> village = VillageClaims.current(server);
		if (menu == null || village.isEmpty()) {
			reply(player, containerId, false, "stale", List.of());
			return;
		}
		Rank rank = village.get().rankOf(player.getUUID());
		if (!Permissions.allows(rank, Permission.START_BLUEPRINT)) {
			reply(player, containerId, false, "no_permission", List.of());
			return;
		}
		Optional<Blueprint> bp = PlayerBlueprintCapture.resolve(blueprintId, village.get().playerPlans());
		if (bp.isEmpty()) {
			reply(player, containerId, false, "unknown", List.of());
			return;
		}
		if (village.get().tier().compareTo(bp.get().tier()) < 0) {
			reply(player, containerId, false, "locked", List.of(bp.get().tier().displayName()));
			return;
		}
		Long last = LAST_TAKE.get(player.getUUID());
		if (last != null && now - last < Balance.BLUEPRINT_TAKE_COOLDOWN) {
			reply(player, containerId, false, "too_fast", List.of());
			return;
		}
		LAST_TAKE.put(player.getUUID(), now);
		ItemStack stack = BlueprintItem.of(bp.get(), village.get().playerPlans());
		if (!player.getInventory().add(stack)) player.drop(stack, false);
		player.inventoryMenu.broadcastChanges(); // the open table menu has no inventory slots: tell the client now
		reply(player, containerId, true, "taken", List.of(bp.get().name()));
		menu.markDirty();
	}

	public static void cancel(ServerPlayer player, int containerId, UUID buildId) {
		var server = player.level().getServer();
		long now = server.getTickCount();
		if (!HeartActions.RATE.tryAcquire(player.getUUID(), now)) {
			reply(player, containerId, false, "too_fast", List.of());
			return;
		}
		BuildersTableMenu menu = menu(player, containerId);
		Optional<VillageState> village = VillageClaims.current(server);
		if (menu == null || village.isEmpty()) {
			reply(player, containerId, false, "stale", List.of());
			return;
		}
		if (!Permissions.allows(village.get().rankOf(player.getUUID()), Permission.START_BLUEPRINT)) {
			reply(player, containerId, false, "no_permission", List.of());
			return;
		}
		if (!BuildJobs.cancel(server, buildId)) {
			reply(player, containerId, false, "no_such_build", List.of());
			return;
		}
		reply(player, containerId, true, "cancelled", List.of());
		menu.markDirty();
	}

	public static void sandbox(ServerPlayer player, int containerId, String action, String arg) {
		var server = player.level().getServer();
		long now = server.getTickCount();
		if (!HeartActions.RATE.tryAcquire(player.getUUID(), now)) {
			reply(player, containerId, false, "too_fast", List.of());
			return;
		}
		BuildersTableMenu menu = menu(player, containerId);
		Optional<VillageState> village = VillageClaims.current(server);
		if (menu == null || village.isEmpty()) {
			reply(player, containerId, false, "stale", List.of());
			return;
		}
		if (!Permissions.allows(village.get().rankOf(player.getUUID()), Permission.START_BLUEPRINT)) {
			reply(player, containerId, false, "no_sandbox", List.of());
			return;
		}
		var level = Sandbox.level(server);
		switch (action) {
			case "enter" -> {
				player.closeContainer();
				Sandbox.enter(player);
				reply(player, containerId, true, "entered", List.of());
			}
			case "exit" -> {
				player.closeContainer();
				Sandbox.leave(player);
				reply(player, containerId, true, "left", List.of());
			}
			case "reset" -> {
				if (level != null) Sandbox.clearPlot(level);
				reply(player, containerId, true, "reset_done", List.of());
			}
			case "save" -> {
				if (level == null) {
					reply(player, containerId, false, "stale", List.of());
					return;
				}
				var result = PlayerBlueprintCapture.save(village.get().playerPlans(), arg, Sandbox.capture(level));
				VillageClaims.data(server).update(v -> v.withPlayerPlans(result.plans()));
				if (result.ok()) Sandbox.clearPlot(level);
				reply(player, containerId, result.ok(), result.ok() ? "saved" : saveFail(result.message()),
						result.ok() ? List.of(arg == null ? "" : arg.strip()) : List.of());
				menu.markDirty();
			}
			case "edit" -> {
				var plan = PlayerBlueprintCapture.byId(village.get().playerPlans(), arg);
				if (plan.isEmpty() || level == null) {
					reply(player, containerId, false, "unknown", List.of());
					return;
				}
				if (!Sandbox.isSandbox(player.level())) {
					player.closeContainer();
					Sandbox.enter(player);
					level = Sandbox.level(server);
				}
				if (level != null) Sandbox.stamp(level, plan.get());
				reply(player, containerId, true, "edited", List.of(plan.get().name()));
			}
			case "delete" -> {
				var plan = PlayerBlueprintCapture.byId(village.get().playerPlans(), arg);
				VillageClaims.data(server).update(v -> v.withPlayerPlans(PlayerBlueprintCapture.delete(v.playerPlans(), arg)));
				if (level != null) Sandbox.clearPlot(level);
				reply(player, containerId, true, "deleted", List.of(plan.map(p -> p.name()).orElse(arg)));
				menu.markDirty();
			}
			default -> reply(player, containerId, false, "stale", List.of());
		}
	}

	private static String saveFail(String message) {
		if (message.contains("full")) return "full";
		if (message.contains("Nothing")) return "empty_plan";
		return "need_name";
	}
}
