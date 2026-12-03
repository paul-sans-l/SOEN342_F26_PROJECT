package soen342;

public final class ConsultationController {
    private final ConsultationService service;

    public ConsultationController(ConsultationService service) {
        this.service = service;
    }

    public Consultation startConsultation(int appointmentId, int professionalId) {
        return service.startConsultation(appointmentId, professionalId);
    }

    public ClinicalRecord recordClinicalInformation(String observations, String diagnosis,
                                                    String treatmentRecommendations, String followUpRequirements) {
        return service.recordClinicalInformation(observations, diagnosis, treatmentRecommendations,
                followUpRequirements);
    }

    public Consultation endConsultation(String additionalNotes) {
        return service.endConsultation(additionalNotes);
    }
}
