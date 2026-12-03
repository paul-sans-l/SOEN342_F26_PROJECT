package soen342;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Checks arrival registration and the consultation flow ending with additional notes, across sessions. */
public final class ConsultationCheck {
    private static int failures;

    private ConsultationCheck() {}

    private record Session(DataSource dataSource, PatientRepository patients, ScheduleRepository schedules,
                           AppointmentService appointments, HealthcareProfessionalSchedule availability,
                           AppointmentController controller, ConsultationRepository repository,
                           ConsultationService consultations) {
        static Session open(Path database, Clock clock) {
            var dataSource = new DataSource(database, Path.of("db", "schema.sql"));
            var patients = new PatientRepository(dataSource);
            var schedules = new ScheduleRepository(dataSource);
            var services = new MedicalServiceRepository(dataSource);
            var referrals = new ReferralRepository(dataSource, patients, schedules);
            var appointments = new AppointmentService(clock,
                    new AppointmentRepository(dataSource, patients, schedules, services, referrals), services,
                    new ResourceService(clock, new ResourceRepository(dataSource)));
            var availability = new HealthcareProfessionalSchedule(clock, appointments, schedules);
            var repository = new ConsultationRepository(dataSource);
            return new Session(dataSource, patients, schedules, appointments, availability,
                    new AppointmentController(patients, availability, appointments, referrals), repository,
                    new ConsultationService(repository, appointments, clock));
        }
    }

    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("soen342-consultation-check-");
        try {
            run(directory.resolve("clinic.db"), directory);
        } catch (Exception | Error e) {
            e.printStackTrace(System.out);
            failures++;
        } finally {
            try (Stream<Path> files = Files.walk(directory)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(file);
                }
            }
        }
        System.out.println(failures == 0 ? "ALL CHECKS PASSED" : failures + " CHECK(S) FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static Appointment book(Session s, Patient patient, int professionalId, String day, String time) {
        var schedule = s.availability.searchAvailabilityForProfessional(professionalId, LocalDate.parse(day),
                LocalDate.parse(day)).stream().filter(x -> x.startTime().toString().endsWith(time)).findFirst()
                .orElseThrow();
        return s.controller.requestAppointment(patient.patientId(), schedule.scheduleId(), 1);
    }

    private static void run(Path database, Path directory) throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-11-01T14:00:00Z"), ZoneId.of("America/Toronto"));
        Session s = Session.open(database, clock);
        s.availability.loadClinicLocations(Path.of("data", "clinic_locations.csv"));
        s.patients.loadPatients(Path.of("data", "demo", "patients.csv"));
        s.appointments.loadMedicalServices(Path.of("data", "medical_services.csv"));
        Path csv = directory.resolve("availability.csv");
        Files.writeString(csv, String.join("\n",
                "First Name,Last Name,Title,Specialty,Date,Start,End",
                "Grace,Miller,Dr.,Family Medicine,2026-11-01,15:00,15:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-01,16:00,16:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-01,17:00,17:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-09,09:00,09:30",
                "James,Carter,Dr.,Cardiology,2026-11-12,10:00,10:30", ""));
        s.availability.importAvailability(csv, 1);
        int grace = 1;
        int james = 2;
        Patient a = s.patients.patients().get(0);
        Patient b = s.patients.patients().get(1);
        Appointment first = book(s, a, grace, "2026-11-01", "15:00");
        Appointment second = book(s, b, grace, "2026-11-01", "16:00");
        Appointment third = book(s, b, grace, "2026-11-01", "17:00");
        Appointment later = book(s, a, grace, "2026-11-09", "09:00");
        s.appointments.updateStatus(third.appointmentId(), "Cancelled");

        // Register arrival.
        expectError("arrival: unknown appointment", "appointment not found", () -> s.appointments.registerArrival(99));
        expectError("arrival: only for today's appointments", "no appointment scheduled today",
                () -> s.appointments.registerArrival(later.appointmentId()));
        expectError("arrival: cancelled appointment rejected", "appointment is cancelled",
                () -> s.appointments.registerArrival(third.appointmentId()));
        expectError("arrival: appointment of another patient rejected", "appointment does not match this patient",
                () -> s.appointments.registerArrival(first.appointmentId(), b.patientId()));
        check("arrival: Confirmed -> Arrived (saved)",
                s.controller.registerArrival(first.appointmentId()).status().equals("Arrived")
                        && s.appointments.findAppointment(first.appointmentId()).status().equals("Arrived"));
        expectError("arrival: registering twice rejected", "arrival already registered",
                () -> s.appointments.registerArrival(first.appointmentId()));

        // Start consultation.
        expectError("start: patient must have arrived", "patient has not arrived for this appointment",
                () -> s.consultations.startConsultation(second.appointmentId(), grace));
        expectError("start: only the appointment's professional", "appointment does not belong to this professional",
                () -> s.consultations.startConsultation(first.appointmentId(), james));
        expectError("start: unknown appointment", "appointment not found",
                () -> s.consultations.startConsultation(99, grace));
        expectError("record: needs a consultation in progress", "no consultation in progress",
                () -> s.consultations.recordClinicalInformation("o", "d", "t", "f"));
        Consultation consultation = s.consultations.startConsultation(first.appointmentId(), grace);
        check("start: consultation created with id and date", consultation.consultationId() == 1
                && consultation.consultationDate().toLocalDate().equals(LocalDate.of(2026, 11, 1))
                && consultation.appointment().appointmentId() == first.appointmentId());
        expectError("end: needs a clinical record first",
                "record the clinical information before ending the consultation",
                () -> s.consultations.endConsultation("too early"));
        ClinicalRecord record = s.consultations.recordClinicalInformation("Elevated blood pressure",
                "Hypertension stage two", "Reduce salt", "Return in a month");
        check("record: clinical record created", record.clinicalRecordId() == 1
                && record.consultationId() == consultation.consultationId() && record.additionalNotes() == null);
        expectError("record: only one clinical record per consultation",
                "clinical information is already recorded for this consultation",
                () -> s.consultations.recordClinicalInformation("x", "y", "z", "w"));
        Consultation done = s.consultations.endConsultation("Prescription to be handled at pharmacy; invoice by mail.");
        check("end: appointment Completed", done.appointment().status().equals("Completed")
                && s.appointments.findAppointment(first.appointmentId()).status().equals("Completed"));
        expectError("end: consultation is closed afterwards", "no consultation in progress",
                () -> s.consultations.endConsultation("again"));
        expectError("start: completed appointment cannot be consulted again",
                "patient has not arrived for this appointment",
                () -> s.consultations.startConsultation(first.appointmentId(), grace));

        // Read back in a new session (new DataSource, repositories and services).
        Session t = Session.open(database, clock);
        Appointment stored = t.appointments.findAppointment(first.appointmentId());
        check("persisted: appointment status Completed", stored != null && stored.status().equals("Completed"));
        Consultation storedConsultation = t.repository.findConsultationByAppointment(stored);
        check("persisted: consultation found by appointment", storedConsultation != null
                && storedConsultation.consultationId() == consultation.consultationId()
                && storedConsultation.consultationDate().equals(consultation.consultationDate()));
        ClinicalRecord storedRecord = t.repository.findClinicalRecordByConsultation(consultation.consultationId());
        check("persisted: clinical record with all fields and additional notes", storedRecord != null
                && storedRecord.equals(record.withAdditionalNotes(
                        "Prescription to be handled at pharmacy; invoice by mail.")));
        check("persisted: other appointments untouched", t.appointments.findAppointment(second.appointmentId())
                .status().equals("Confirmed")
                && t.appointments.findAppointment(third.appointmentId()).status().equals("Cancelled"));
        check("persisted: consultation row holds professional and patient", rowCheck(t, grace, a.patientId()));
        check("persisted: next consultation id continues", t.repository.nextConsultationId() == 2
                && t.repository.nextClinicalRecordId() == 2);

        // Out of scope: prescriptions, payments, invoices.
        try (Stream<Path> files = Files.list(Path.of("src", "soen342"))) {
            var offenders = files.map(p -> p.getFileName().toString().toLowerCase(Locale.ROOT))
                    .filter(n -> n.contains("prescription") || n.contains("invoice") || n.contains("payment")
                            || n.contains("medication")).toList();
            check("no prescription/invoice/payment/medication classes in src " + offenders, offenders.isEmpty());
        }
        String schema = Files.readString(Path.of("db", "schema.sql")).toLowerCase(Locale.ROOT);
        var tables = schema.lines().map(String::strip).filter(l -> l.startsWith("create table")).toList();
        check("no prescription/invoice/payment/medication tables in schema.sql",
                tables.stream().noneMatch(l -> l.contains("prescription") || l.contains("invoice")
                        || l.contains("payment") || l.contains("medication")) && !tables.isEmpty());
    }

    private static boolean rowCheck(Session s, int professionalId, int patientId) throws Exception {
        try (var connection = s.dataSource.getConnection();
             var statement = connection.createStatement();
             var rows = statement.executeQuery(
                     "SELECT professional_id, patient_id FROM consultation WHERE consultation_id = 1")) {
            return rows.next() && rows.getInt(1) == professionalId && rows.getInt(2) == patientId;
        }
    }

    private static void expectError(String name, String message, Supplier<?> action) {
        try {
            action.get();
            check(name + " (no error raised)", false);
        } catch (IllegalArgumentException | IllegalStateException e) {
            check(name + " -> \"" + e.getMessage() + "\"", message.equals(e.getMessage()));
        }
    }

    private static void check(String name, boolean condition) {
        System.out.println((condition ? "PASS: " : "FAIL: ") + name);
        if (!condition) {
            failures++;
        }
    }
}
