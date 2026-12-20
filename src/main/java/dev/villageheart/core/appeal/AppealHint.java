package dev.villageheart.core.appeal;

/**
 * What would raise a House's appeal the most (#134): the part missing the most points, with its numbers.
 *
 * @param part the part
 * @param have LIGHT: dark floor spots; SPACE: beds; DECOR: decoration items; WINDOWS: window blocks
 * @param need SPACE: floor cells; WINDOWS: window blocks for full points; otherwise 0
 */
public record AppealHint(AppealPart part, int have, int need) {}
