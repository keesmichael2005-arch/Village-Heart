package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server (#146): "Move the Heart" on the Heart screen. The server checks the rank (Owner or Steward). */
public record MoveHeartPayload(int containerId) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<MoveHeartPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_move"));
	public static final StreamCodec<ByteBuf, MoveHeartPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, MoveHeartPayload::containerId,
			MoveHeartPayload::new);

	@Override public CustomPacketPayload.Type<MoveHeartPayload> type() { return TYPE; }
}
