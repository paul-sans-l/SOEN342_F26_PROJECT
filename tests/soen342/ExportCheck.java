package soen342;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.model.Component;
import net.fortuna.ical4j.model.component.VEvent;

/** Checks the iCalendar export: selection, filtering, confidentiality, validity, gateway isolation. */
public final class ExportCheck {
    private static int failures;

    private ExportCheck() {}

    private static final String DIAGNOSIS = "Hypertension stage two";
    private static final String NOTES = "Prefers morning visits ZZNOTE";
    private static final String REASON = "Chest pain follow-up ZZREASON";
    private static final String TYPE = "Cardiology consult";

    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("soen342-export-check-");
        try {
            run(directory);
        } catch (Exception | Error e) {
            e.printStackTrace(System.out);
            failures++;
        } finally {
            try (Stream<Path> files = Files.walk(directory)) {
                for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(file);
                }
            }
        }
        System.out.println(failures == 0 ? "ALL CHECKS PASSED" : failures + " CHECK(S) FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void run(Path directory) throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-11-01T14:00:00Z"), ZoneId.of("America/Toronto"));
        var dataSource = new DataSource(directory.resolve("clinic.db"), Path.of("db", "schema.sql"));
        var patients = new PatientRepository(dataSource);
        var schedules = new ScheduleRepository(dataSource);
        var services = new MedicalServiceRepository(dataSource);
        var referrals = new ReferralRepository(dataSource, patients, schedules);
        var appointmentRepository = new AppointmentRepository(dataSource, patients, schedules, services, referrals);
        var appointments = new AppointmentService(clock, appointmentRepository, services,
                new ResourceService(clock, new ResourceRepository(dataSource)));
        var availability = new HealthcareProfessionalSchedule(clock, appointments, schedules);
        var controller = new AppointmentController(patients, availability, appointments, referrals);

        availability.loadClinicLocations(Path.of("data", "clinic_locations.csv"));
        patients.loadPatients(Path.of("data", "demo", "patients.csv"));
        appointments.loadMedicalServices(Path.of("data", "medical_services.csv"));
        Path csv = directory.resolve("availability.csv");
        Files.writeString(csv, String.join("\n",
                "First Name,Last Name,Title,Specialty,Date,Start,End",
                "Grace,Miller,Dr.,Family Medicine,2026-11-01,15:00,15:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-09,09:00,09:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-09,10:00,10:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-16,09:00,09:30",
                "Grace,Miller,Dr.,Family Medicine,2026-11-20,09:00,09:30",
                "James,Carter,Dr.,Cardiology,2026-11-12,10:00,10:30", ""));
        availability.importAvailability(csv, 1);

        Patient a = patients.patients().get(0);
        Patient b = patients.patients().get(1);
        int grace = availability.healthcareProfessionals().get(0).professionalId();
        int james = availability.healthcareProfessionals().get(1).professionalId();
        var referral = new ReferralService(referrals, availability).createReferral(a,
                availability.findProfessional(james), null, grace, REASON, "High", TYPE);

        Appointment today = book(controller, availability, a, grace, "2026-11-01T15:00:00", null);
        book(controller, availability, a, grace, "2026-11-09T09:00:00", null);
        book(controller, availability, b, grace, "2026-11-09T10:00:00", null);
        Appointment cancelled = book(controller, availability, a, grace, "2026-11-16T09:00:00", null);
        book(controller, availability, a, grace, "2026-11-20T09:00:00", referral.referralId());
        book(controller, availability, b, james, "2026-11-12T10:00:00", null);
        appointments.updateStatus(cancelled.appointmentId(), "Cancelled");

        // A completed consultation whose clinical record holds confidential text.
        appointments.registerArrival(today.appointmentId());
        var consultations = new ConsultationService(new ConsultationRepository(dataSource), appointments, clock);
        consultations.startConsultation(today.appointmentId(), grace);
        consultations.recordClinicalInformation("Elevated blood pressure", DIAGNOSIS, "Reduce salt", "Return in a month");
        consultations.endConsultation(NOTES);

        var gateway = new ICalendar4jGateway();
        var controllerUnderTest = new AppointmentExportController(
                new AppointmentExportService(appointmentRepository, gateway), patients, availability, referrals, clock);
        var ui = new AppointmentExportInterface(controllerUnderTest);

        // By professional.
        CalendarFile byProfessional = ui.selectProfessional(grace, null);
        check("professional: 4 non-cancelled appointments from the clock date (default start)",
                countEvents(byProfessional) == 4);
        check("professional: cancelled appointment (2026-11-16) excluded",
                !byProfessional.content().contains("20261116T"));
        check("professional: other professional's appointment excluded",
                !byProfessional.content().contains("20261112T"));
        check("professional: today's appointment included (start >= clock date at 00:00)",
                byProfessional.content().contains("DTSTART:20261101T150000"));
        check("professional: events ordered by start time", startsInOrder(byProfessional));
        CalendarFile explicit = ui.selectProfessional(grace, LocalDate.of(2026, 11, 9));
        check("professional: explicit start 2026-11-09 excludes the earlier appointment",
                countEvents(explicit) == 3 && !explicit.content().contains("20261101T"));
        check("professional: explicit start 2026-11-10 leaves one appointment",
                countEvents(ui.selectProfessional(grace, LocalDate.of(2026, 11, 10))) == 1);

        // By patient and by referral type.
        CalendarFile byPatientA = ui.selectPatient(a.patientId(), null);
        check("patient A: 3 non-cancelled appointments", countEvents(byPatientA) == 3
                && !byPatientA.content().contains("20261116T") && !byPatientA.content().contains("20261112T"));
        CalendarFile byPatientB = ui.selectPatient(b.patientId(), null);
        check("patient B: 2 appointments (both professionals)", countEvents(byPatientB) == 2
                && byPatientB.content().contains("DTSTART:20261109T100000")
                && byPatientB.content().contains("DTSTART:20261112T100000"));
        CalendarFile byType = ui.selectReferralType(TYPE, null);
        check("referral type: exactly the linked appointment", countEvents(byType) == 1
                && byType.content().contains("DTSTART:20261120T090000"));

        // Valid iCalendar, required structure.
        for (var entry : List.of(byProfessional, explicit, byPatientA, byPatientB, byType)) {
            validateStructure(entry);
        }

        // Confidentiality, for every selection.
        List<String> secrets = new ArrayList<>(List.of(a.firstName(), a.lastName(), b.firstName(), b.lastName(),
                a.insuranceNumber(), b.insuranceNumber(), DIAGNOSIS, NOTES, REASON, "ZZNOTE", "ZZREASON"));
        for (var entry : List.of(byProfessional, explicit, byPatientA, byPatientB, byType)) {
            String text = entry.content();
            check("no confidential data in " + entry.fileName(),
                    secrets.stream().noneMatch(secret -> text.toLowerCase().contains(secret.toLowerCase())));
        }
        check("event summary is the medical service name only",
                byProfessional.content().contains("SUMMARY:General Consultation")
                        && !byProfessional.content().contains("LOCATION"));

        // Errors.
        expectError("unknown professional", "professional not found", () -> ui.selectProfessional(99, null));
        expectError("unknown patient", "patient not found", () -> ui.selectPatient(99, null));
        expectError("unknown referral type", "no referral of that type", () -> ui.selectReferralType("Nope", null));
        expectError("no matches from a late start date", "no appointments found from 2030-01-01",
                () -> ui.selectProfessional(grace, LocalDate.of(2030, 1, 1)));
        expectError("no matches for a professional after their last appointment",
                "no appointments found from 2026-12-01", () -> ui.selectProfessional(james, LocalDate.of(2026, 12, 1)));

        // Download.
        CalendarFile last = ui.selectPatient(a.patientId(), null);
        Path folder = directory.resolve("out").resolve("nested");
        Path written = ui.downloadCalendar(folder);
        check("download: file written with .ics extension", written.toString().endsWith(".ics")
                && written.getParent().equals(folder) && Files.isRegularFile(written));
        check("download: file content equals CalendarFile.content",
                Files.readString(written, StandardCharsets.UTF_8).equals(last.content()));
        check("file name ends .ics and content type is text/calendar",
                last.fileName().endsWith(".ics") && last.contentType().equals("text/calendar")
                        && byType.fileName().endsWith(".ics"));
        System.out.println("INFO: file names " + byProfessional.fileName() + ", " + byPatientA.fileName() + ", "
                + byType.fileName());

        // Gateway isolation.
        try (Stream<Path> sources = Files.list(Path.of("src", "soen342"))) {
            var importing = new ArrayList<String>();
            for (Path source : sources.filter(p -> p.toString().endsWith(".java")).toList()) {
                if (Files.readString(source).contains("net.fortuna")) {
                    importing.add(source.getFileName().toString());
                }
            }
            check("only ICalendar4jGateway references net.fortuna (found " + importing + ")",
                    importing.equals(List.of("ICalendar4jGateway.java")));
        }
        System.out.println("--- sample .ics (by referral type) ---\n" + byType.content());
    }

    private static Appointment book(AppointmentController controller, HealthcareProfessionalSchedule availability,
                                    Patient patient, int professionalId, String start, Integer referralId) {
        var schedule = availability.searchAvailabilityForProfessional(professionalId,
                LocalDate.parse(start.substring(0, 10)), LocalDate.parse(start.substring(0, 10))).stream()
                .filter(s -> s.startTime().toString().startsWith(start.substring(0, 16))).findFirst().orElseThrow();
        return controller.requestAppointment(patient.patientId(), schedule.scheduleId(), 1, referralId);
    }

    private static int countEvents(CalendarFile file) {
        return file.content().split("BEGIN:VEVENT", -1).length - 1;
    }

    private static boolean startsInOrder(CalendarFile file) {
        var starts = file.content().lines().filter(l -> l.startsWith("DTSTART")).toList();
        return starts.equals(starts.stream().sorted().toList());
    }

    private static void validateStructure(CalendarFile file) throws Exception {
        String text = file.content();
        var calendar = new CalendarBuilder().build(new StringReader(text));
        List<VEvent> events = calendar.getComponents(Component.VEVENT);
        boolean complete = events.size() == countEvents(file)
                && events.stream().allMatch(e -> e.getDateTimeStart() != null && e.getDateTimeEnd() != null
                        && e.getSummary() != null && e.getUid().isPresent());
        check("valid iCalendar with VERSION 2.0, PRODID and complete events: " + file.fileName(),
                text.contains("VERSION:2.0") && text.contains("PRODID:") && text.contains("BEGIN:VCALENDAR")
                        && text.contains("CALSCALE:GREGORIAN") && complete && !events.isEmpty());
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
