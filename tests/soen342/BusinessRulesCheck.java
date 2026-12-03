package soen342;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Checks the six Iteration III business rules in the domain layer and, where they exist, in the database. */
public final class BusinessRulesCheck {
    private static int failures;

    private BusinessRulesCheck() {}

    private record Session(DataSource dataSource, PatientRepository patients, ScheduleRepository schedules,
                           MedicalServiceRepository services, ReferralRepository referrals,
                           AppointmentRepository appointmentRepository, ResourceRepository resources,
                           AppointmentService appointments, HealthcareProfessionalSchedule availability,
                           AppointmentController controller, ReferralService referralService) {
        static Session open(Path database, Clock clock) {
            var dataSource = new DataSource(database, Path.of("db", "schema.sql"));
            var patients = new PatientRepository(dataSource);
            var schedules = new ScheduleRepository(dataSource);
            var services = new MedicalServiceRepository(dataSource);
            var referrals = new ReferralRepository(dataSource, patients, schedules);
            var resources = new ResourceRepository(dataSource);
            var appointmentRepository = new AppointmentRepository(dataSource, patients, schedules, services, referrals);
            var appointments = new AppointmentService(clock, appointmentRepository, services,
                    new ResourceService(clock, resources));
            var availability = new HealthcareProfessionalSchedule(clock, appointments, schedules);
            return new Session(dataSource, patients, schedules, services, referrals, appointmentRepository,
                    resources, appointments, availability,
                    new AppointmentController(patients, availability, appointments, referrals),
                    new ReferralService(referrals, availability));
        }
    }

    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("soen342-rules-check-");
        Path database = directory.resolve("clinic.db");
        try {
            run(database);
        } catch (Exception | Error e) {
            e.printStackTrace(System.out);
            failures++;
        } finally {
            try (var files = Files.list(directory)) {
                for (Path file : files.toList()) {
                    Files.deleteIfExists(file);
                }
            }
            Files.deleteIfExists(directory);
        }
        System.out.println(failures == 0 ? "ALL CHECKS PASSED" : failures + " CHECK(S) FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static LocalDateTime at(String day, String time) {
        return LocalDateTime.parse(day + "T" + time + ":00");
    }

    private static HealthcareProfessional professional(Session s, String lastName) {
        return s.availability.healthcareProfessionals().stream()
                .filter(p -> p.lastName().equals(lastName)).findFirst().orElseThrow();
    }

    private static Appointment candidate(int id, HealthcareProfessional professional, LocalDateTime start,
                                         LocalDateTime end, String status, Patient patient, ClinicLocation location,
                                         MedicalService service) {
        return new Appointment(id, start, end, status, patient, professional, location, service,
                new AppointmentRequest(id, start, "Approved", patient), null);
    }

