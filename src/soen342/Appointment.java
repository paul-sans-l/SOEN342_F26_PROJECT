package soen342;

import java.time.LocalDateTime;

/** referral is optional (Referral "0..1" -- "0..*" Appointment). */
public record Appointment(
        int appointmentId,
        LocalDateTime startTime,
        LocalDateTime endTime,
        String status,
        Patient patient,
        HealthcareProfessional professional,
        ClinicLocation location,
        MedicalService medicalService,
        AppointmentRequest request,
        Referral referral) {

    public Appointment {
        if (!startTime.isBefore(endTime)) {
            throw new IllegalArgumentException("appointment start time must be earlier than its end time");
        }
    }
}
