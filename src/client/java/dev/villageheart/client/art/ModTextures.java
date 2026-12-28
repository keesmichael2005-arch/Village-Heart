package dev.villageheart.client.art;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * GUI sprites drawn by the Heart screen and the Builder's Table. The file path is the string literal so a test can
 * check the PNG exists; the sprite id is that path under {@code textures/gui/sprites/} without the suffix.
 */
@Environment(EnvType.CLIENT)
public final class ModTextures {
	private ModTextures() {}

	public static final Identifier TAB_OVERVIEW = sprite("textures/gui/sprites/heart/tab_overview.png");
	public static final Identifier TAB_VILLAGERS = sprite("textures/gui/sprites/heart/tab_villagers.png");
	public static final Identifier TAB_BUILDINGS = sprite("textures/gui/sprites/heart/tab_buildings.png");
	public static final Identifier TAB_STOCKPILE = sprite("textures/gui/sprites/heart/tab_stockpile.png");
	public static final Identifier TAB_RANKS = sprite("textures/gui/sprites/heart/tab_ranks.png");
	public static final Identifier[] TABS = {TAB_OVERVIEW, TAB_VILLAGERS, TAB_BUILDINGS, TAB_STOCKPILE, TAB_RANKS, TAB_OVERVIEW, TAB_STOCKPILE, TAB_VILLAGERS};

	/** The open book of the Heart screen (#148), 320 x 200, drawn by scripts/art/heart_book.py (not the Java generator). */
	public static final Identifier HEART_BOOK = Identifier.fromNamespaceAndPath("villageheart", "textures/gui/heart_book.png");
	/** The bookmark ribbons, 30 x 16 each, drawn by scripts/art/heart_book.py; a bookmark the viewer may not open is the grey one. */
	public static final Identifier RIBBON_VILLAGE = sprite("textures/gui/sprites/heart/ribbon_village.png");
	public static final Identifier RIBBON_PEOPLE = sprite("textures/gui/sprites/heart/ribbon_people.png");
	public static final Identifier RIBBON_BUILDINGS = sprite("textures/gui/sprites/heart/ribbon_buildings.png");
	public static final Identifier RIBBON_STORES = sprite("textures/gui/sprites/heart/ribbon_stores.png");
	public static final Identifier RIBBON_MARKET = sprite("textures/gui/sprites/heart/ribbon_market.png");
	public static final Identifier RIBBON_MEMBERS = sprite("textures/gui/sprites/heart/ribbon_members.png");
	public static final Identifier RIBBON_GUIDE = sprite("textures/gui/sprites/heart/ribbon_guide.png");
	public static final Identifier RIBBON_CHARTS = sprite("textures/gui/sprites/heart/ribbon_charts.png");
	public static final Identifier RIBBON_LOCKED = sprite("textures/gui/sprites/heart/ribbon_locked.png");
	public static final int RIBBON_W = 30, RIBBON_H = 16;
	/** The red wax seal on the book's corner and the village map scrap out of its side (#155), drawn by scripts/art/heart_book.py. */
	public static final Identifier HEART_SEAL = Identifier.fromNamespaceAndPath("villageheart", "textures/gui/heart_seal.png");
	public static final Identifier HEART_MAP_SCRAP = Identifier.fromNamespaceAndPath("villageheart", "textures/gui/heart_map_scrap.png");
	/** The gold frame of a spread's illuminated letter and the drawn rule under its title (#155). */
	public static final Identifier INITIAL_FRAME = sprite("textures/gui/sprites/heart/initial_frame.png");
	public static final Identifier DIVIDER = sprite("textures/gui/sprites/heart/divider.png");

	public static final Identifier TIER_HAMLET = sprite("textures/gui/sprites/heart/tier_hamlet.png");
	public static final Identifier TIER_VILLAGE = sprite("textures/gui/sprites/heart/tier_village.png");
	public static final Identifier TIER_TOWN = sprite("textures/gui/sprites/heart/tier_town.png");

	public static final Identifier RANK_OWNER = sprite("textures/gui/sprites/heart/rank_owner.png");
	public static final Identifier RANK_STEWARD = sprite("textures/gui/sprites/heart/rank_steward.png");
	public static final Identifier RANK_RESIDENT = sprite("textures/gui/sprites/heart/rank_resident.png");
	public static final Identifier RANK_VISITOR = sprite("textures/gui/sprites/heart/rank_visitor.png");

	public static final Identifier GOAL_MET = sprite("textures/gui/sprites/heart/goal_met.png");
	public static final Identifier GOAL_OPEN = sprite("textures/gui/sprites/heart/goal_open.png");
	public static final Identifier ALERT_DANGER = sprite("textures/gui/sprites/heart/alert_danger.png");
	public static final Identifier ALERT_WARNING = sprite("textures/gui/sprites/heart/alert_warning.png");

