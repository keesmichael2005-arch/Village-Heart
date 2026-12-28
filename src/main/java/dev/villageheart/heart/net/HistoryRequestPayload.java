package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: the Charts bookmark was opened, send me the village's history (#139). */
public record HistoryRequestPayload(int containerId) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<HistoryRequestPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_history_request"));
	public static final StreamCodec<ByteBuf, HistoryRequestPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, HistoryRequestPayload::containerId,
			HistoryRequestPayload::new);

	@Override public CustomPacketPayload.Type<HistoryRequestPayload> type() { return TYPE; }
}
