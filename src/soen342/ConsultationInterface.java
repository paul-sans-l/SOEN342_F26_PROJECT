package soen342;

public final class ConsultationInterface {
    private final ConsultationController controller;
    private Integer professionalId;

    public ConsultationInterface(ConsultationController controller) {
        this.controller = controller;
    }

    /** The logged-in Healthcare Professional conducting the consultation. */
    public void identifyProfessional(int professionalId) {
        this.professionalId = professionalId;
    }

    public Consultation startConsultation(int appointmentId) {
        if (professionalId == null) {
            throw new IllegalArgumentException("Identify the professional before starting a consultation");
        }
        return controller.startConsultation(appointmentId, professionalId);
    }

    public ClinicalRecord recordClinicalInformation(String observations, String diagnosis,
                                                    String treatmentRecommendations, String followUpRequirements) {
        return controller.recordClinicalInformation(observations, diagnosis, treatmentRecommendations,
                followUpRequirements);
    }

    public Consultation endConsultation(String additionalNotes) {
        return controller.endConsultation(additionalNotes);
    }
}
