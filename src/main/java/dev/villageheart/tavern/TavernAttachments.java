package dev.villageheart.tavern;

import com.mojang.serialization.Codec;
import dev.villageheart.VillageHeart;
import dev.villageheart.core.job.WorkSpeed;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

/**
 * {@code villageheart:tavern} (#116): the day a villager last ate dinner at the tavern. Persistent and optional (a villager without it never
 * did), no client sync. The next morning it is cheerful ({@link WorkSpeed#cheerful}).
 */
public final class TavernAttachments {
	public static final AttachmentType<Long> TAVERN = AttachmentRegistry.createPersistent(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "tavern"), Codec.LONG);

	private TavernAttachments() {}

	/** Touch the class during mod init so the persistent type is registered before any entity loads. */
	public static void register() {}

	public static long ateAtTavernDay(Entity e) {
		Long d = e.getAttached(TAVERN);
		return d == null ? WorkSpeed.NEVER_AT_TAVERN : d;
	}

	public static void ateAtTavern(Entity e, long day) { e.setAttached(TAVERN, day); }
}
