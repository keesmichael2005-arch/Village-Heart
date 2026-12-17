package dev.villageheart.heart.net;

import dev.villageheart.VillageHeart;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** #52: the Role button: a guard's role, {@code role} 0 Sword, 1 Bow. */
public record SetGuardRolePayload(int containerId, UUID villager, int role) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SetGuardRolePayload> TYPE = new CustomPacketPayload.Type<>(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "set_guard_role"));
	public static final StreamCodec<ByteBuf, SetGuardRolePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, SetGuardRolePayload::containerId,
			UUIDUtil.STREAM_CODEC, SetGuardRolePayload::villager,
			ByteBufCodecs.VAR_INT, SetGuardRolePayload::role,
			SetGuardRolePayload::new);

	@Override public CustomPacketPayload.Type<SetGuardRolePayload> type() { return TYPE; }
}
