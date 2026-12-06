package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: give me a Blueprint Book, at the open Builder's Table. */
public record GetBookPayload(int containerId) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<GetBookPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "get_book"));
	public static final StreamCodec<ByteBuf, GetBookPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, GetBookPayload::containerId,
			GetBookPayload::new);

	@Override public CustomPacketPayload.Type<GetBookPayload> type() { return TYPE; }
}
