package soen342;

import java.time.LocalDateTime;

/** A safe copy of one appointment: only a summary and the start and end times, never private data. */
public record CalendarExportEvent(String summary, LocalDateTime startTime, LocalDateTime endTime) {}
