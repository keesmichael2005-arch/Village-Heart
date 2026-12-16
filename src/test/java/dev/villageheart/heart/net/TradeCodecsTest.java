package dev.villageheart.heart.net;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Rank;
import dev.villageheart.core.heart.HeartAction;
import dev.villageheart.core.heart.Permission;
import dev.villageheart.core.heart.Permissions;
import dev.villageheart.core.heart.Rejection;
import dev.villageheart.core.heart.TradeView;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Caravans step 7: the Trade tab on the wire and its actions (#91). */
class TradeCodecsTest {
	@Test
	void tradeViewRoundTrips() {
		TradeView v = new TradeView(2, 1, 4, 2, false, 1, 15, List.of(new TradeView.PriceRow("minecraft:oak_log", 40, 0.11, 2, 2, 1, 10)), 3,
				List.of(new TradeView.OfferRow(5, "Ashford", "minecraft:glass", 32, 2, true, 1),
						new TradeView.OfferRow(6, "Ironvale", "minecraft:coal", 16, 3, false, 3)), 1, 54, 2,
				List.of(new TradeView.RumourRow("Ironvale", "minecraft:coal", false)), new TradeView.LastTrip(3, 100, 7, 1, true, false, 2, 12, 5, 40),
				List.of(new TradeView.ContractRow(9, true, "Ashford", 1, List.of(new TradeView.GoodRow("minecraft:wheat", 64, 20),
						new TradeView.GoodRow("minecraft:glass", 16, 0)), 20, 5)),
				List.of(new TradeView.PostedRow(2, "minecraft:iron_ingot", 24, 30, 6, 8, 1.15, true)));
		ByteBuf buf = Unpooled.buffer();
		HeartCodecs.TRADE.encode(buf, v);
		assertEquals(v, HeartCodecs.TRADE.decode(buf));
		ByteBuf empty = Unpooled.buffer();
		HeartCodecs.TRADE.encode(empty, TradeView.EMPTY);
		assertEquals(TradeView.EMPTY, HeartCodecs.TRADE.decode(empty));
	}

	@Test
	void payloadMapsToActions() {
		assertEquals(new HeartAction.SetExportRule("minecraft:sand", 2, 0), TradeActionPayload.rule(1, "minecraft:sand", 2, 0).action());
		assertEquals(new HeartAction.ToggleOrder(7), TradeActionPayload.order(1, 7).action());
		assertEquals(new HeartAction.SetSendGuard(false), TradeActionPayload.guard(1, false).action());
		ByteBuf buf = Unpooled.buffer();
		TradeActionPayload p = TradeActionPayload.rule(3, "minecraft:sand", 1, 48);
		TradeActionPayload.CODEC.encode(buf, p);
		assertEquals(p, TradeActionPayload.CODEC.decode(buf));
	}

	@Test
	void contractActionsMapAndAreChecked() {
		assertEquals(new HeartAction.AcceptContract(12), TradeActionPayload.accept(1, 12).action());
		assertEquals(new HeartAction.PostContract("minecraft:wheat", 64, 9, 2), TradeActionPayload.post(1, "minecraft:wheat", 64, 9, 2).action());
		assertEquals(new HeartAction.CancelPosted(3), TradeActionPayload.cancelPosted(1, 3).action());
		ByteBuf buf = Unpooled.buffer();
		TradeActionPayload p = TradeActionPayload.post(4, "minecraft:diamond", 3, 12, 3);
		TradeActionPayload.CODEC.encode(buf, p);
		assertEquals(p, TradeActionPayload.CODEC.decode(buf));
		assertEquals(Permission.SET_TRADE, new HeartAction.PostContract("minecraft:wheat", 1, 1, 1).permission());
		assertEquals(Permission.SET_TRADE, new HeartAction.AcceptContract(1).permission());
		assertEquals(Permission.SET_TRADE, new HeartAction.CancelPosted(1).permission());
		assertTrue(new HeartAction.PostContract("minecraft:wheat", 64, 9, 3).malformed().isEmpty());
		assertEquals(Rejection.BAD_POST, new HeartAction.PostContract("minecraft:wheat", 64, 9, 4).malformed().orElseThrow(), "due at most 3 ahead");
		assertEquals(Rejection.BAD_POST, new HeartAction.PostContract("minecraft:wheat", 0, 9, 1).malformed().orElseThrow());
		assertEquals(Rejection.BAD_POST, new HeartAction.PostContract("minecraft:wheat", 64, 0, 1).malformed().orElseThrow());
		assertEquals(Rejection.BAD_POST, new HeartAction.PostContract("wheat", 64, 9, 1).malformed().orElseThrow());
		assertEquals(Rejection.NO_CONTRACT, new HeartAction.AcceptContract(-1).malformed().orElseThrow());
		assertEquals(Rejection.CANNOT_CANCEL, new HeartAction.CancelPosted(-1).malformed().orElseThrow());
	}

	@Test
	void stewardsSetTradeAndBadValuesAreRefused() {
		assertTrue(Permissions.allows(Rank.STEWARD, Permission.SET_TRADE));
		assertTrue(Permissions.allows(Rank.OWNER, Permission.SET_TRADE));
		assertFalse(Permissions.allows(Rank.RESIDENT, Permission.SET_TRADE));
		assertEquals(Permission.SET_TRADE, new HeartAction.ToggleOrder(1).permission());
		assertTrue(new HeartAction.SetExportRule("minecraft:sand", 1, 64).malformed().isEmpty());
		assertEquals(Rejection.BAD_RULE, new HeartAction.SetExportRule("minecraft:sand", 3, 0).malformed().orElseThrow());
		assertEquals(Rejection.BAD_RULE, new HeartAction.SetExportRule("minecraft:sand", 1, 5000).malformed().orElseThrow());
		assertEquals(Rejection.BAD_RULE, new HeartAction.SetExportRule("sand", 1, 5).malformed().orElseThrow());
		assertEquals(Rejection.NOT_LISTED, new HeartAction.ToggleOrder(-1).malformed().orElseThrow());
	}
}
