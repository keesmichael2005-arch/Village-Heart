package dev.villageheart.core.heart;

import static org.junit.jupiter.api.Assertions.*;

import dev.villageheart.core.Rank;
import dev.villageheart.core.mood.MoodKind;
import dev.villageheart.core.mood.VillageMood;
import dev.villageheart.core.stock.StorageAlert;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** #133: the Heart snapshot says the village's average mood and its most common complaint, to every rank. */
class HeartSnapshotMoodTest {
	private static VillageFacts village() {
		return HeartSnapshotBuilderTest.facts(List.of(), List.of(), HeartSnapshotBuilderTest.stock(StorageAlert.OK, 0), 1, 0, List.of());
	}

	@Test void everyRankSeesTheVillagesMood() {
		VillageMood m = new VillageMood(OptionalInt.of(62), Optional.of(new VillageMood.Complaint(MoodKind.NO_HOME, 3)));
		for (Rank r : Rank.values()) assertEquals(m, HeartSnapshotBuilder.build(village().withMood(m), r).overview().mood(), r.name());
	}

	@Test void withNobodyThereIsNoMood() {
		assertEquals(VillageMood.NONE, HeartSnapshotBuilder.build(village(), Rank.OWNER).overview().mood());
	}

	/** The appeal and the mood are set one after the other: neither forgets the other. */
	@Test void moodAndAppealStandSideBySide() {
		VillageMood m = new VillageMood(OptionalInt.of(40), Optional.empty());
		AppealView a = new AppealView(56, 62, 50, 38, 51);
		Overview o = HeartSnapshotBuilder.build(village(), Rank.OWNER).overview();
		assertEquals(o.withMood(m).withAppeal(a), o.withAppeal(a).withMood(m));
		assertEquals(m, o.withMood(m).withAppeal(a).mood());
	}
}
