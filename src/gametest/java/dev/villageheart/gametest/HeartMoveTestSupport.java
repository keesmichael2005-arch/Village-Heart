package dev.villageheart.gametest;

import com.mojang.authlib.GameProfile;
import dev.villageheart.block.ModBlocks;
import dev.villageheart.core.HeartLocation;
import dev.villageheart.core.VillageState;
import dev.villageheart.heart.HeartMoves;
import dev.villageheart.heart.net.HeartNetwork;
import dev.villageheart.heart.net.MoveHeartPayload;
import dev.villageheart.item.ModItems;
import dev.villageheart.world.VillageClaims;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Helpers of the Heart move GameTests (#146). Each test has its own environment {@code heart_move_<name>}, the {@code yard} structure with
 * sky access, a claim with the bell at {@link #BELL} and the Heart at {@link #HEART}, and {@link #done} last.
 */
public final class HeartMoveTestSupport {
	private HeartMoveTestSupport() {}

	public static final BlockPos BELL = BuildingTestSupport.BELL;
	/** Where {@code BuildingTestSupport.claim} puts the Heart. */
	public static final BlockPos HEART = new BlockPos(3, 1, 1);
	/** A free cell 7 blocks from the bell, away from the yard's buildings. */
	public static final BlockPos NEW_SPOT = new BlockPos(2, 1, 8);

	public static String env(String name) { return "villageheart-gametest:heart_move_" + name; }

	/** A survival player that records its chat lines and its action bar. */
	public static final class Rec extends ServerPlayer {
		public final List<Component> chat = new ArrayList<>();
		public final List<Component> bar = new ArrayList<>();

		Rec(MinecraftServer server, ServerLevel level, GameProfile profile) {
			super(server, level, profile, ClientInformation.createDefault());
		}

		@Override
		public void sendSystemMessage(Component message, boolean overlay) {
			(overlay ? bar : chat).add(message);
			super.sendSystemMessage(message, overlay);
		}

		public List<String> chatKeys() { return keys(chat); }

		public String lastBar() { return bar.isEmpty() ? "<nothing>" : key(bar.get(bar.size() - 1)); }
	}

	public static Rec rec(GameTestHelper h, String name) {
		return (Rec) VillageTestSupport.player(h, name, GameType.SURVIVAL, Rec::new);
	}

	public static String key(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
	}

	public static List<String> keys(List<Component> list) { return list.stream().map(HeartMoveTestSupport::key).toList(); }

	/** The arguments of the last chat line with {@code key}. */
	public static List<Object> argsOf(Rec p, String key) {
		for (int i = p.chat.size() - 1; i >= 0; i--) {
			if (p.chat.get(i).getContents() instanceof TranslatableContents t && t.getKey().equals(key)) return List.of(t.getArgs());
		}
		throw new AssertionError(p.getGameProfile().name() + " got no " + key + ": " + p.chatKeys());
	}

	/** Reset, a bell, and (3 ticks later, when its POI exists) the Heart placed by a recording survival Owner: {@code owner[0]}. */
	public static GameTestSequence begin(GameTestHelper h, Rec[] owner) {
		VillageTestSupport.reset(h);
		dev.villageheart.building.BuildingSystem.resetRuntimeForTests();
		BuildingTestSupport.sweepStrayMarkers(h);
		h.setBlock(BELL, Blocks.BELL);
		return h.startSequence().thenIdle(3).thenExecute(() -> {
			owner[0] = rec(h, "owner");
			VillageTestSupport.place(h, owner[0], HEART.below());
			h.assertTrue(VillageClaims.current(h.getLevel().getServer()).isPresent(), "the Heart claimed the village");
		});
	}

	public static VillageState village(GameTestHelper h) { return VillageClaims.current(h.getLevel().getServer()).orElseThrow(); }

	public static HeartLocation loc(GameTestHelper h, BlockPos rel) { return VillageClaims.locate(h.getLevel(), h.absolutePos(rel)); }

	public static boolean heartAt(GameTestHelper h, BlockPos rel) { return h.getBlockState(rel).is(ModBlocks.VILLAGE_HEART); }

	/** Opens the Heart screen the real way (a right-click on the Heart) and presses Move: the payload goes through its codec. */
	public static void pressMove(GameTestHelper h, ServerPlayer p) {
		HeartTestSupport.open(h, p);
		HeartTestSupport.send(p, MoveHeartPayload.CODEC, new MoveHeartPayload(p.containerMenu.containerId));
	}

	/** The Packed Heart in {@code p}'s inventory, taken out of it (the test puts it where it needs it). */
	public static ItemStack takePacked(GameTestHelper h, ServerPlayer p) {
		var inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (inv.getItem(i).is(ModItems.PACKED_VILLAGE_HEART)) {
				ItemStack s = inv.getItem(i);
				inv.setItem(i, ItemStack.EMPTY);
				return s;
			}
		}
		throw h.assertionException(p.getGameProfile().name() + " has no Packed Heart");
	}

	/** The Packed Heart in {@code p}'s inventory (left there), or an empty stack. */
	public static ItemStack findPacked(ServerPlayer p) {
		var inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ModItems.PACKED_VILLAGE_HEART)) return inv.getItem(i);
		return ItemStack.EMPTY;
	}

	/** Places {@code stack} the way a player places a block: in the main hand, a click on the top face of the cell below {@code rel}. */
	public static void placeWith(GameTestHelper h, ServerPlayer p, ItemStack stack, BlockPos rel) {
		p.setItemInHand(InteractionHand.MAIN_HAND, stack);
		h.placeAt(p, stack, rel.below(), Direction.UP);
	}

	public static long liveToken(GameTestHelper h) { return village(h).packedToken(); }

	public static long tokenOf(ItemStack stack) { return HeartMoves.token(stack); }

	public static void done(GameTestHelper h) {
		HeartNetwork.setSenderForTest(null);
		dev.villageheart.heart.HeartActions.reset();
		VillageTestSupport.done(h);
	}
}
