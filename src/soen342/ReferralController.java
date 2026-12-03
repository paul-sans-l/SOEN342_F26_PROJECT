package soen342;

import java.util.List;

public final class ReferralController {
    private final PatientRepository patients;
    private final ReferralService referrals;
    private Patient selectedPatient;

    public ReferralController(PatientRepository patients, ReferralService referrals) {
        this.patients = patients;
        this.referrals = referrals;
    }

    public List<Patient> searchPatient(String insuranceNumber) {
        var found = patients.searchPatient(insuranceNumber);
        if (found.isEmpty()) {
            throw new IllegalArgumentException("no patient found");
        }
        return found;
    }

    public Patient selectPatient(int patientId) {
        selectedPatient = patients.identifyPatient(patientId);
        return selectedPatient;
    }

    public Referral createReferral(String clinicalReason, String priority, Integer specialtyId,
                                   Integer requestedProfessionalId, String referralType,
                                   HealthcareProfessional professional) {
        if (selectedPatient == null) {
            throw new IllegalArgumentException("Select a patient before creating a referral");
        }
        return referrals.createReferral(selectedPatient, professional, specialtyId, requestedProfessionalId,
                clinicalReason, priority, referralType);
    }
}
