package dev.villageheart.talk;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server (#162): the player's setting "Villagers talk" ({@code TalkLevel}'s ordinal), on join and when it changes. */
public record TalkSettingPayload(int level) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<TalkSettingPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "talk_setting"));
	public static final StreamCodec<ByteBuf, TalkSettingPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TalkSettingPayload::level,
			TalkSettingPayload::new);

	@Override public CustomPacketPayload.Type<TalkSettingPayload> type() { return TYPE; }
}
