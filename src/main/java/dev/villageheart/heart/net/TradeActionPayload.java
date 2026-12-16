package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.heart.HeartAction;
import dev.villageheart.core.heart.HeartLimits;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client to server (caravans #91): one of the Trade tab's actions. {@code op} 0 = export rule ({@code item}, {@code a} kind, {@code b} keep),
 * 1 = toggle an order ({@code a} listing id), 2 = guard switch ({@code a} 1 on, 0 off). Any values decode; the gate checks them.
 */
public record TradeActionPayload(int containerId, int op, String item, int a, int b) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<TradeActionPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_trade"));
	public static final StreamCodec<ByteBuf, TradeActionPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TradeActionPayload::containerId,
			ByteBufCodecs.VAR_INT, TradeActionPayload::op,
			ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID), TradeActionPayload::item,
			ByteBufCodecs.VAR_INT, TradeActionPayload::a,
			ByteBufCodecs.VAR_INT, TradeActionPayload::b,
			TradeActionPayload::new);

	public static TradeActionPayload rule(int containerId, String item, int kind, int keep) { return new TradeActionPayload(containerId, 0, item, kind, keep); }

	public static TradeActionPayload order(int containerId, int listing) { return new TradeActionPayload(containerId, 1, "", listing, 0); }

	public static TradeActionPayload guard(int containerId, boolean on) { return new TradeActionPayload(containerId, 2, "", on ? 1 : 0, 0); }

	public HeartAction action() {
		return switch (op) {
			case 0 -> new HeartAction.SetExportRule(item, a, b);
			case 1 -> new HeartAction.ToggleOrder(a);
			default -> new HeartAction.SetSendGuard(a != 0);
		};
	}

	@Override public CustomPacketPayload.Type<TradeActionPayload> type() { return TYPE; }
}
