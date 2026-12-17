package dev.villageheart.gametest;

import static dev.villageheart.gametest.BuildingTestSupport.*;
import static dev.villageheart.gametest.TavernTestSupport.*;

import dev.villageheart.block.MarkerStatus;
import dev.villageheart.core.building.Reason;
import dev.villageheart.core.building.Thing;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;

/** The Tavern (#116): the building, the evening there, the music and the cheerful morning. Helpers in {@link TavernTestSupport}. */
public class TavernGameTests {
	private static final String Y = YARD;

	// ---- the building (step 2) ------------------------------------------------------------------

	@GameTest(environment = "villageheart-gametest:tavern_valid", structure = Y, skyAccess = true, maxTicks = 400)
	public void aTavernWithTablesNoteBlockAndJukeboxIsValid(GameTestHelper h) {
		BlockPos[] marker = new BlockPos[1];
		GameTestSequence seq = begin(h).thenExecute(() -> marker[0] = tavern(h, 2));
		seq = awaitWithin(h, seq, 40, "green", () -> {
			assertStatus(h, marker[0], MarkerStatus.VALID);
			h.assertTrue(reasons(h, marker[0]).isEmpty(), "no reasons: " + reasons(h, marker[0]));
		});
		seq.thenExecute(() -> VillageTestSupport.done(h));
	}

	@GameTest(environment = "villageheart-gametest:tavern_one_table", structure = Y, skyAccess = true, maxTicks = 400)
	public void aMissingTableSaysNeeds1MoreTable(GameTestHelper h) {
		BlockPos[] marker = new BlockPos[1];
		GameTestSequence seq = begin(h).thenExecute(() -> {
			marker[0] = tavern(h, 1);
			// a fence alone and a plate on the floor are no tables
			h.setBlock(BuildingTestSupport.inside(ORIGIN, 4, 0, 2), net.minecraft.world.level.block.Blocks.OAK_FENCE);
			h.setBlock(BuildingTestSupport.inside(ORIGIN, 3, 0, 3), net.minecraft.world.level.block.Blocks.OAK_PRESSURE_PLATE);
		});
		seq = awaitWithin(h, seq, 40, "red", () -> assertStatus(h, marker[0], MarkerStatus.INVALID));
		seq = seq.thenExecute(() -> {
			h.assertValueEqual(List.of(Reason.needsMore(1, Thing.TABLE)), reasons(h, marker[0]), "reasons");
			h.assertValueEqual("Needs 1 more table", reasons(h, marker[0]).get(0).message(), "message");
			table(h, TABLE_B);
		});
		seq = awaitWithin(h, seq, 40, "green with the second table", () -> assertStatus(h, marker[0], MarkerStatus.VALID));
		seq.thenExecute(() -> VillageTestSupport.done(h));
	}
}
