package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: move worker {@code villager} to the building at {@code building} (its marker), same job (#132). */
public record MoveWorkerPayload(int containerId, UUID villager, BlockPos building) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<MoveWorkerPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_move_worker"));
	public static final StreamCodec<ByteBuf, MoveWorkerPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, MoveWorkerPayload::containerId,
			UUIDUtil.STREAM_CODEC, MoveWorkerPayload::villager,
			BlockPos.STREAM_CODEC, MoveWorkerPayload::building,
			MoveWorkerPayload::new);

	@Override public CustomPacketPayload.Type<MoveWorkerPayload> type() { return TYPE; }
}
