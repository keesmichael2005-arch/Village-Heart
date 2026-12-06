package dev.villageheart.build;

import dev.villageheart.core.Balance;
import dev.villageheart.core.Rank;
import dev.villageheart.core.VillageState;
import dev.villageheart.build.net.BuildNetwork;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.core.blueprint.TableTexts;
import dev.villageheart.core.heart.Permission;
import dev.villageheart.core.heart.Permissions;
import dev.villageheart.heart.HeartActions;
import dev.villageheart.heart.net.HeartActionResultPayload;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.item.ModItems;
import dev.villageheart.world.VillageClaims;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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

	/** True when the player carries a Blueprint Book anywhere in their inventory (main, hotbar, armour, off hand). */
	public static boolean hasBook(ServerPlayer player) {
		return player.getInventory().contains(s -> s.is(ModItems.BLUEPRINT_BOOK));
	}

	/** Free "Get a Blueprint Book": for those who may start a blueprint, and only when they carry no book already. */
	public static void getBook(ServerPlayer player, int containerId) {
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
		if (Sandbox.isSandbox(player.level())) {
			reply(player, containerId, false, "in_sandbox", List.of());
			return;
		}
		if (hasBook(player)) {
			reply(player, containerId, false, "have_book", List.of());
			return;
		}
		Long last = LAST_TAKE.get(player.getUUID());
		if (last != null && now - last < Balance.BLUEPRINT_TAKE_COOLDOWN) {
			reply(player, containerId, false, "too_fast", List.of());
			return;
		}
		LAST_TAKE.put(player.getUUID(), now);
		ItemStack stack = BlueprintBookItem.empty();
		if (!player.getInventory().add(stack)) player.drop(stack, false);
		player.inventoryMenu.broadcastChanges(); // the open table menu has no inventory slots: tell the client now
		reply(player, containerId, true, "got_book", List.of());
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

	/** The sandbox and catalog buttons. Leaving needs no rank; everything else is for the Owner and Stewards. */
	public static void sandbox(ServerPlayer player, int containerId, String action, String arg) {
		MinecraftServer server = player.level().getServer();
		long now = server.getTickCount();
		if (!HeartActions.RATE.tryAcquire(player.getUUID(), now)) {
			reply(player, containerId, false, "too_fast", List.of());
			return;
		}
		boolean inside = Sandbox.isSandbox(player.level());
		if (action.equals("exit")) {
			if (inside) {
				player.closeContainer();
				Sandbox.leave(player);
				say(player, "left", List.of());
			}
			return;
		}
		BuildersTableMenu menu = menu(player, containerId);
		Optional<VillageState> village = VillageClaims.current(server);
		if (menu == null || village.isEmpty()) {
			reply(player, containerId, false, "stale", List.of());
			return;
		}
		if (!Sandbox.mayUse(server, player)) {
			reply(player, containerId, false, "no_sandbox", List.of());
			return;
		}
		switch (action) {
			case "enter" -> {
				if (inside) return;
				player.closeContainer();
				if (!Sandbox.enter(player)) say(player, "cannot_enter", List.of());
			}
			case "reset" -> {
				if (!inside) {
					reply(player, containerId, false, "need_sandbox", List.of());
					return;
				}
				Sandbox.clearPlot(Sandbox.level(server));
				reply(player, containerId, true, "reset_done", List.of());
			}
			case "save" -> {
				if (!inside) {
					reply(player, containerId, false, "need_sandbox", List.of());
					return;
				}
				Sandbox.Capture capture = Sandbox.capture(Sandbox.level(server));
				var result = PlayerBlueprintCapture.save(village.get().playerPlans(), arg, capture.blocks(), capture.kinds());
				if (!result.ok()) {
					reply(player, containerId, false, saveFail(result.message()), List.of());
					return;
				}
				VillageClaims.data(server).update(v -> v.withPlayerPlans(result.plans()));
				Sandbox.clearPlot(Sandbox.level(server));
				reply(player, containerId, true, "saved", List.of(result.saved().name()));
				if (capture.leftOut() > 0) say(player, "left_out", List.of(Integer.toString(capture.leftOut())));
				BuildNetwork.broadcastPlans(server);
				menu.markDirty();
			}
			case "edit" -> {
				Optional<PlayerPlan> plan = PlayerBlueprintCapture.byId(village.get().playerPlans(), arg);
				if (plan.isEmpty()) {
					reply(player, containerId, false, "unknown", List.of());
					return;
				}
				if (!inside) {
					player.closeContainer();
					if (!Sandbox.enter(player)) {
						say(player, "cannot_enter", List.of());
						return;
					}
				}
				Sandbox.stamp(Sandbox.level(server), plan.get());
				if (inside) reply(player, containerId, true, "edited", List.of(plan.get().name()));
				else say(player, "edited", List.of(plan.get().name()));
			}
			case "delete" -> {
				Optional<PlayerPlan> plan = PlayerBlueprintCapture.byId(village.get().playerPlans(), arg);
				if (plan.isEmpty()) {
					reply(player, containerId, false, "unknown", List.of());
					return;
				}
				VillageClaims.data(server).update(v -> v.withPlayerPlans(PlayerBlueprintCapture.delete(v.playerPlans(), arg)));
				if (inside) Sandbox.clearPlot(Sandbox.level(server));
				reply(player, containerId, true, "deleted", List.of(plan.get().name()));
				BuildNetwork.broadcastPlans(server);
				menu.markDirty();
			}
			default -> reply(player, containerId, false, "stale", List.of());
		}
	}

	/** Said on the action bar: for replies that come after the table screen has closed, or next to its footer. */
	private static void say(ServerPlayer player, String suffix, List<String> args) {
		player.displayClientMessage(Component.translatableWithFallback(TableTexts.key(suffix), TableTexts.english(suffix), args.toArray()), true);
	}

	private static String saveFail(String message) {
		if (message.contains("full")) return "full";
		if (message.contains("Nothing")) return "empty_plan";
		return "need_name";
	}
}
