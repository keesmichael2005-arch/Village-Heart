package dev.villageheart.gametest;

import static dev.villageheart.gametest.WorkerTestSupport.begin;
import static dev.villageheart.gametest.WorkerTestSupport.end;

import dev.villageheart.core.heart.VillagerNames;
import io.netty.channel.ChannelFutureListener;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.GameType;

/**
 * #111: an unhired villager's trade window is titled {@code <name> · <profession>}, the name being the one the Heart's Villagers tab
 * shows, so the player can tell which villager they trade with. Read off the real open-screen packet a player receives; the offers
 * packet (trades and level) is still sent as before.
 */
public class TradeWindowGameTests {
	private static final String YARD = BuildingTestSupport.YARD;

	private static final class Capture extends Connection {
		final List<Packet<?>> sent = new ArrayList<>();

		Capture() { super(PacketFlow.SERVERBOUND); }

		@Override
		public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
			sent.add(packet);
			super.send(packet, listener, flush);
		}
	}

	private static Villager farmer(GameTestHelper h, BlockPos rel, String customName) {
		Villager v = h.spawn(EntityType.VILLAGER, rel);
		v.setNoAi(true);
		v.setVillagerData(v.getVillagerData().withProfession(h.getLevel().registryAccess(), VillagerProfession.FARMER).withLevel(1));
		v.setVillagerXp(1); // a villager with xp keeps its profession without a job site
		if (customName != null) v.setCustomName(Component.literal(customName));
		h.assertFalse(v.getOffers().isEmpty(), "precondition: the farmer has trades");
		return v;
	}

	private static List<ClientboundOpenScreenPacket> screens(Capture c) {
		List<ClientboundOpenScreenPacket> out = new ArrayList<>();
		for (Packet<?> p : c.sent) if (p instanceof ClientboundOpenScreenPacket o) out.add(o);
		return out;
	}

	@GameTest(environment = "villageheart-gametest:trade_window_name", structure = YARD, skyAccess = true, maxTicks = 200)
	public void unhiredVillagerTradeWindowShowsNameAndProfession(GameTestHelper h) {
		begin(h);
		VillageTestSupport.reset(h);
		Capture capture = new Capture();
		ServerPlayer p = VillageTestSupport.player(h, "trader", GameType.SURVIVAL,
				(server, level, profile) -> new ServerPlayer(server, level, profile, ClientInformation.createDefault()), capture);
		BlockPos at = h.absolutePos(new BlockPos(4, 1, 4));
		p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		Villager plain = farmer(h, new BlockPos(5, 1, 4), null);
		Villager named = farmer(h, new BlockPos(3, 1, 4), "Ada");
		h.runAfterDelay(5, () -> {
			capture.sent.clear();
			plain.mobInteract(p, InteractionHand.MAIN_HAND);
			List<ClientboundOpenScreenPacket> opened = screens(capture);
			h.assertValueEqual(1, opened.size(), "trade windows opened for the plain farmer");
			h.assertValueEqual(VillagerNames.of(plain.getUUID()) + " · Farmer", opened.get(0).getTitle().getString(), "the plain farmer's title");
			long offers = capture.sent.stream().filter(x -> x instanceof ClientboundMerchantOffersPacket o && o.getVillagerLevel() == 1
					&& !o.getOffers().isEmpty()).count();
			h.assertValueEqual(1L, offers, "the trades and level 1 are still sent");
			p.closeContainer();

			capture.sent.clear();
			named.mobInteract(p, InteractionHand.MAIN_HAND);
			opened = screens(capture);
			h.assertValueEqual(1, opened.size(), "trade windows opened for Ada");
			h.assertValueEqual("Ada · Farmer", opened.get(0).getTitle().getString(), "a named farmer's title");
			p.closeContainer();
			VillageTestSupport.done(h);
			end(h);
		});
	}
}
