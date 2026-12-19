package dev.villageheart.heart;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.world.VillageClaims;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * {@code /villageheart heart home} (operators, level 2, #146): sends a packed Heart home by the same rule as a lost item. For a Packed Heart
 * that is gone without a trace ({@code /clear}, the creative-mode trash slot), which the mod cannot see.
 */
public final class HeartMoveCommands {
	private HeartMoveCommands() {}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(build()));
	}

	static LiteralArgumentBuilder<CommandSourceStack> build() {
		return Commands.literal("villageheart").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("heart").then(Commands.literal("home").executes(HeartMoveCommands::home)));
	}

	private static int home(CommandContext<CommandSourceStack> ctx) {
		var server = ctx.getSource().getServer();
		boolean packed = VillageClaims.current(server).map(v -> v.packed()).orElse(false);
		if (!packed) {
			ctx.getSource().sendFailure(Component.translatable("message.villageheart.heart.not_packed"));
			return 0;
		}
		Optional<HeartLocation> home = HeartMoves.sendHome(server);
		if (home.isEmpty()) {
			ctx.getSource().sendFailure(Component.translatable("message.villageheart.heart.home_failed"));
			return 0;
		}
		HeartLocation h = home.get();
		ctx.getSource().sendSuccess(() -> Component.translatable("message.villageheart.heart.home_done", h.x(), h.y(), h.z()), true);
		return 1;
	}
}
