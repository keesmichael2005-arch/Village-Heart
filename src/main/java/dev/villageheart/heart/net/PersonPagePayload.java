package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.heart.PersonPage;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: one villager's page (#132), the answer to a {@link PersonRequestPayload}. */
public record PersonPagePayload(int containerId, PersonPage page) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PersonPagePayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_person_page"));
	public static final StreamCodec<ByteBuf, PersonPagePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PersonPagePayload::containerId,
			HeartCodecs.PERSON_PAGE, PersonPagePayload::page,
			PersonPagePayload::new);

	@Override public CustomPacketPayload.Type<PersonPagePayload> type() { return TYPE; }
}
