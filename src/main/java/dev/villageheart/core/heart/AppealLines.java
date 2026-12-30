package dev.villageheart.core.heart;

import dev.villageheart.core.Balance;
import dev.villageheart.core.appeal.AppealBand;
import dev.villageheart.core.appeal.AppealHint;
import dev.villageheart.core.building.BuildingType;
import dev.villageheart.core.heart.CaravanLines.Text;
import java.util.ArrayList;
import java.util.List;

/**
 * What the Heart book writes about appeal (#134): the lines on a House's page of the Buildings bookmark, and the Village page's section. The
 * scores come from the server ({@link AppealRow}, {@link AppealView}); here they only get their words. Every village line fits the page whole
 * (AppealLinesTest, with the default font's widths); the hint on a House's page may wrap.
 */
public final class AppealLines {
	private AppealLines() {}

	/** The least room between a heading and the short form written at its right. */
	public static final int GAP = 4;

	/**
	 * A House's page: its score with its band, then what would raise it the most (nothing when nothing is left to add). A House with no score
	 * yet says so; an invalid House and every other building have no line.
	 */
	public static List<Text> house(BuildingRow b) {
		if (!b.typeId().equals(BuildingType.HOUSE.id()) || b.status() == RowStatus.INVALID) return List.of();
		if (b.appeal().isEmpty()) return List.of(new Text("appeal.none"));
		List<Text> out = new ArrayList<>();
		out.add(score(b.appeal().get().score()));
		b.appeal().get().hint().ifPresent(h -> out.add(hint(h)));
		return out;
	}

	private static Text score(int score) { return new Text("appeal.score", Integer.toString(score), AppealBand.of(score).displayName()); }

	private static Text hint(AppealHint h) {
		String have = Integer.toString(h.have()), need = Integer.toString(h.need());
		return switch (h.part()) {
			case LIGHT -> new Text(HeartTexts.countSuffix("appeal.hint.light", h.have()), have);
			case SPACE -> new Text(HeartTexts.countSuffix("appeal.hint.space", h.have()), have, need);
			case DECOR -> new Text("appeal.hint.decor");
			case WINDOWS -> new Text("appeal.hint.windows", have, need);
		};
	}

	/** The Village page: the village's score with its band, or that it has none yet. */
	public static Text village(AppealView v) { return v.scored() ? score(v.village()) : new Text("appeal.none"); }

	/** What the village's score is made of: the Houses' average, then the outdoor parts, or when they come. */
	public static List<Text> villageParts(AppealView v) {
		List<Text> out = new ArrayList<>();
		out.add(v.houses() == AppealView.NOT_SCORED ? new Text("appeal.no_houses") : new Text("appeal.houses", Integer.toString(v.houses())));
		if (v.scored()) {
			out.add(new Text("appeal.roads_light", Integer.toString(v.roads()), Integer.toString(v.light())));
			out.add(new Text("appeal.greenery", Integer.toString(v.greenery())));
		} else {
			out.add(new Text("appeal.at_dawn"));
		}
		return out;
	}

	/** {@link #village} for a page with no room for its section, from the longest form to the shortest ({@link CaravanLines#choose}). */
	public static List<Text> villageShort(AppealView v) {
		return List.of(village(v), v.scored() ? new Text("appeal.short", Integer.toString(v.village())) : new Text("appeal.short_none"));
	}

	/** The tooltip: how the village's score is made up. */
	public static Text villageTip() {
		long houses = Math.round(100 * Balance.APPEAL_HOUSES_SHARE);
		return new Text("appeal.tip", Long.toString(houses), Long.toString(100 - houses));
	}
}
