package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: the player pressed the Heart key (J). Open the Heart screen of the world's village, wherever they stand. */
public record OpenHeartPayload() implements CustomPacketPayload {
	public static final OpenHeartPayload INSTANCE = new OpenHeartPayload();
	public static final CustomPacketPayload.Type<OpenHeartPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_open"));
	public static final StreamCodec<ByteBuf, OpenHeartPayload> CODEC = StreamCodec.unit(INSTANCE);

	@Override public CustomPacketPayload.Type<OpenHeartPayload> type() { return TYPE; }
}
