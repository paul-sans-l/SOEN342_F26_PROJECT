package soen342;

import java.util.List;

public final class ReferralInterface {
    private final ReferralController controller;
    private HealthcareProfessional loggedInProfessional;

    public ReferralInterface(ReferralController controller) {
        this.controller = controller;
    }

    /** The Healthcare Professional creating referrals; recorded as the referring professional. */
    public void identifyProfessional(HealthcareProfessional professional) {
        this.loggedInProfessional = professional;
    }

    public List<Patient> searchPatient(String insuranceNumber) {
        return controller.searchPatient(insuranceNumber);
    }

    public Patient selectPatient(int patientId) {
        return controller.selectPatient(patientId);
    }

    public Referral createReferral(String clinicalReason, String priority, Integer specialtyId,
                                   Integer requestedProfessionalId, String referralType) {
        return controller.createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId,
                referralType, loggedInProfessional);
    }
}
