package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: send me the page of {@code villager}, with the buildings of {@code jobId} ("" for none) where it could work (#132). */
public record PersonRequestPayload(int containerId, UUID villager, String jobId) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PersonRequestPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_person_request"));
	public static final StreamCodec<ByteBuf, PersonRequestPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PersonRequestPayload::containerId,
			UUIDUtil.STREAM_CODEC, PersonRequestPayload::villager,
			HeartCodecs.JOB_ID, PersonRequestPayload::jobId,
			PersonRequestPayload::new);

	@Override public CustomPacketPayload.Type<PersonRequestPayload> type() { return TYPE; }
}
