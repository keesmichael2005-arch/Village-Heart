package dev.villageheart.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.villageheart.core.HeartLocation;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The data component of a Packed Village Heart (#146): the token the village held when it was packed, the owner's name and where the Heart
 * stood. Only an item whose token is the village's live one can be placed ({@link dev.villageheart.core.heart.HeartMove#isLive}).
 */
public record PackedHeart(long token, String owner, String dimension, int x, int y, int z) {
	public static PackedHeart of(long token, String owner, HeartLocation from) {
		return new PackedHeart(token, owner, from.dimension(), from.x(), from.y(), from.z());
	}

	public static final Codec<PackedHeart> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("token").forGetter(PackedHeart::token),
			Codec.STRING.optionalFieldOf("owner", "").forGetter(PackedHeart::owner),
			Codec.STRING.optionalFieldOf("dim", "minecraft:overworld").forGetter(PackedHeart::dimension),
			Codec.INT.fieldOf("x").forGetter(PackedHeart::x),
			Codec.INT.fieldOf("y").forGetter(PackedHeart::y),
			Codec.INT.fieldOf("z").forGetter(PackedHeart::z)
	).apply(i, PackedHeart::new));

	public static final StreamCodec<ByteBuf, PackedHeart> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_LONG, PackedHeart::token,
			ByteBufCodecs.stringUtf8(64), PackedHeart::owner,
			ByteBufCodecs.stringUtf8(256), PackedHeart::dimension,
			ByteBufCodecs.VAR_INT, PackedHeart::x,
			ByteBufCodecs.VAR_INT, PackedHeart::y,
			ByteBufCodecs.VAR_INT, PackedHeart::z,
			PackedHeart::new);
}
