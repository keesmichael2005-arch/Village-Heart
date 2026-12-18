package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.heart.PeopleView;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the Population tab's lists (#132), beside the Heart snapshot (their own packet, so the snapshot's size cap is untouched).
 * Sent when they change, at most as often as the snapshot.
 */
public record PeopleViewPayload(int containerId, PeopleView people) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PeopleViewPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_people"));
	public static final StreamCodec<ByteBuf, PeopleViewPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PeopleViewPayload::containerId,
			HeartCodecs.PEOPLE_VIEW, PeopleViewPayload::people,
			PeopleViewPayload::new);

	@Override public CustomPacketPayload.Type<PeopleViewPayload> type() { return TYPE; }
}
