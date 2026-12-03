package soen342;

import java.time.LocalDateTime;

/** A consultation conducted for one appointment; its professional and patient are those of the appointment. */
public record Consultation(int consultationId, Appointment appointment, LocalDateTime consultationDate) {}
