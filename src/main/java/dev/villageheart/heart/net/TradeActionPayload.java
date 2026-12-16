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
 * 1 = toggle an order ({@code a} listing id), 2 = guard switch ({@code a} 1 on, 0 off), 3 = accept a contract ({@code a} its id), 4 = post a
 * contract ({@code item}, {@code a} count, {@code b} emeralds held, {@code c} caravans ahead), 5 = cancel a posted contract ({@code a} its
 * id). Any values decode; the gate checks them.
 */
public record TradeActionPayload(int containerId, int op, String item, int a, int b, int c) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<TradeActionPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_trade"));
	public static final StreamCodec<ByteBuf, TradeActionPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TradeActionPayload::containerId,
			ByteBufCodecs.VAR_INT, TradeActionPayload::op,
			ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID), TradeActionPayload::item,
			ByteBufCodecs.VAR_INT, TradeActionPayload::a,
			ByteBufCodecs.VAR_INT, TradeActionPayload::b,
			ByteBufCodecs.VAR_INT, TradeActionPayload::c,
			TradeActionPayload::new);

	public static TradeActionPayload rule(int containerId, String item, int kind, int keep) { return new TradeActionPayload(containerId, 0, item, kind, keep, 0); }

	public static TradeActionPayload order(int containerId, int listing) { return new TradeActionPayload(containerId, 1, "", listing, 0, 0); }

	public static TradeActionPayload guard(int containerId, boolean on) { return new TradeActionPayload(containerId, 2, "", on ? 1 : 0, 0, 0); }

	public static TradeActionPayload accept(int containerId, int contract) { return new TradeActionPayload(containerId, 3, "", contract, 0, 0); }

	public static TradeActionPayload post(int containerId, String item, int count, int held, int ahead) {
		return new TradeActionPayload(containerId, 4, item, count, held, ahead);
	}

	public static TradeActionPayload cancelPosted(int containerId, int posted) { return new TradeActionPayload(containerId, 5, "", posted, 0, 0); }

	public HeartAction action() {
		return switch (op) {
			case 0 -> new HeartAction.SetExportRule(item, a, b);
			case 1 -> new HeartAction.ToggleOrder(a);
			case 3 -> new HeartAction.AcceptContract(a);
			case 4 -> new HeartAction.PostContract(item, a, b, c);
			case 5 -> new HeartAction.CancelPosted(a);
			default -> new HeartAction.SetSendGuard(a != 0);
		};
	}

	@Override public CustomPacketPayload.Type<TradeActionPayload> type() { return TYPE; }
}
