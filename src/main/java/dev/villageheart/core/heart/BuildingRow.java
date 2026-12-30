package dev.villageheart.core.heart;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * @param moreReasons reasons beyond the {@link HeartLimits#MAX_REASONS} listed
 * @param appeal      a scored House's appeal (#134); empty for one not scored yet, an invalid one and every other building
 */
public record BuildingRow(String typeId, int x, int y, int z, RowStatus status, List<TextLine> reasons, int moreReasons,
		DetailKind detail, int detailCount, int workersHere, Optional<AppealRow> appeal) {
	/** With no appeal (the shape before #134). */
	public BuildingRow(String typeId, int x, int y, int z, RowStatus status, List<TextLine> reasons, int moreReasons, DetailKind detail,
			int detailCount, int workersHere) {
		this(typeId, x, y, z, status, reasons, moreReasons, detail, detailCount, workersHere, Optional.empty());
	}

	public BuildingRow {
		Objects.requireNonNull(typeId, "typeId");
		Objects.requireNonNull(status, "status");
		Objects.requireNonNull(detail, "detail");
		Objects.requireNonNull(appeal, "appeal");
		reasons = List.copyOf(reasons);
	}
}
