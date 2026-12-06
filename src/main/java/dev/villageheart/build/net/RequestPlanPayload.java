package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.heart.HeartLimits;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: send the blocks of this saved plan. */
public record RequestPlanPayload(String id) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RequestPlanPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "request_plan"));
	public static final StreamCodec<ByteBuf, RequestPlanPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(HeartLimits.MAX_ID), RequestPlanPayload::id,
			RequestPlanPayload::new);

	@Override public CustomPacketPayload.Type<RequestPlanPayload> type() { return TYPE; }
}
