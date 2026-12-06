package dev.villageheart.build.net;

import dev.villageheart.VillageHeart;
import dev.villageheart.core.heart.HeartLimits;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: a sandbox or catalog button on the Builder's Table. */
public record SandboxActionPayload(int containerId, String action, String arg) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SandboxActionPayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "sandbox_action"));
	public static final StreamCodec<ByteBuf, SandboxActionPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, SandboxActionPayload::containerId,
			ByteBufCodecs.stringUtf8(16), SandboxActionPayload::action,
			ByteBufCodecs.stringUtf8(HeartLimits.MAX_NAME), SandboxActionPayload::arg,
			SandboxActionPayload::new);

	@Override public CustomPacketPayload.Type<SandboxActionPayload> type() { return TYPE; }
}
