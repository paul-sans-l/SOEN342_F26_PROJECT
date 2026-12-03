package soen342;

public final class ReferralService {
    private final ReferralRepository repository;
    private final HealthcareProfessionalSchedule availability;

    public ReferralService(ReferralRepository repository, HealthcareProfessionalSchedule availability) {
        this.repository = repository;
        this.availability = availability;
    }

    public Referral createReferral(Patient patient, HealthcareProfessional professional, Integer specialtyId,
                                   Integer requestedProfessionalId, String clinicalReason, String priority,
                                   String referralType) {
        validateReferralInformation(clinicalReason, priority, specialtyId, requestedProfessionalId);
        Specialty specialty = specialtyId == null ? null : availability.findSpecialty(specialtyId);
        if (specialtyId != null && specialty == null) {
            throw new IllegalArgumentException("specialty not found");
        }
        HealthcareProfessional requested = requestedProfessionalId == null ? null
                : availability.findProfessional(requestedProfessionalId);
        if (requestedProfessionalId != null && requested == null) {
            throw new IllegalArgumentException("requested professional not found");
        }
        int nextId = repository.findAll().stream().mapToInt(Referral::referralId).max().orElse(0) + 1;
        String type = referralType == null || referralType.isBlank() ? null : referralType.strip();
        var referral = new Referral(nextId, patient, professional, specialty, requested,
                clinicalReason.strip(), priority.strip(), "Created", type);
        repository.save(referral);
        return referral;
    }

    public void validateReferralInformation(String clinicalReason, String priority, Integer specialtyId,
                                            Integer requestedProfessionalId) {
        if (clinicalReason == null || clinicalReason.isBlank() || priority == null || priority.isBlank()) {
            throw new IllegalArgumentException("required referral information missing");
        }
        if (specialtyId == null && requestedProfessionalId == null) {
            throw new IllegalArgumentException("a requested specialty or professional is required");
        }
    }
}
