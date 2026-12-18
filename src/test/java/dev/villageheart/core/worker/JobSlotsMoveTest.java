package dev.villageheart.core.worker;

import static dev.villageheart.core.worker.JobSlotsTest.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.villageheart.core.WorkerRecord;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Moving a worker to another building of its job (#132): the same job only, a free slot there, never its own building. */
class JobSlotsMoveTest {
	@Test
	void aWorkerMovesToTheFirstFreeSlotOfAnotherBuildingOfItsJob() {
		var d = JobSlots.move(List.of(SA, SB), List.of(worker(1, MA, A1), worker(2, MB, B1)), id(1), MB);
		assertEquals(new MoveDecision.Moved(SB, B2), d);
	}

	@Test
	void refusals() {
		List<WorkerRecord> ws = List.of(worker(1, MA, A1), worker(2, MB, B1), worker(3, MB, B2));
		assertEquals(new MoveDecision.Refused(MoveRefusal.NOT_A_WORKER), JobSlots.move(List.of(SA, SB), ws, id(9), MB));
		assertEquals(new MoveDecision.Refused(MoveRefusal.SAME_BUILDING), JobSlots.move(List.of(SA, SB), ws, id(1), MA));
		assertEquals(new MoveDecision.Refused(MoveRefusal.NO_FREE_SLOT), JobSlots.move(List.of(SA, SB), ws, id(1), MB), "B is full");
		assertEquals(new MoveDecision.Refused(MoveRefusal.OTHER_JOB), JobSlots.move(List.of(SA), ws, id(1), MB),
				"B is not a site of the worker's job");
	}

	@Test
	void freeSlotsOfOneSite() {
		assertEquals(2, JobSlots.freeIn(SB, List.of()));
		assertEquals(1, JobSlots.freeIn(SB, List.of(worker(2, MB, B1))));
	}
}
