package dev.villageheart.talk;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client (#162): this villager (its entity id) says this recorded line now. */
public record TalkPayload(int villager, String line) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<TalkPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "talk"));
	public static final StreamCodec<ByteBuf, TalkPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TalkPayload::villager,
			ByteBufCodecs.stringUtf8(64), TalkPayload::line,
			TalkPayload::new);

	@Override public CustomPacketPayload.Type<TalkPayload> type() { return TYPE; }
}
