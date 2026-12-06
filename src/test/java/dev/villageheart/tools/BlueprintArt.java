package dev.villageheart.tools;

import java.awt.image.BufferedImage;

/** The Blueprint item: a folded blue sheet, a white plan of a house, and a brass pin from the bell icon. */
public final class BlueprintArt {
	private BlueprintArt() {}

	public static BufferedImage render() {
		return ArtKit.icon16(
				"................",
				"..oooooooooooo..",
				"..olllllllllgo..",
				"..ollllllllloo..",
				"..oll.ll.llloo..",
				"..ollllllllooo..",
				"..ollloooo.loo..",
				"..olllolll.loo..",
				"..olllolll.loo..",
				"..olllolll.loo..",
				"..ollloooo.loo..",
				"..ollllllllllo..",
				"..obbbbbbbbbbo..",
				"..oooooooooooo..",
				"................",
				"................");
	}

	/** The Blueprint Book: a blue book with the same white plan on its cover, a brass clasp and cream pages. */
	public static BufferedImage book() {
		return ArtKit.icon16(
				"................",
				"...oooooooooo...",
				"..onBBBBBBBBBo..",
				"..onBBBBBBBBBo..",
				"..onBllllllBBo..",
				"..onBlbbbblBBo..",
				"..onBlbllblBBo..",
				"..onBlbllblgGo..",
				"..onBllllllgGo..",
				"..onBBBBBBBBBo..",
				"..onBBBBBBBBBo..",
				"..onnnnnnnnnno..",
				"..onwwwwwwwwwo..",
				"..onWWWWWWWWWo..",
				"...oooooooooo...",
				"................");
	}
}
