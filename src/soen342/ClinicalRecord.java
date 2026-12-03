package soen342;

/**
 * Clinical information of one consultation. additionalNotes is the free-text field used when closing the
 * appointment (it replaces prescription, payment and invoice tracking, which are out of scope).
 */
public record ClinicalRecord(
        int clinicalRecordId,
        int consultationId,
        String observations,
        String diagnosis,
        String treatmentRecommendations,
        String followUpRequirements,
        String additionalNotes) {

    public ClinicalRecord withAdditionalNotes(String notes) {
        return new ClinicalRecord(clinicalRecordId, consultationId, observations, diagnosis,
                treatmentRecommendations, followUpRequirements, notes);
    }
}