    private static void run(Path database) throws IOException, SQLException {
        Clock clock = Clock.fixed(Instant.parse("2026-11-01T14:00:00Z"), ZoneId.of("America/Toronto"));
        Session first = Session.open(database, clock);
        first.availability.loadClinicLocations(Path.of("data", "clinic_locations.csv"));
        first.patients.loadPatients(Path.of("data", "patients.csv"));
        first.appointments.loadMedicalServices(Path.of("data", "medical_services.csv"));
        first.availability.importAvailability(Path.of("data", "demo", "professional_availability.csv"), 1);

        Patient emily = first.patients.patients().get(0);
        Patient oliver = first.patients.patients().get(1);
        HealthcareProfessional grace = professional(first, "Miller");
        HealthcareProfessional james = professional(first, "Carter");
        ClinicLocation clinic = first.availability.clinicLocations().get(0);
        MedicalService general = first.services.findById(1);
        Specialty cardiology = first.availability.specialties().get(0);

        // Rule 1
        expectError("rule 1: start == end rejected", "appointment start time must be earlier than its end time",
                () -> candidate(1, grace, at("2026-12-01", "09:00"), at("2026-12-01", "09:00"), "Confirmed",
                        emily, clinic, general));
        expectError("rule 1: start > end rejected", "appointment start time must be earlier than its end time",
                () -> candidate(1, grace, at("2026-12-01", "10:00"), at("2026-12-01", "09:00"), "Confirmed",
                        emily, clinic, general));
        check("rule 1: start < end accepted", candidate(1, grace, at("2026-12-01", "09:00"),
                at("2026-12-01", "09:30"), "Confirmed", emily, clinic, general) != null);
        check("rule 1: DB CHECK rejects start >= end", sqlRejected(first, """
                INSERT INTO appointment_request (request_id, patient_id, requested_at, status)
                    VALUES (900, 1, '2026-11-01T09:00:00', 'Approved');
                INSERT INTO appointment (appointment_id, request_id, patient_id, professional_id, service_id,
                    start_time, end_time, status)
                    VALUES (900, 900, 1, 1, 1, '2026-12-01T09:00:00', '2026-12-01T09:00:00', 'Confirmed')"""));

        // Rule 2
        expectError("rule 2: referral without referring professional rejected (domain)",
                "a referring professional is required",
                () -> new Referral(1, emily, null, cardiology, null, "reason", "High", "Created", null));
        check("rule 2: DB rejects NULL referring_professional_id", sqlRejected(first, """
                INSERT INTO referral (referral_id, patient_id, referring_professional_id, requested_specialty_id,
                    clinical_reason, priority, status) VALUES (900, 1, NULL, 1, 'r', 'High', 'Created')"""));

        // Rule 3
        check("rule 3: only specialty accepted", new Referral(1, emily, grace, cardiology, null, "r", "High",
                "Created", null) != null);
        check("rule 3: only professional accepted", new Referral(1, emily, grace, null, james, "r", "High",
                "Created", null) != null);
        expectError("rule 3: neither rejected (domain)", "a requested specialty or professional is required",
                () -> new Referral(1, emily, grace, null, null, "r", "High", "Created", null));
        expectError("rule 3: neither rejected (ReferralService)", "a requested specialty or professional is required",
                () -> first.referralService.createReferral(emily, grace, null, null, "reason", "High", null));
        check("rule 3: DB CHECK rejects neither", sqlRejected(first, """
                INSERT INTO referral (referral_id, patient_id, referring_professional_id, clinical_reason,
                    priority, status) VALUES (901, 1, 1, 'r', 'High', 'Created')"""));

        // ReferralService
        expectError("referral: missing reason", "required referral information missing",
                () -> first.referralService.createReferral(emily, grace, cardiology.specialtyId(), null, " ", "High", null));
        expectError("referral: missing priority", "required referral information missing",
                () -> first.referralService.createReferral(emily, grace, cardiology.specialtyId(), null, "reason", null, null));
        expectError("referral: unknown specialty", "specialty not found",
                () -> first.referralService.createReferral(emily, grace, 9999, null, "reason", "High", null));
        expectError("referral: unknown requested professional", "requested professional not found",
                () -> first.referralService.createReferral(emily, grace, null, 9999, "reason", "High", null));
        var controller = new ReferralController(first.patients, first.referralService);
        expectError("referral: controller requires a selected patient", "Select a patient before creating a referral",
                () -> controller.createReferral("reason", "High", 1, null, null, grace));
        var boundary = new ReferralInterface(controller);
        boundary.identifyProfessional(grace);
        check("referral: searchPatient finds by insurance number",
                boundary.searchPatient(emily.insuranceNumber()).contains(emily));
        check("referral: selectPatient", boundary.selectPatient(emily.patientId()).equals(emily));
        Referral created = boundary.createReferral("Chest pain", "High", cardiology.specialtyId(), null, "  Cardiac ");
        check("referral: created with status Created, id 1, trimmed type, referring professional",
                created.referralId() == 1 && created.status().equals("Created")
                        && "Cardiac".equals(created.referralType()) && created.referringProfessional().equals(grace));
        Referral blankType = first.referralService.createReferral(emily, grace, null, james.professionalId(),
                "Follow up", "Low", "  ");
        check("referral: blank referralType stored as null, id = max + 1",
                blankType.referralType() == null && blankType.referralId() == 2);
        Session second = Session.open(database, clock);
        check("referral: read back in a new session (incl. referralType)",
                created.equals(second.referrals.findById(1)) && blankType.equals(second.referrals.findById(2))
                        && second.referrals.findAll().size() == 2);

        // Rules 4 and 5
        var wide = new Schedule(200, grace.professionalId(), clinic, at("2026-12-01", "09:00"), at("2026-12-01", "12:00"));
        var early = new Schedule(201, grace.professionalId(), clinic, at("2026-12-01", "09:00"), at("2026-12-01", "09:30"));
        var late = new Schedule(202, grace.professionalId(), clinic, at("2026-12-01", "09:30"), at("2026-12-01", "10:00"));
        var jamesSchedule = new Schedule(203, james.professionalId(), clinic, at("2026-12-01", "09:00"), at("2026-12-01", "09:30"));
        second.schedules.saveSchedules(List.of(wide, early, late, jamesSchedule));
        var service = second.appointments;
        check("rule 4: appointment inside schedule accepted", noError(() -> service.validateAppointment(
                candidate(300, grace, at("2026-12-01", "10:00"), at("2026-12-01", "10:30"), "Confirmed",
                        emily, clinic, general), wide)));
        expectError("rule 4: appointment starting before schedule rejected",
                "appointment is outside the professional's availability",
                () -> service.validateAppointment(candidate(300, grace, at("2026-12-01", "08:30"),
                        at("2026-12-01", "09:30"), "Confirmed", emily, clinic, general), wide));
        expectError("rule 4: appointment ending after schedule rejected",
                "appointment is outside the professional's availability",
                () -> service.validateAppointment(candidate(300, grace, at("2026-12-01", "11:30"),
                        at("2026-12-01", "12:30"), "Confirmed", emily, clinic, general), wide));
        expectError("rule 4: another professional's schedule rejected",
                "appointment is outside the professional's availability",
                () -> service.validateAppointment(candidate(300, grace, at("2026-12-01", "09:00"),
                        at("2026-12-01", "09:30"), "Confirmed", emily, clinic, general), jamesSchedule));

        Appointment firstSlot = service.createAppointment(emily, early, grace, 1);
        Appointment secondSlot = service.createAppointment(oliver, late, grace, 1);
        check("rule 5: back-to-back 9:00-9:30 then 9:30-10:00 accepted",
                firstSlot.appointmentId() == 1 && secondSlot.appointmentId() == 2);
        expectError("rule 5: overlapping 9:15-9:45 same professional rejected",
                "the professional is already booked at that time",
                () -> service.validateAppointment(candidate(300, grace, at("2026-12-01", "09:15"),
                        at("2026-12-01", "09:45"), "Confirmed", emily, clinic, general), wide));
        check("rule 5: different professional at the same time accepted",
                service.createAppointment(emily, jamesSchedule, james, 1).professional().equals(james));
        check("rule 5: booked schedule is not available again", !service.isAvailable(early));
        expectError("rule 5: re-booking a taken schedule rejected", "date not available",
                () -> service.createAppointment(oliver, early, grace, 1));
        var cancelledDay = new Schedule(204, grace.professionalId(), clinic, at("2026-12-02", "09:00"), at("2026-12-02", "10:00"));
        second.schedules.saveSchedules(List.of(cancelledDay));
        second.appointmentRepository.save(candidate(500, grace, at("2026-12-02", "09:00"),
                at("2026-12-02", "09:30"), "Cancelled", emily, clinic, general));
        var third = Session.open(database, clock);
        check("rule 5: cancelled appointment does not block (validate and isAvailable)",
                noError(() -> third.appointments.validateAppointment(candidate(501, grace, at("2026-12-02", "09:00"),
                        at("2026-12-02", "09:30"), "Confirmed", emily, clinic, general), cancelledDay))
                        && third.appointments.isAvailable(cancelledDay));

        // Rule 6
        third.resources.saveResource(new Resource(1, "Room A", "Room", "Available"));
        third.services.saveAll(List.of(new MedicalService(2, "Ultrasound", "needs room", false),
                new MedicalService(3, "Minor surgery", "needs room", false)));
        third.resources.saveRequirement(2, 1, 1);
        third.resources.saveRequirement(3, 1, 1);
        var fourth = Session.open(database, clock);
        var graceSlot = new Schedule(210, grace.professionalId(), clinic, at("2026-12-03", "10:00"), at("2026-12-03", "10:30"));
        var jamesOverlap = new Schedule(211, james.professionalId(), clinic, at("2026-12-03", "10:15"), at("2026-12-03", "10:45"));
        var jamesAfter = new Schedule(212, james.professionalId(), clinic, at("2026-12-03", "10:30"), at("2026-12-03", "11:00"));
        fourth.schedules.saveSchedules(List.of(graceSlot, jamesOverlap, jamesAfter));
        Appointment room1 = fourth.appointments.createAppointment(emily, graceSlot, grace, 2);
        check("rule 6: first booking using the room accepted and allocated",
                allocationCount(fourth, room1.appointmentId()) == 1);
        expectError("rule 6: overlapping booking of the same room by another professional rejected",
                "required resource unavailable",
                () -> fourth.appointments.createAppointment(oliver, jamesOverlap, james, 3));
        check("rule 6: rejected booking left no appointment or allocation behind",
                fourth.appointmentRepository.findAll().stream().noneMatch(a -> a.startTime().equals(jamesOverlap.startTime())
                        && a.professional().equals(james)) && allocationCount(fourth, -1) == 1);
        Appointment room2 = fourth.appointments.createAppointment(oliver, jamesAfter, james, 3);
        check("rule 6: back-to-back use of the room accepted",
                room2.medicalService().serviceId() == 3 && allocationCount(fourth, room2.appointmentId()) == 1);
        check("rule 6: allocation rows persisted (2 total)", allocationCount(fourth, -1) == 2);

        // Appointment <-> referral
        var referralSlot = new Schedule(220, grace.professionalId(), clinic, at("2026-12-04", "09:00"), at("2026-12-04", "09:30"));
        var otherSlot = new Schedule(221, grace.professionalId(), clinic, at("2026-12-04", "09:30"), at("2026-12-04", "10:00"));
        fourth.schedules.saveSchedules(List.of(referralSlot, otherSlot));
        var fifth = Session.open(database, clock);
        Appointment withReferral = fifth.controller.requestAppointment(emily.patientId(), 220, 1, 1);
        check("appointment keeps its referral", created.equals(withReferral.referral()));
        check("appointment stores referral_id", singleInt(fifth, "SELECT referral_id FROM appointment WHERE appointment_id = "
                + withReferral.appointmentId()) == 1);
        var sixth = Session.open(database, clock);
        check("appointment read back with its referral in a new session",
                withReferral.equals(sixth.appointmentRepository.findById(withReferral.appointmentId())));
        expectError("referral of another patient rejected", "referral does not belong to this patient",
                () -> sixth.controller.requestAppointment(oliver.patientId(), 221, 1, 1));
        Appointment without = sixth.controller.requestAppointment(oliver.patientId(), 221, 1);
        check("appointment without referral keeps working (referral null)", without.referral() == null
                && sixth.appointmentRepository.findById(without.appointmentId()).referral() == null);
    }

