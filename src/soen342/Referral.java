package soen342;

/** requestedSpecialty, requestedProfessional and referralType are optional; at least one requested target is required. */
public record Referral(
        int referralId,
        Patient patient,
        HealthcareProfessional referringProfessional,
        Specialty requestedSpecialty,
        HealthcareProfessional requestedProfessional,
        String clinicalReason,
        String priority,
        String status,
        String referralType) {

    public Referral {
        if (referringProfessional == null) {
            throw new IllegalArgumentException("a referring professional is required");
        }
        if (requestedSpecialty == null && requestedProfessional == null) {
            throw new IllegalArgumentException("a requested specialty or professional is required");
        }
    }
}
