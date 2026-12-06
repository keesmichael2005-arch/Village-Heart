package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record RequestPlayerPlansPayload() implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RequestPlayerPlansPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "request_player_plans"));
	public static final StreamCodec<ByteBuf, RequestPlayerPlansPayload> CODEC = StreamCodec.unit(new RequestPlayerPlansPayload());

	@Override public CustomPacketPayload.Type<RequestPlayerPlansPayload> type() { return TYPE; }
}