    private static int allocationCount(Session s, int appointmentId) {
        return singleInt(s, "SELECT COUNT(*) FROM resource_allocation"
                + (appointmentId < 0 ? "" : " WHERE appointment_id = " + appointmentId));
    }

    private static int singleInt(Session s, String sql) {
        try (var connection = s.dataSource.getConnection();
             var statement = connection.createStatement();
             var rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getInt(1);
        } catch (SQLException e) {
            throw DataSource.failure(e);
        }
    }

    /** Runs the statements (separated by ';') in order; true when the last one is rejected by the database. */
    private static boolean sqlRejected(Session s, String script) {
        var statements = script.split(";");
        try (var connection = s.dataSource.getConnection(); var statement = connection.createStatement()) {
            for (int i = 0; i < statements.length - 1; i++) {
                statement.execute(statements[i]);
            }
            statement.execute(statements[statements.length - 1]);
            return false;
        } catch (SQLException expected) {
            return true;
        }
    }

    private static boolean noError(Runnable action) {
        try {
            action.run();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void expectError(String name, String message, Runnable action) {
        try {
            action.run();
            check(name + " (no error thrown)", false);
        } catch (IllegalArgumentException e) {
            check(name + " [" + e.getMessage() + "]", message.equals(e.getMessage()));
        }
    }

    private static void check(String name, boolean condition) {
        System.out.println((condition ? "PASS: " : "FAIL: ") + name);
        if (!condition) {
            failures++;
        }
    }
}
