package dev.villageheart.client.build;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.villageheart.build.BlueprintItem;
import dev.villageheart.build.BlueprintSite;
import dev.villageheart.build.ModComponents;
import dev.villageheart.build.net.NudgeBlueprintPayload;
import dev.villageheart.core.blueprint.Blueprint;
import dev.villageheart.core.blueprint.PaletteEntry;
import dev.villageheart.core.blueprint.Placement;
import dev.villageheart.core.blueprint.PlacementMode;
import dev.villageheart.core.blueprint.Rotation4;
import dev.villageheart.core.room.Dir;
import dev.villageheart.core.room.Pos;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * See-through hologram of the real blocks. Follows look until a click locks the site; arrows nudge.
 */
@Environment(EnvType.CLIENT)
public final class BlueprintHologram {
	private BlueprintHologram() {}

	private static boolean up, down, left, right;

	public static void register() {
		WorldRenderEvents.AFTER_TRANSLUCENT.register(BlueprintHologram::render);
		ClientTickEvents.END_CLIENT_TICK.register(BlueprintHologram::keys);
	}

	private static ItemStack held(Minecraft mc) {
		if (mc.player == null) return ItemStack.EMPTY;
		ItemStack main = mc.player.getMainHandItem();
		if (BlueprintItem.blueprintOf(main).isPresent()) return main;
		ItemStack off = mc.player.getOffhandItem();
		return BlueprintItem.blueprintOf(off).isPresent() ? off : ItemStack.EMPTY;
	}

	private static void keys(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.screen != null) return;
		ItemStack stack = held(mc);
		if (stack.isEmpty()) return;
		BlueprintSite site = stack.get(ModComponents.BLUEPRINT_SITE);
		if (site == null) return;
		long win = mc.getWindow().handle();
		boolean u = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_UP) == GLFW.GLFW_PRESS;
		boolean d = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_DOWN) == GLFW.GLFW_PRESS;
		boolean l = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT) == GLFW.GLFW_PRESS;
		boolean r = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT) == GLFW.GLFW_PRESS;
		int dx = 0, dz = 0;
		if (u && !up) { dx += look(mc).dx; dz += look(mc).dz; }
		if (d && !down) { dx -= look(mc).dx; dz -= look(mc).dz; }
		if (l && !left) { Dir side = look(mc).counterClockwise(); dx += side.dx; dz += side.dz; }
		if (r && !right) { Dir side = look(mc).clockwise(); dx += side.dx; dz += side.dz; }
		up = u; down = d; left = l; right = r;
		if (dx == 0 && dz == 0) return;
		BlockPos next = site.ground().offset(dx, 0, dz);
		net.minecraft.world.InteractionHand hand = BlueprintItem.blueprintOf(mc.player.getMainHandItem()).isPresent()
				? net.minecraft.world.InteractionHand.MAIN_HAND
				: net.minecraft.world.InteractionHand.OFF_HAND;
		ClientPlayNetworking.send(new NudgeBlueprintPayload(hand.ordinal(), next));
	}

	private static Dir look(Minecraft mc) {
		return Dir.valueOf(mc.player.getDirection().name());
	}

	private static void render(WorldRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		ItemStack stack = held(mc);
		if (stack.isEmpty()) return;
		Blueprint bp = BlueprintItem.blueprintOf(stack).orElse(null);
		if (bp == null || bp.mode() == PlacementMode.LINE) return;
		BlueprintSite site = stack.get(ModComponents.BLUEPRINT_SITE);
		BlockPos ground;
		Rotation4 rot;
		boolean ok;
		if (site != null) {
			ground = site.ground();
			rot = site.rotationEnum();
			ok = site.ok();
		} else {
			HitResult hit = mc.hitResult;
			if (!(hit instanceof BlockHitResult block) || hit.getType() == HitResult.Type.MISS) return;
			ground = block.getBlockPos();
			if (mc.level.getBlockState(ground).canBeReplaced()) ground = ground.below();
			rot = Rotation4.turning(bp.front(), Dir.valueOf(mc.player.getDirection().getOpposite().name()));
			ok = true;
		}
		Placement pl = new Placement(new Pos(ground.getX(), ground.getY(), ground.getZ()), rot);
		Vec3 cam = ctx.camera().getPosition();
		PoseStack pose = ctx.matrixStack();
		var dispatcher = mc.getBlockRenderer();
		var lookup = mc.level.holderLookup(Registries.BLOCK);
		int overlay = ok ? 0x60FFFFFF : 0x60FF4040;
		for (int y = 0; y < bp.height(); y++) for (int z = 0; z < bp.depth(); z++) for (int x = 0; x < bp.width(); x++) {
			PaletteEntry e = bp.entry(x, y, z);
			if (!e.isBlock()) continue;
			Pos w = pl.world(bp, x, y, z);
			BlockState state;
			try {
				state = BlockStateParser.parseForBlock(lookup, e.state(), false).blockState();
			} catch (Exception ex) {
				continue;
			}
			pose.pushPose();
			pose.translate(w.x() - cam.x, w.y() - cam.y, w.z() - cam.z);
			try {
				dispatcher.renderSingleBlock(state, pose, ctx.consumers(), 0xF000F0, overlay);
			} catch (Exception ignored) {
			}
			pose.popPose();
		}
		lastAlpha = ok ? 0.45f : 0.45f;
	}

	/** Test hook. */
	public static float lastAlpha;
}
