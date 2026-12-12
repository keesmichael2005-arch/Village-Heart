package dev.villageheart.core.job;

import java.util.Locale;

/** The tool a job needs. The lowercase name is part of the lang key {@code status.villageheart.needs_tool.<id>}. */
public enum ToolKind {
	AXE, PICKAXE, HOE,
	/** The rancher's culling weapon (#61): any axe or sword. Not saved anywhere; the id is part of the lang key. */
	AXE_OR_SWORD;

	public String id() { return name().toLowerCase(Locale.ROOT); }
}