	public static final Identifier STATUS_VALID = sprite("textures/gui/sprites/heart/status_valid.png");
	public static final Identifier STATUS_INVALID = sprite("textures/gui/sprites/heart/status_invalid.png");
	public static final Identifier STATUS_UNCHECKED = sprite("textures/gui/sprites/heart/status_unchecked.png");
	public static final Identifier STATUS_PROGRESS = sprite("textures/gui/sprites/heart/status_progress.png");
	public static final Identifier STATUS_WAITING = sprite("textures/gui/sprites/heart/status_waiting.png");
	public static final Identifier STATUS_BLOCKED = sprite("textures/gui/sprites/heart/status_blocked.png");

	public static final Identifier NEED_FOOD = sprite("textures/gui/sprites/heart/need_food.png");
	public static final Identifier NEED_BED = sprite("textures/gui/sprites/heart/need_bed.png");
	public static final Identifier NEED_PAY = sprite("textures/gui/sprites/heart/need_pay.png");

	public static final Identifier TABLE_BLUEPRINT = sprite("textures/gui/sprites/table/blueprint.png");
	public static final Identifier TABLE_LOCKED = sprite("textures/gui/sprites/table/locked.png");
	public static final Identifier TABLE_MATERIALS = sprite("textures/gui/sprites/table/materials.png");

	private static Identifier sprite(String file) {
		String id = file.substring("textures/gui/sprites/".length(), file.length() - ".png".length());
		return Identifier.fromNamespaceAndPath("villageheart", id);
	}

	/** The ink icon leading a caravan line on the Market (#155). */
	public static Identifier caravan(dev.villageheart.core.heart.CaravanLines.Icon icon) {
		return sprite("textures/gui/sprites/heart/" + icon.sprite() + ".png");
	}

	public static Identifier job(String jobId) {
		return sprite("textures/gui/sprites/heart/job_" + jobId + ".png");
	}

	public static Identifier building(String typeId) {
		return sprite("textures/gui/sprites/heart/building_" + typeId + ".png");
	}

	public static Identifier rank(dev.villageheart.core.Rank rank) {
		return switch (rank) {
			case OWNER -> RANK_OWNER;
			case STEWARD -> RANK_STEWARD;
			case RESIDENT -> RANK_RESIDENT;
			case VISITOR -> RANK_VISITOR;
		};
	}

	public static Identifier ribbon(dev.villageheart.core.heart.HeartBook.Bookmark b) {
		return switch (b) {
			case VILLAGE -> RIBBON_VILLAGE;
			case PEOPLE -> RIBBON_PEOPLE;
			case BUILDINGS -> RIBBON_BUILDINGS;
			case STORES -> RIBBON_STORES;
			case MARKET -> RIBBON_MARKET;
			case MEMBERS -> RIBBON_MEMBERS;
			case GUIDE -> RIBBON_GUIDE;
			case CHARTS -> RIBBON_CHARTS;
		};
	}

	private static final Identifier[] BOOKMARK_ICONS = new Identifier[dev.villageheart.core.heart.HeartBook.Bookmark.values().length];

	static {
		for (var b : dev.villageheart.core.heart.HeartBook.Bookmark.values()) {
			BOOKMARK_ICONS[b.ordinal()] = sprite("textures/gui/sprites/heart/" + b.icon() + ".png");
		}
	}

	/** The icon on a bookmark's ribbon, named by the bookmark (GeneratedAssetsTest checks each one exists and shows on its ribbon). */
	public static Identifier bookmarkIcon(dev.villageheart.core.heart.HeartBook.Bookmark b) { return BOOKMARK_ICONS[b.ordinal()]; }

	/** A spread's ink sketch (#155): the small one at the end of its title row, or the bigger one of an empty right page. */
	public static Identifier sketch(dev.villageheart.core.heart.HeartBook.Bookmark b, boolean big) {
		return sprite("textures/gui/sprites/heart/" + b.sketch() + (big ? "_big" : "") + ".png");
	}

	/** A whole texture (not a sprite) at its own size {@code w} x {@code h}. */
	public static void blitTexture(GuiGraphics g, Identifier texture, int x, int y, int w, int h) {
		g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, w, h, w, h);
	}

	/** A sprite at {@code w} x {@code h}. */
	public static void blit(GuiGraphics g, Identifier sprite, int x, int y, int w, int h) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
	}

	/** The book texture at the book's size. */
	public static void blitBook(GuiGraphics g, int x, int y) {
		g.blit(RenderPipelines.GUI_TEXTURED, HEART_BOOK, x, y, 0.0F, 0.0F, dev.villageheart.core.heart.HeartBook.BOOK_W,
				dev.villageheart.core.heart.HeartBook.BOOK_H, dev.villageheart.core.heart.HeartBook.BOOK_W, dev.villageheart.core.heart.HeartBook.BOOK_H);
	}

	public static void blitRibbon(GuiGraphics g, Identifier sprite, int x, int y) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, RIBBON_W, RIBBON_H);
	}

	public static Identifier tier(dev.villageheart.core.Tier tier) {
		return switch (tier) {
			case HAMLET -> TIER_HAMLET;
			case VILLAGE -> TIER_VILLAGE;
			case TOWN -> TIER_TOWN;
		};
	}

	public static void blit(GuiGraphics g, Identifier sprite, int x, int y, int size) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, size, size);
	}
}
