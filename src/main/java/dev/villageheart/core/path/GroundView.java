package dev.villageheart.core.path;

/** A rectangle of top-block kinds. Inclusive bounds. */
public interface GroundView {
	GroundKind kind(int x, int z);
	int minX();
	int maxX();
	int minZ();
	int maxZ();
}
