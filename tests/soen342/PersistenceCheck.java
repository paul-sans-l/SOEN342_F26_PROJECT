package soen342;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Checks that data written in one session is read back unchanged by a second, independent session. */
public final class PersistenceCheck {
    private static int failures;

    private PersistenceCheck() {}

    private record Session(DataSource dataSource, PatientRepository patients, ScheduleRepository schedules,
                           MedicalServiceRepository services, AppointmentRepository appointmentRepository,
                           AppointmentService appointments, HealthcareProfessionalSchedule availability,
                           AppointmentController controller) {
        static Session open(Path database, Clock clock) {
            var dataSource = new DataSource(database, Path.of("db", "schema.sql"));
            var patients = new PatientRepository(dataSource);
            var schedules = new ScheduleRepository(dataSource);
            var services = new MedicalServiceRepository(dataSource);
            var referrals = new ReferralRepository(dataSource, patients, schedules);
            var appointmentRepository = new AppointmentRepository(dataSource, patients, schedules, services, referrals);
            var resourceService = new ResourceService(clock, new ResourceRepository(dataSource));
            var appointments = new AppointmentService(clock, appointmentRepository, services, resourceService);
            var availability = new HealthcareProfessionalSchedule(clock, appointments, schedules);
            return new Session(dataSource, patients, schedules, services, appointmentRepository, appointments,
                    availability, new AppointmentController(patients, availability, appointments, referrals));
        }
    }

    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("soen342-persistence-check-");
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

    private static void run(Path database) throws IOException, SQLException {
        Clock clock = Clock.fixed(Instant.parse("2026-11-01T14:00:00Z"), ZoneId.of("America/Toronto"));

        Session first = Session.open(database, clock);
        first.availability.loadClinicLocations(Path.of("data", "clinic_locations.csv"));
        first.patients.loadPatients(Path.of("data", "patients.csv"));
        first.appointments.loadMedicalServices(Path.of("data", "medical_services.csv"));
        first.availability.importAvailability(Path.of("data", "demo", "professional_availability.csv"), 1);
        Schedule target = first.availability.searchAvailability(1, LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 16)).get(0);
        int patientId = first.patients.patients().get(0).patientId();
        Appointment booked = first.controller.requestAppointment(patientId, target.scheduleId(), 1);

        Session second = Session.open(database, clock);
        check("patients read back", first.patients.patients().equals(second.patients.patients())
                && !second.patients.patients().isEmpty());
        check("patient found by insurance number",
                second.patients.searchPatient(first.patients.patients().get(0).insuranceNumber())
                        .contains(first.patients.patients().get(0)));
        check("locations read back", first.availability.clinicLocations().equals(second.availability.clinicLocations())
                && !second.availability.clinicLocations().isEmpty());
        check("specialties read back", first.availability.specialties().equals(second.availability.specialties())
                && !second.availability.specialties().isEmpty());
        check("professionals with specialties and locations read back",
                first.availability.healthcareProfessionals().equals(second.availability.healthcareProfessionals())
                        && second.availability.healthcareProfessionals().stream()
                                .allMatch(p -> !p.specialties().isEmpty() && !p.locations().isEmpty()));
        check("schedules read back", second.schedules.findAllSchedules().size() == 10
                && first.schedules.findAllSchedules().equals(second.schedules.findAllSchedules()));
        check("medical services read back", first.services.findAll().equals(second.services.findAll())
                && second.services.findById(1) != null);

        Appointment loaded = second.appointmentRepository.findById(booked.appointmentId());
        check("appointment read back equal (patient, professional, location, service, request)",
                booked.equals(loaded));
        check("appointment found by patient", second.appointmentRepository.findByPatient(patientId)
                .equals(List.of(booked)));
        check("appointment visible to the second session's service",
                second.appointments.appointmentsForPatient(patientId).equals(List.of(booked)));
        check("booked schedule is no longer available", !second.appointments.isAvailable(target)
                && second.availability.searchAvailabilityForProfessional(target.professionalId(),
                        target.startTime().toLocalDate(), target.startTime().toLocalDate()).stream()
                        .noneMatch(s -> s.scheduleId() == target.scheduleId()));

        Appointment next = second.controller.requestAppointment(patientId,
                second.availability.searchAvailability(1, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 16))
                        .get(0).scheduleId(), 1);
        check("next appointment id continues after the stored one",
                next.appointmentId() == booked.appointmentId() + 1);

        boolean rejected = false;
        try (var connection = second.dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     INSERT INTO appointment (appointment_id, request_id, patient_id, professional_id,
                         service_id, start_time, end_time, status) VALUES (999, ?, ?, ?, 1, ?, ?, 'Confirmed')""")) {
            statement.setInt(1, booked.request().requestId());
            statement.setInt(2, patientId);
            statement.setInt(3, booked.professional().professionalId());
            statement.setString(4, "2026-12-01T10:00:00");
            statement.setString(5, "2026-12-01T09:00:00");
            statement.executeUpdate();
        } catch (SQLException expected) {
            rejected = true;
        }
        check("start < end CHECK rejects a bad appointment row", rejected);

        var ids = new ArrayList<Integer>();
        second.appointmentRepository.findAll().forEach(a -> ids.add(a.appointmentId()));
        check("only valid appointments stored", ids.equals(List.of(booked.appointmentId(), next.appointmentId())));
    }

    private static void check(String name, boolean condition) {
        System.out.println((condition ? "PASS: " : "FAIL: ") + name);
        if (!condition) {
            failures++;
        }
    }
}
