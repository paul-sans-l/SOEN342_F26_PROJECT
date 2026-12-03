package soen342;

public final class AppointmentController {
    private final PatientRepository patients;
    private final HealthcareProfessionalSchedule availability;
    private final AppointmentService appointments;
    private final ReferralRepository referrals;

    public AppointmentController(PatientRepository patients, HealthcareProfessionalSchedule availability,
                                 AppointmentService appointments, ReferralRepository referrals) {
        this.referrals = referrals;
        this.patients = patients;
        this.availability = availability;
        this.appointments = appointments;
    }

    public int identifyPatient(String firstName, String lastName, String insuranceNumber) {
        return patients.identifyPatient(firstName, lastName, insuranceNumber).patientId();
    }

    public Appointment requestAppointment(int patientId, int scheduleId, int serviceId) {
        return requestAppointment(patientId, scheduleId, serviceId, null);
    }

    public Appointment requestAppointment(int patientId, int scheduleId, int serviceId, Integer referralId) {
        Patient patient = patients.identifyPatient(patientId);
        Schedule schedule = availability.scheduleForBooking(scheduleId);
        HealthcareProfessional professional = availability.selectProfessional(schedule.professionalId());
        Referral referral = null;
        if (referralId != null) {
            referral = referrals.findById(referralId);
            if (referral == null) {
                throw new IllegalArgumentException("referral not found");
            }
            if (referral.patient().patientId() != patientId) {
                throw new IllegalArgumentException("referral does not belong to this patient");
            }
        }
        return appointments.createAppointment(patient, schedule, professional, serviceId, referral);
    }

    public Appointment registerArrival(int appointmentId) {
        return appointments.registerArrival(appointmentId);
    }
}
