package soen342;

import java.time.LocalDate;

/**
 * Value object holding the export filters. selectionType is "Professional", "Patient" or "ReferralType";
 * selectionId is used for the first two, referralType for the last.
 */
public record AppointmentExportCriteria(
        String selectionType, Integer selectionId, String referralType, LocalDate startDate) {

    public static final String PROFESSIONAL = "Professional";
    public static final String PATIENT = "Patient";
    public static final String REFERRAL_TYPE = "ReferralType";

    public AppointmentExportCriteria {
        if (!PROFESSIONAL.equals(selectionType) && !PATIENT.equals(selectionType)
                && !REFERRAL_TYPE.equals(selectionType)) {
            throw new IllegalArgumentException("selection must be Professional, Patient or ReferralType");
        }
        if (startDate == null) {
            throw new IllegalArgumentException("a start date is required");
        }
    }
}
