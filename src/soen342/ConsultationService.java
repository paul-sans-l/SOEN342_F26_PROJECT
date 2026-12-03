package soen342;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Expert for conducting a consultation. The consultation in progress is kept here (one console session).
 * Prescriptions, payments and invoices are out of scope: any extra details go in the additional notes.
 */
public final class ConsultationService {
    private final ConsultationRepository repository;
    private final AppointmentService appointments;
    private final Clock clock;
    private Consultation inProgress;
    private ClinicalRecord clinicalRecord;

    public ConsultationService(ConsultationRepository repository, AppointmentService appointments, Clock clock) {
        this.repository = repository;
        this.appointments = appointments;
        this.clock = clock;
    }

    public Consultation startConsultation(int appointmentId, int professionalId) {
        Appointment appointment = appointments.findAppointment(appointmentId);
        if (appointment == null) {
            throw new IllegalArgumentException("appointment not found");
        }
        if (appointment.professional().professionalId() != professionalId) {
            throw new IllegalArgumentException("appointment does not belong to this professional");
        }
        if (!AppointmentService.ARRIVED.equals(appointment.status())) {
            throw new IllegalArgumentException("patient has not arrived for this appointment");
        }
        if (repository.findConsultationByAppointment(appointment) != null) {
            throw new IllegalArgumentException("a consultation already exists for this appointment");
        }
        var consultation = new Consultation(repository.nextConsultationId(), appointment,
                LocalDateTime.now(clock));
        repository.saveConsultation(consultation);
        inProgress = consultation;
        clinicalRecord = null;
        return consultation;
    }

    public ClinicalRecord recordClinicalInformation(String observations, String diagnosis,
                                                    String treatmentRecommendations, String followUpRequirements) {
        requireInProgress();
        if (clinicalRecord != null) {
            throw new IllegalStateException("clinical information is already recorded for this consultation");
        }
        var record = new ClinicalRecord(repository.nextClinicalRecordId(), inProgress.consultationId(),
                orEmpty(observations), orEmpty(diagnosis), orEmpty(treatmentRecommendations),
                orEmpty(followUpRequirements), null);
        repository.saveClinicalRecord(record);
        clinicalRecord = record;
        return record;
    }

    /** Stores the additional notes in the clinical record and marks the appointment "Completed". */
    public Consultation endConsultation(String additionalNotes) {
        requireInProgress();
        if (clinicalRecord == null) {
            throw new IllegalStateException("record the clinical information before ending the consultation");
        }
        repository.saveClinicalRecord(clinicalRecord.withAdditionalNotes(orEmpty(additionalNotes)));
        Appointment completed = appointments.updateStatus(
                inProgress.appointment().appointmentId(), AppointmentService.COMPLETED);
        var finished = new Consultation(inProgress.consultationId(), completed, inProgress.consultationDate());
        inProgress = null;
        clinicalRecord = null;
        return finished;
    }

    private void requireInProgress() {
        if (inProgress == null) {
            throw new IllegalStateException("no consultation in progress");
        }
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text.strip();
    }
}
