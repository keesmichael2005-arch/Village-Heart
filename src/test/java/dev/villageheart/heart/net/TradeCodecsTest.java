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
				List.of(new TradeView.OfferRow(5, "Ashford", "minecraft:glass", 32, 2, true)), 1, 54, 2,
				List.of(new TradeView.RumourRow("Ironvale", "minecraft:coal", false)), new TradeView.LastTrip(3, 100, 7, 1, true, false, 2));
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
