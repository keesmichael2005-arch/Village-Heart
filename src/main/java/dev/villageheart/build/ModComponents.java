package dev.villageheart.build;

import com.mojang.serialization.Codec;
import dev.villageheart.VillageHeart;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;

/** The data components of the Blueprint item and the Blueprint Book: which plan it holds and the site it currently shows. */
public final class ModComponents {
	private ModComponents() {}

	/** The id of the blueprint or village plan. The plan's blocks are not on the item: the client asks the server for them. */
	public static final DataComponentType<String> BLUEPRINT = DataComponentType.<String>builder()
			.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build();

	/** The name of a village plan, for the item's name. Stock blueprints have a translation instead. */
	public static final DataComponentType<String> BLUEPRINT_NAME = DataComponentType.<String>builder()
			.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build();

	/** Quarter turns the player has given a village plan before locking it. */
	public static final DataComponentType<Integer> BLUEPRINT_TURN = DataComponentType.<Integer>builder()
			.persistent(Codec.intRange(0, 3)).networkSynchronized(ByteBufCodecs.VAR_INT).build();

	/** The site shown by the item: set by the first click, changed by a rotation or an arrow key, gone when the item is used. */
	public static final DataComponentType<BlueprintSite> BLUEPRINT_SITE = DataComponentType.<BlueprintSite>builder()
			.persistent(BlueprintSite.CODEC).networkSynchronized(BlueprintSite.STREAM_CODEC).build();

	public static void register() {
		register("blueprint", BLUEPRINT);
		register("blueprint_name", BLUEPRINT_NAME);
		register("blueprint_turn", BLUEPRINT_TURN);
		register("blueprint_site", BLUEPRINT_SITE);
	}

	private static void register(String path, DataComponentType<?> type) {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, path), type);
	}
}
