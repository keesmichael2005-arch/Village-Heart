package dev.villageheart.core.path;

/** The ground columns {@link PathPlanner} searches. Any x, z may be asked for; outside what is known a view answers {@link Terrain#BLOCKED}. */
public interface RouteView {
	Terrain terrain(int x, int z);

	/** Y of the top block of the column (the water surface block for water). Only read where the terrain is not BLOCKED. */
	int height(int x, int z);
}
