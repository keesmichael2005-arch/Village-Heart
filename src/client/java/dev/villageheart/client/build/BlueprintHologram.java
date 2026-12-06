package dev.villageheart.client.build;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.villageheart.build.BlueprintItem;
import dev.villageheart.build.BlueprintSite;
import dev.villageheart.build.ModComponents;
import dev.villageheart.build.net.NudgeBlueprintPayload;
import dev.villageheart.item.ModItems;
import dev.villageheart.core.blueprint.Blueprint;
import dev.villageheart.core.blueprint.PaletteEntry;
import dev.villageheart.core.blueprint.PendingBuilds;
import dev.villageheart.core.blueprint.Placement;
import dev.villageheart.core.blueprint.PlayerBlueprintCapture;
import dev.villageheart.core.blueprint.PlayerPlan;
import dev.villageheart.core.blueprint.Rotation4;
import dev.villageheart.core.room.Dir;
import dev.villageheart.core.room.Pos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Placing a village plan: a see-through picture of its real blocks (red when the server says the site is no good). It follows where the
 * player looks until a click locks it; then the arrow keys move it one block (up is away from the player). The server owns the site: the
 * keys only ask for it to move.
 */
@Environment(EnvType.CLIENT)
public final class BlueprintHologram {
	private BlueprintHologram() {}

	private static final int MAX_DRAWN = 12_000;
	private static final float ALPHA = 0.55F;
	private static final int FULL_BRIGHT = 0xF000F0;
	/** Pending plans are fainter than the placing picture and blue, so the two never look alike. */
	private static final float PENDING_ALPHA = 0.30F;
	private static final float PENDING_RED = 0.55F;
	private static final float PENDING_GREEN = 0.8F;
	private static final double PENDING_RANGE = 96;

	/** One block to draw, as an offset from the ground block; {@code sx}/{@code sy} shrink stand-in shapes. */
	private record Cell(int x, int y, int z, BlockState state, float sx, float sy) {}

	private static boolean up, down, left, right;
	@Nullable private static PlayerPlan cachedPlan;
	@Nullable private static Rotation4 cachedRotation;
	private static List<Cell> cached = List.of();

	public static void register() {
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(BlueprintHologram::render);
		ClientTickEvents.END_CLIENT_TICK.register(BlueprintHologram::keys);
	}

	private static boolean holdsPlan(ItemStack stack) {
		String id = BlueprintItem.idOf(stack);
		return id != null && PlayerBlueprintCapture.isPlayerPlanId(id);
	}

