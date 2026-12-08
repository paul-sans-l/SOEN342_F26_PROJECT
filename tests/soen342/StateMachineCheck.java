package soen342;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Walks every state and transition of docs/State_Machine/State_Machines.md against the real code:
 * the console session state machine (Main) and the appointment state machine (services and SQLite).
 * Each rejected event must leave the state unchanged.
 */
public final class StateMachineCheck {
    private static int failures;

    private StateMachineCheck() {}

    private record Session(PatientRepository patients, AppointmentService appointments,
                           HealthcareProfessionalSchedule availability, ScheduleRepository schedules,
                           AppointmentController controller, ConsultationService consultations) {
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
            return new Session(patients, appointments, availability, schedules,
                    new AppointmentController(patients, availability, appointments, referrals),
                    new ConsultationService(new ConsultationRepository(dataSource), appointments, clock));
        }
    }

    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("soen342-state-machine-check-");
        try {
            consoleSession(directory.resolve("console.db"));
            appointmentLifecycle(directory.resolve("clinic.db"), directory);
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

    // ---------------------------------------------------------------- console session state machine

    private static String console(Path database, Clock clock, String input) throws Exception {
        var bytes = new ByteArrayOutputStream();
        var output = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        new Main(new BufferedReader(new StringReader(input)), output, clock,
                new DataSource(database, Path.of("db", "schema.sql")),
                Path.of("data", "professional_availability.csv")).run();
        return bytes.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static void consoleSession(Path database) throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-11-01T14:00:00Z"), ZoneId.of("America/Toronto"));

        String empty = console(database, clock, "4\n2\n3\n42\n0\n");
        check("session: empty database starts in No data loaded (no 'Loaded from database')",
                empty.contains("Appointment Tracking System | Final Version")
                        && !empty.contains("Loaded from database"));
        check("session: No data loaded rejects options 4-11 -> \"Import availability with option 1 first\"",
                empty.contains("Error: Import availability with option 1 first"));
        check("session: No data loaded, options 2 and 3 only ask for option 1",
                empty.contains("Choose option 1 to load clinic locations")
                        && empty.contains("Choose option 1 to load patients"));
        check("session: an unknown choice keeps the state -> \"Choose a number from 0 to 11.\"",
                empty.contains("Choose a number from 0 to 11."));

        String imported = console(database, clock, "1\n\n\n\n2\n0\n");
        check("session: option 1 import moves No data loaded -> Ready",
                imported.contains("Availability schedules imported: 8")
                        && imported.contains("Clinic locations:\n1 | Demo Clinic"));

        String restarted = console(database, clock, "2\n");
        check("session: a database with data starts directly in Ready ('Loaded from database')",
                restarted.contains("Loaded from database: 4 patients, 8 schedules, 0 appointments.")
                        && restarted.contains("Clinic locations:\n1 | Demo Clinic"));
        check("session: end of input exits like choice 0 (run returns normally)", restarted.endsWith("Choice: "));
    }

    // ---------------------------------------------------------------- appointment state machine

    private static void appointmentLifecycle(Path database, Path directory) throws Exception {
        // 09:00 on 2026-11-01 in Toronto.
        Clock clock = Clock.fixed(Instant.parse("2026-11-01T14:00:00Z"), ZoneId.of("America/Toronto"));
        Session s = Session.open(database, clock);
        s.availability.loadClinicLocations(Path.of("data", "clinic_locations.csv"));
        s.patients.loadPatients(Path.of("data", "demo", "patients.csv"));
        s.appointments.loadMedicalServices(Path.of("data", "medical_services.csv"));
        Path csv = directory.resolve("availability.csv");
        Files.writeString(csv, String.join("\n",
                "First Name,Last Name,Title,Specialty,Date,Start,End",
                "Grace,Miller,Dr.,Family Medicine,2026-11-01,08:00,08:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-01,15:00,15:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-01,16:00,16:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-09,09:00,09:30",
                "James,Carter,Dr.,Cardiology,2026-11-12,10:00,10:30", ""));
        s.availability.importAvailability(csv, 1);
        int grace = 1;
        int james = 2;
        int patient = s.patients.patients().get(0).patientId();
        int past = scheduleAt(s, "2026-11-01T08:00");
        int today = scheduleAt(s, "2026-11-01T15:00");
        int todayLater = scheduleAt(s, "2026-11-01T16:00");
        int nextWeek = scheduleAt(s, "2026-11-09T09:00");

        // T1: initial -> Confirmed (bookAppointment), and its rejected guards.
        expectError("T1 guard: a schedule that already started is refused", "date not available",
                () -> s.controller.requestAppointment(patient, past, 1));
        check("T1 guard: the refused booking created no appointment", s.appointments.allAppointments().isEmpty());
        Appointment a = s.controller.requestAppointment(patient, today, 1);
        check("T1: bookAppointment creates the appointment in Confirmed, request Approved",
                a.status().equals("Confirmed") && a.request().status().equals("Approved"));
        expectError("T1 guard: the same schedule cannot be booked twice", "date not available",
                () -> s.controller.requestAppointment(patient, today, 1));
        Appointment future = s.controller.requestAppointment(patient, nextWeek, 1);

        // Events rejected in Confirmed.
        expectError("Confirmed: registerArrival on another day is refused", "no appointment scheduled today",
                () -> s.appointments.registerArrival(future.appointmentId()));
        expectError("Confirmed: startConsultation before arrival is refused",
                "patient has not arrived for this appointment",
                () -> s.consultations.startConsultation(a.appointmentId(), grace));
        check("Confirmed: rejected events leave the status Confirmed", status(s, a) .equals("Confirmed")
                && status(s, future).equals("Confirmed"));

        // T2: Confirmed -> Arrived (Waiting for consultation).
        check("T2: registerArrival on the appointment's day moves Confirmed -> Arrived",
                s.controller.registerArrival(a.appointmentId()).status().equals("Arrived"));

        // Events rejected in Arrived / Waiting for consultation.
        expectError("Arrived/Waiting: registerArrival again is refused", "arrival already registered",
                () -> s.appointments.registerArrival(a.appointmentId()));
        expectError("Arrived/Waiting: recordClinicalInformation before start is refused",
                "no consultation in progress", () -> s.consultations.recordClinicalInformation("o", "d", "t", "f"));
        expectError("Arrived/Waiting: endConsultation before start is refused", "no consultation in progress",
                () -> s.consultations.endConsultation("n"));
        expectError("Arrived/Waiting: another professional cannot start the consultation",
                "appointment does not belong to this professional",
                () -> s.consultations.startConsultation(a.appointmentId(), james));

        // T3: Waiting -> Consultation in progress (status stays Arrived).
        s.consultations.startConsultation(a.appointmentId(), grace);
        check("T3: startConsultation keeps the stored status Arrived", status(s, a).equals("Arrived"));
        expectError("Arrived/In progress: endConsultation before the clinical record is refused",
                "record the clinical information before ending the consultation",
                () -> s.consultations.endConsultation("too early"));
        expectError("Arrived/In progress: a second consultation for the appointment is refused",
                "a consultation already exists for this appointment",
                () -> s.consultations.startConsultation(a.appointmentId(), grace));

        // T4: Consultation in progress -> Clinical information recorded (status stays Arrived).
        s.consultations.recordClinicalInformation("Observations", "Diagnosis", "Treatment", "Follow-up");
        check("T4: recordClinicalInformation keeps the stored status Arrived", status(s, a).equals("Arrived"));
        expectError("Arrived/Recorded: a second clinical record is refused",
                "clinical information is already recorded for this consultation",
                () -> s.consultations.recordClinicalInformation("x", "y", "z", "w"));

        // T5: Clinical information recorded -> Completed.
        Consultation done = s.consultations.endConsultation("Additional notes");
        check("T5: endConsultation moves Arrived -> Completed",
                done.appointment().status().equals("Completed") && status(s, a).equals("Completed"));

        // Completed is final: every event is refused.
        expectError("Completed: registerArrival is refused", "appointment cannot be marked as arrived",
                () -> s.appointments.registerArrival(a.appointmentId()));
        expectError("Completed: startConsultation is refused", "patient has not arrived for this appointment",
                () -> s.consultations.startConsultation(a.appointmentId(), grace));
        check("Completed: the status stays Completed", status(s, a).equals("Completed"));

        // T6: Confirmed -> Cancelled (updateStatus), and Cancelled frees the slot.
        Appointment c = s.controller.requestAppointment(patient, todayLater, 1);
        check("T6: updateStatus(\"Cancelled\") moves Confirmed -> Cancelled",
                s.appointments.updateStatus(c.appointmentId(), "Cancelled").status().equals("Cancelled"));
        expectError("Cancelled: registerArrival is refused", "appointment is cancelled",
                () -> s.appointments.registerArrival(c.appointmentId()));
        expectError("Cancelled: startConsultation is refused", "patient has not arrived for this appointment",
                () -> s.consultations.startConsultation(c.appointmentId(), grace));
        check("Cancelled: the status stays Cancelled", status(s, c).equals("Cancelled"));
        check("Cancelled: the schedule is available again (exit action frees the slot)",
                s.availability.searchAvailabilityForProfessional(grace, LocalDate.of(2026, 11, 1),
                        LocalDate.of(2026, 11, 1)).stream().anyMatch(x -> x.scheduleId() == todayLater));
        check("Cancelled: the freed schedule can be booked again as a new Confirmed appointment",
                s.controller.requestAppointment(patient, todayLater, 1).status().equals("Confirmed"));

        // Every state is stored: a new session reads the same statuses back from SQLite.
        Session t = Session.open(database, clock);
        check("persisted: Completed, Confirmed and Cancelled read back in a new session",
                status(t, a).equals("Completed") && status(t, future).equals("Confirmed")
                        && status(t, c).equals("Cancelled"));
    }

    private static int scheduleAt(Session s, String start) {
        return s.schedules.findAllSchedules().stream().filter(x -> x.startTime().toString().equals(start))
                .findFirst().orElseThrow().scheduleId();
    }

    private static String status(Session s, Appointment appointment) {
        return s.appointments.findAppointment(appointment.appointmentId()).status();
    }

    private static void check(String name, boolean condition) {
        System.out.println((condition ? "PASS: " : "FAIL: ") + name);
        if (!condition) {
            failures++;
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
}
