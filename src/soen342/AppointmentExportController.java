package soen342;

import java.time.Clock;
import java.time.LocalDate;

public final class AppointmentExportController {
    private final AppointmentExportService service;
    private final PatientRepository patients;
    private final HealthcareProfessionalSchedule availability;
    private final ReferralRepository referrals;
    private final Clock clock;

    public AppointmentExportController(AppointmentExportService service, PatientRepository patients,
                                       HealthcareProfessionalSchedule availability,
                                       ReferralRepository referrals, Clock clock) {
        this.service = service;
        this.patients = patients;
        this.availability = availability;
        this.referrals = referrals;
        this.clock = clock;
    }

    /** selection is a professional ID, a patient ID or a referral type, depending on selectionType. */
    public CalendarFile exportAppointments(String selectionType, String selection, LocalDate startDate) {
        LocalDate from = startDate == null ? LocalDate.now(clock) : startDate;
        AppointmentExportCriteria criteria;
        switch (selectionType) {
            case AppointmentExportCriteria.PROFESSIONAL -> {
                int id = Csv.id(selection);
                if (availability.findProfessional(id) == null) {
                    throw new IllegalArgumentException("professional not found");
                }
                criteria = new AppointmentExportCriteria(selectionType, id, null, from);
            }
            case AppointmentExportCriteria.PATIENT -> {
                int id = Csv.id(selection);
                try {
                    patients.identifyPatient(id);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("patient not found");
                }
                criteria = new AppointmentExportCriteria(selectionType, id, null, from);
            }
            case AppointmentExportCriteria.REFERRAL_TYPE -> {
                String type = selection == null ? "" : selection.strip();
                if (type.isEmpty() || !referrals.existsWithType(type)) {
                    throw new IllegalArgumentException("no referral of that type");
                }
                criteria = new AppointmentExportCriteria(selectionType, null, type, from);
            }
            default -> throw new IllegalArgumentException("selection must be Professional, Patient or ReferralType");
        }
        return service.exportAppointments(criteria);
    }
}
