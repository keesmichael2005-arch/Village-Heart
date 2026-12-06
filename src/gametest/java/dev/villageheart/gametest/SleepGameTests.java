package dev.villageheart.gametest;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;

/**
 * One player in bed is enough to skip the night on a server. The players are never joined, so the test level's clock and every
 * other test are untouched: only vanilla's own {@link SleepStatus} count is read, with the server's sleep percentage at 100.
 */
public class SleepGameTests {
	@GameTest(maxTicks = 20)
	public void onePlayerOfFourSkipsTheNight(GameTestHelper h) {
		ServerPlayer sleeper = player(h, "Sleeper");
		List<ServerPlayer> players = List.of(sleeper, player(h, "AwakeA"), player(h, "AwakeB"), player(h, "AwakeC"));
		SleepStatus status = new SleepStatus();

		status.update(players);
		h.assertFalse(status.areEnoughSleeping(100), "nobody in bed: the night stays");

		sleeper.setSleepingPos(h.absolutePos(new BlockPos(1, 1, 1)));
		status.update(players);
		h.assertValueEqual(1, status.amountSleeping(), "one player in bed");
		h.assertValueEqual(1, status.sleepersNeeded(100), "one sleeper needed at 100%");
		h.assertTrue(status.areEnoughSleeping(100), "one of four players in bed skips the night");
		h.succeed();
	}

	private static ServerPlayer player(GameTestHelper h, String name) {
		GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("sleep-test-" + name).getBytes()), name);
		return new ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile, ClientInformation.createDefault());
	}
}
