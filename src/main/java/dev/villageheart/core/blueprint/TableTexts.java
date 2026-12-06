package dev.villageheart.core.blueprint;

import java.util.LinkedHashMap;
import java.util.Map;

/** The words of the Builder's Table screen and of its replies: every key with its English text (the lang file must say the same). */
public final class TableTexts {
	private TableTexts() {}

	public static final String PREFIX = "gui.villageheart.table.";
	public static final Map<String, String> EN = new LinkedHashMap<>();

	static {
		EN.put("title", "Builder's Table");
		EN.put("blueprints", "Blueprints");
		EN.put("materials", "Materials (in Storage / needed)");
		EN.put("size", "Size: %s x %s x %s");
		EN.put("get_book", "Get a Blueprint Book");
		EN.put("builds", "Builds");
		EN.put("builds_none", "No builds in progress");
		EN.put("cancel", "Cancel");
		EN.put("locked", "Requires %s tier");
		EN.put("no_permission", "Only a Steward or the Owner can start a blueprint");
		EN.put("too_many", "Too many builds at once (max 8)");
		EN.put("got_book", "You got a Blueprint Book");
		EN.put("have_book", "You already have a Blueprint Book");
		EN.put("cancelled", "Build cancelled");
		EN.put("unknown", "Unknown blueprint");
		EN.put("no_such_build", "That build is gone");
		EN.put("too_fast", "Too fast");
		EN.put("builder", "Builder: %s");
		EN.put("no_builder", "No builder yet");
		EN.put("select", "Select a blueprint");
		EN.put("stale", "This screen is out of date");
		EN.put("line_hint", "Two clicks: start and end, up to 32 blocks");
		EN.put("materials_wall", "Per block (in Storage / needed)");
		EN.put("materials_gate", "At 5 blocks; +3 cobblestone per extra block");
		EN.put("gate_note", "Villagers cannot open fence gates");
		EN.put("line_tag", "line");
		EN.put("enter", "Enter sandbox");
		EN.put("save", "Save");
		EN.put("edit", "Edit");
		EN.put("reset", "Reset");
		EN.put("exit", "Leave sandbox");
		EN.put("delete", "Delete");
		EN.put("name", "Name");
		EN.put("saved", "Saved %s");
		EN.put("deleted", "Deleted %s");
		EN.put("full", "The book is full (100 plans)");
		EN.put("empty_plan", "Nothing to save: place some blocks");
		EN.put("need_name", "Name the plan");
		EN.put("entered", "Creative sandbox. Fly, build, then Save.");
		EN.put("left", "Back in the village");
		EN.put("reset_done", "Sandbox cleared");
		EN.put("edited", "Loaded %s into the sandbox");
		EN.put("no_sandbox", "Only a Steward or the Owner can use the sandbox");
		EN.put("need_sandbox", "Enter the sandbox first");
		EN.put("cannot_enter", "The sandbox could not be entered");
		EN.put("in_sandbox", "Not available in the sandbox");
		EN.put("left_out", "%s blocks were left out: villagers cannot get them");
		EN.put("sure", "Click again");
		EN.put("plans_none", "No plans yet: build one in the sandbox");
	}

	public static String key(String suffix) {
		if (!EN.containsKey(suffix)) throw new IllegalArgumentException("unknown table text: " + suffix);
		return PREFIX + suffix;
	}

	public static String english(String suffix) { return EN.get(suffix); }
}
