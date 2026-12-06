package dev.villageheart.build;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.villageheart.VillageHeart;
import dev.villageheart.world.VillageCodecs;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Everything a player had before entering the sandbox, saved on the player (so it survives a disconnect, a death and a server restart)
 * until it is given back: where they stood, their game mode, inventory, ender chest, experience, health, food and effects.
 */
public record SandboxReturn(String dimension, double x, double y, double z, float yRot, float xRot, GameType mode, List<Slot> inventory,
		List<Slot> ender, Xp xp, Body body) {
	public record Slot(int slot, ItemStack stack) {
		static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("slot").forGetter(Slot::slot),
				ItemStack.CODEC.fieldOf("item").forGetter(Slot::stack)
		).apply(i, Slot::new));
	}

	public record Xp(int level, int total, float progress) {
		static final Codec<Xp> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("level").forGetter(Xp::level),
				Codec.INT.fieldOf("total").forGetter(Xp::total),
				Codec.FLOAT.fieldOf("progress").forGetter(Xp::progress)
		).apply(i, Xp::new));
	}

	public record Body(float health, float absorption, int food, float saturation, int air, int fire, List<MobEffectInstance> effects) {
		static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.FLOAT.fieldOf("health").forGetter(Body::health),
				Codec.FLOAT.optionalFieldOf("absorption", 0F).forGetter(Body::absorption),
				Codec.INT.fieldOf("food").forGetter(Body::food),
				Codec.FLOAT.fieldOf("saturation").forGetter(Body::saturation),
				Codec.INT.optionalFieldOf("air", 300).forGetter(Body::air),
				Codec.INT.optionalFieldOf("fire", 0).forGetter(Body::fire),
				VillageCodecs.lenientList(MobEffectInstance.CODEC).optionalFieldOf("effects", List.of()).forGetter(Body::effects)
		).apply(i, Body::new));
	}

	public static final Codec<SandboxReturn> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("dimension").forGetter(SandboxReturn::dimension),
			Codec.DOUBLE.fieldOf("x").forGetter(SandboxReturn::x),
			Codec.DOUBLE.fieldOf("y").forGetter(SandboxReturn::y),
			Codec.DOUBLE.fieldOf("z").forGetter(SandboxReturn::z),
			Codec.FLOAT.fieldOf("y_rot").forGetter(SandboxReturn::yRot),
			Codec.FLOAT.fieldOf("x_rot").forGetter(SandboxReturn::xRot),
			GameType.CODEC.fieldOf("mode").forGetter(SandboxReturn::mode),
			VillageCodecs.lenientList(Slot.CODEC).optionalFieldOf("inventory", List.of()).forGetter(SandboxReturn::inventory),
			VillageCodecs.lenientList(Slot.CODEC).optionalFieldOf("ender", List.of()).forGetter(SandboxReturn::ender),
			Xp.CODEC.fieldOf("xp").forGetter(SandboxReturn::xp),
			Body.CODEC.fieldOf("body").forGetter(SandboxReturn::body)
	).apply(i, SandboxReturn::new));

	/** Persistent, and kept when the player dies in the sandbox. */
	public static final AttachmentType<SandboxReturn> TYPE = AttachmentRegistry.create(
			Identifier.fromNamespaceAndPath(VillageHeart.MOD_ID, "sandbox_return"),
			b -> b.persistent(CODEC).copyOnDeath());

	/** Touch the class during mod init so the type is registered before any player loads. */
	public static void register() {}

	public static SandboxReturn of(ServerPlayer p) {
		List<MobEffectInstance> effects = new ArrayList<>();
		for (MobEffectInstance e : p.getActiveEffects()) effects.add(new MobEffectInstance(e));
		return new SandboxReturn(p.level().dimension().identifier().toString(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(),
				p.gameMode.getGameModeForPlayer(), slots(p.getInventory()), slots(p.getEnderChestInventory()),
				new Xp(p.experienceLevel, p.totalExperience, p.experienceProgress),
				new Body(p.getHealth(), p.getAbsorptionAmount(), p.getFoodData().getFoodLevel(), p.getFoodData().getSaturationLevel(),
						p.getAirSupply(), p.getRemainingFireTicks(), effects));
	}

	private static List<Slot> slots(Container c) {
		List<Slot> out = new ArrayList<>();
		for (int i = 0; i < c.getContainerSize(); i++) {
			if (!c.getItem(i).isEmpty()) out.add(new Slot(i, c.getItem(i).copy()));
		}
		return out;
	}

	private static void fill(Container c, List<Slot> slots) {
		c.clearContent();
		for (Slot s : slots) {
			if (s.slot() >= 0 && s.slot() < c.getContainerSize()) c.setItem(s.slot(), s.stack().copy());
		}
	}

	/** Takes everything off the player: what they had is in this record, and nothing made in the sandbox may come back. */
	public static void strip(ServerPlayer p) {
		p.inventoryMenu.setCarried(ItemStack.EMPTY);
		p.containerMenu.setCarried(ItemStack.EMPTY);
		// the 2x2 crafting grid of the inventory
		for (int i = 1; i <= 4; i++) p.inventoryMenu.getSlot(i).set(ItemStack.EMPTY);
		p.getInventory().clearContent();
		p.getEnderChestInventory().clearContent();
		p.removeAllEffects();
	}

	/** Gives the player back their things, replacing whatever they hold now. Not the position or the game mode. */
	public void giveBack(ServerPlayer p) {
		strip(p);
		fill(p.getInventory(), inventory);
		fill(p.getEnderChestInventory(), ender);
		p.totalExperience = xp.total();
		p.experienceProgress = xp.progress();
		p.setExperienceLevels(xp.level());
		for (MobEffectInstance e : body.effects()) p.addEffect(new MobEffectInstance(e));
		p.setHealth(Math.max(1F, body.health()));
		p.setAbsorptionAmount(body.absorption());
		p.getFoodData().setFoodLevel(body.food());
		p.getFoodData().setSaturation(body.saturation());
		p.setAirSupply(body.air());
		p.setRemainingFireTicks(body.fire());
		p.inventoryMenu.broadcastFullState();
	}
}