	@Nullable
	private static InteractionHand planHand(Minecraft mc) {
		if (mc.player == null) return null;
		if (holdsPlan(mc.player.getMainHandItem())) return InteractionHand.MAIN_HAND;
		return holdsPlan(mc.player.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
	}

	private static void keys(Minecraft mc) {
		var window = mc.getWindow();
		boolean u = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_UP);
		boolean d = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_DOWN);
		boolean l = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT);
		boolean r = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT);
		boolean newUp = u && !up, newDown = d && !down, newLeft = l && !left, newRight = r && !right;
		up = u;
		down = d;
		left = l;
		right = r;
		if (!(newUp || newDown || newLeft || newRight) || mc.level == null || mc.player == null || mc.screen != null) return;
		InteractionHand hand = planHand(mc);
		if (hand == null || mc.player.getItemInHand(hand).get(ModComponents.BLUEPRINT_SITE) == null) return;
		Dir ahead = Dir.valueOf(mc.player.getDirection().name());
		Dir way = newUp ? ahead : newDown ? ahead.opposite() : newLeft ? ahead.counterClockwise() : ahead.clockwise();
		ClientPlayNetworking.send(new NudgeBlueprintPayload(hand.ordinal(), way.dx, way.dz));
	}

	private static void render(WorldRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		renderPending(ctx, mc);
		renderPlacing(ctx, mc);
	}

	private static boolean holdsBook(Minecraft mc) {
		return mc.player != null && (mc.player.getMainHandItem().is(ModItems.BLUEPRINT_BOOK) || mc.player.getOffhandItem().is(ModItems.BLUEPRINT_BOOK));
	}

	/**
	 * While the Blueprint Book is held: every placed-but-unfinished village plan as a faint blue picture of what is still to build (blocks
	 * already standing are left out). The server lists them ({@link ClientPendingBuilds}); this only draws, nearest ones first when the
	 * budget runs out.
	 */
	private static void renderPending(WorldRenderContext ctx, Minecraft mc) {
		if (!holdsBook(mc) || ClientPendingBuilds.all().isEmpty()) return;
		Vec3 camera = ctx.worldState().cameraRenderState.pos;
		PoseStack pose = ctx.matrices();
		MultiBufferSource source = ctx.consumers();
		RenderType type = RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
		MultiBufferSource ghost = ignored -> new Tinted(source.getBuffer(type), PENDING_RED, PENDING_GREEN, 1F, PENDING_ALPHA);
		var dispatcher = mc.getBlockRenderer();
		List<PendingBuilds.Entry> near = new ArrayList<>(ClientPendingBuilds.all());
		near.sort(java.util.Comparator.comparingDouble(e -> camera.distanceToSqr(e.x() + 0.5, e.y() + 0.5, e.z() + 0.5)));
		int budget = MAX_DRAWN;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (PendingBuilds.Entry entry : near) {
			if (budget <= 0) break;
			if (camera.distanceToSqr(entry.x() + 0.5, entry.y() + 0.5, entry.z() + 0.5) > PENDING_RANGE * PENDING_RANGE) continue;
			PlayerPlan plan = ClientPlayerPlans.plan(entry.planId());
			if (plan == null) continue;
			for (Cell c : pendingCells(plan, entry.rotationEnum())) {
				if (budget <= 0) break;
				at.set(entry.x() + c.x(), entry.y() + c.y(), entry.z() + c.z());
				if (mc.level.getBlockState(at).equals(c.state())) continue; // already built
				budget--;
				pose.pushPose();
				pose.translate(at.getX() - camera.x, at.getY() - camera.y, at.getZ() - camera.z);
				if (c.sx() < 1F || c.sy() < 1F) {
					pose.translate((1F - c.sx()) / 2F, 0F, (1F - c.sx()) / 2F);
					pose.scale(c.sx(), c.sy(), c.sx());
				}
				dispatcher.renderSingleBlock(c.state(), pose, ghost, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
				pose.popPose();
			}
		}
		if (source instanceof MultiBufferSource.BufferSource buffers) buffers.endBatch(type);
	}

	private record PendingCells(PlayerPlan plan, List<Cell> cells) {}

	private static final Map<String, PendingCells> PENDING_CACHE = new HashMap<>();

	private static List<Cell> pendingCells(PlayerPlan plan, Rotation4 rotation) {
		String key = plan.id() + "@" + rotation.ordinal();
		PendingCells have = PENDING_CACHE.get(key);
		if (have != null && have.plan() == plan) return have.cells();
		if (PENDING_CACHE.size() > 128) PENDING_CACHE.clear();
		List<Cell> built = compute(plan, rotation);
		PENDING_CACHE.put(key, new PendingCells(plan, built));
		return built;
	}

	private static void renderPlacing(WorldRenderContext ctx, Minecraft mc) {
		InteractionHand hand = planHand(mc);
		if (hand == null) return;
		ItemStack stack = mc.player.getItemInHand(hand);
		PlayerPlan plan = ClientPlayerPlans.plan(BlueprintItem.idOf(stack));
		if (plan == null) return;
		Blueprint bp = plan.blueprint();

		BlueprintSite site = stack.get(ModComponents.BLUEPRINT_SITE);
		BlockPos ground;
		Rotation4 rotation;
		boolean ok = true;
		if (site != null) {
			ground = site.ground();
			rotation = site.rotationEnum();
			ok = site.ok();
		} else {
			if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
			ground = hit.getBlockPos();
			if (mc.level.getBlockState(ground).canBeReplaced()) ground = ground.below();
			rotation = Rotation4.turning(bp.front(), Dir.valueOf(mc.player.getDirection().getOpposite().name()));
			for (int i = 0; i < stack.getOrDefault(ModComponents.BLUEPRINT_TURN, 0); i++) rotation = rotation.next();
		}

		Vec3 camera = ctx.worldState().cameraRenderState.pos;
		PoseStack pose = ctx.matrices();
		MultiBufferSource source = ctx.consumers();
		RenderType type = RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
		float green = ok ? 1F : 0.35F, blue = ok ? 1F : 0.35F;
		MultiBufferSource ghost = ignored -> new Tinted(source.getBuffer(type), 1F, green, blue, ALPHA);
		var dispatcher = mc.getBlockRenderer();
		for (Cell c : cells(plan, rotation)) {
			pose.pushPose();
			pose.translate(ground.getX() + c.x() - camera.x, ground.getY() + c.y() - camera.y, ground.getZ() + c.z() - camera.z);
			if (c.sx() < 1F || c.sy() < 1F) {
				pose.translate((1F - c.sx()) / 2F, 0F, (1F - c.sx()) / 2F);
				pose.scale(c.sx(), c.sy(), c.sx());
			}
			dispatcher.renderSingleBlock(c.state(), pose, ghost, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
			pose.popPose();
		}
		if (source instanceof MultiBufferSource.BufferSource buffers) buffers.endBatch(type);
	}

	/** The blocks of a plan turned the way it will be built, without the ones nothing could see. */
	private static List<Cell> cells(PlayerPlan plan, Rotation4 rotation) {
		if (plan == cachedPlan && rotation == cachedRotation) return cached;
		List<Cell> out = compute(plan, rotation);
		cachedPlan = plan;
		cachedRotation = rotation;
		cached = out;
		return out;
	}

	private static List<Cell> compute(PlayerPlan plan, Rotation4 rotation) {
		Blueprint bp = plan.blueprint();
		Placement placement = new Placement(new Pos(0, 0, 0), rotation);
		Rotation turn = Rotation.valueOf(rotation.name());
		Map<BlockPos, BlockState> states = new HashMap<>();
		Map<String, BlockState> parsed = new HashMap<>();
		for (int y = 0; y < bp.height(); y++) for (int z = 0; z < bp.depth(); z++) for (int x = 0; x < bp.width(); x++) {
			PaletteEntry e = bp.entry(x, y, z);
			if (!e.isBlock()) continue;
			BlockState state = parsed.computeIfAbsent(e.state(), BlueprintHologram::parse);
			if (state.isAir()) continue;
			Pos w = placement.world(bp, x, y, z);
			states.put(new BlockPos(w.x(), w.y(), w.z()), state.rotate(turn));
		}
		List<Cell> out = new ArrayList<>();
		for (var entry : states.entrySet()) {
			BlockPos p = entry.getKey();
			if (hidden(states, p)) continue;
			out.add(cell(p, entry.getValue()));
			if (out.size() >= MAX_DRAWN) break;
		}
		return out;
	}

	private static BlockState parse(String state) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, state, false).blockState();
		} catch (Exception e) {
			return Blocks.AIR.defaultBlockState();
		}
	}

	private static boolean hidden(Map<BlockPos, BlockState> states, BlockPos p) {
		for (var side : net.minecraft.core.Direction.values()) {
			BlockState next = states.get(p.relative(side));
			if (next == null || !next.isSolidRender()) return false;
		}
		return true;
	}

	/** Blocks with no model of their own (water, beds, chests, signs) are shown as a plain shape. */
	private static Cell cell(BlockPos p, BlockState state) {
		Block block = state.getBlock();
		BlockState shown = state;
		float sx = 1F, sy = 1F;
		if (block == Blocks.WATER) {
			shown = Blocks.BLUE_STAINED_GLASS.defaultBlockState();
		} else if (block == Blocks.LAVA) {
			shown = Blocks.ORANGE_STAINED_GLASS.defaultBlockState();
		} else if (block instanceof BedBlock bed) {
			shown = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(bed.getColor().getName() + "_wool")).defaultBlockState();
			sy = 0.5625F;
		} else if (block instanceof AbstractChestBlock<?> || block instanceof ShulkerBoxBlock || block instanceof DecoratedPotBlock) {
			shown = Blocks.OAK_PLANKS.defaultBlockState();
			sx = 0.875F;
			sy = 0.875F;
		} else if (block instanceof SignBlock || block instanceof AbstractBannerBlock || block instanceof AbstractSkullBlock) {
			shown = Blocks.OAK_PLANKS.defaultBlockState();
			sx = 0.4F;
			sy = 0.4F;
		}
		return new Cell(p.getX(), p.getY(), p.getZ(), shown, sx, sy);
	}

	/** Writes into a translucent buffer, thinner, and reddened for a bad site. */
	private static final class Tinted implements VertexConsumer {
		private final VertexConsumer to;
		private final float red;
		private final float green;
		private final float blue;
		private final float alpha;

		Tinted(VertexConsumer to, float red, float green, float blue, float alpha) {
			this.to = to;
			this.red = red;
			this.green = green;
			this.blue = blue;
			this.alpha = alpha;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			to.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			to.setColor((int) (r * red), (int) (g * green), (int) (b * blue), (int) (a * alpha));
			return this;
		}

		@Override
		public VertexConsumer setColor(int argb) {
			return setColor((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255);
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			to.setUv(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			to.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			to.setUv2(u, v);
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			to.setNormal(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setLineWidth(float width) {
			to.setLineWidth(width);
			return this;
		}
	}
}
