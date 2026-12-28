package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.history.HistoryRow;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the village's history (#139), oldest row first, the answer to a {@link HistoryRequestPayload}. Its own packet, sent only
 * when asked for: the Heart snapshot goes out as often as once a second and does not carry it.
 */
public record HistoryPayload(int containerId, List<HistoryRow> rows) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<HistoryPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "heart_history"));
	public static final StreamCodec<ByteBuf, HistoryPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, HistoryPayload::containerId,
			HeartCodecs.HISTORY_ROWS, HistoryPayload::rows,
			HistoryPayload::new);

	public HistoryPayload {
		rows = List.copyOf(rows);
	}

	@Override public CustomPacketPayload.Type<HistoryPayload> type() { return TYPE; }
}
