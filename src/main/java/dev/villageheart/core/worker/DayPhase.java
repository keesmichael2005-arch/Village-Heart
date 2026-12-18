package dev.villageheart.core.worker;

/**
 * The parts of a worker's day (DESIGN section 4). {@code MEET} and {@code TAVERN} (#116: the evening at the tavern) are appended: ordinals of
 * the earlier values stay put.
 */
public enum DayPhase { WAKE, WORK, GO_HOME, SLEEP, MEET, TAVERN }
