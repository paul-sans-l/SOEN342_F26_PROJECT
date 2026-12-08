package soen342;

import java.io.StringReader;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.model.Component;
import net.fortuna.ical4j.model.component.VEvent;

/**
 * Requirement-by-requirement verification of the Iteration III guideline. Every check is tagged with a
 * requirement id; a traceability table is printed at the end. A requirement with no check counts as failed.
 */
public final class IterationIIIVerification {

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Exception;
    }

    @FunctionalInterface
    interface DirBody {
        void run(Path directory) throws Exception;
    }

    private static final Map<String, String> GUIDELINE = new LinkedHashMap<>();
    private static final Map<String, int[]> COUNTS = new LinkedHashMap<>();

    static {
        GUIDELINE.put("P1", "implement the persistency layer ... Use Sqlite for database engine");
        GUIDELINE.put("P2", "... Data Source Architectural Patterns");
        GUIDELINE.put("P3", "... Object-Relational Structural Patterns (Data Mapper)");
        GUIDELINE.put("P4", "implement the persistency layer (data survives across sessions)");
        GUIDELINE.put("P5", "persistency layer keeps the data consistent (keys, upserts, re-import)");
        GUIDELINE.put("O0", "Formal specifications: the six rules expressed in OCL");
        GUIDELINE.put("O1", "start time earlier than its end time");
        GUIDELINE.put("O2", "referral must identify a referring professional");
        GUIDELINE.put("O3", "referral identifies a requested specialty or professional");
        GUIDELINE.put("O4", "within the availability period of the professional's schedule");
        GUIDELINE.put("O5", "professional may not be double booked");
        GUIDELINE.put("O6", "No resources may be double booked");
        GUIDELINE.put("E1", "select either a professional, a patient, or a type of referral");
        GUIDELINE.put("E2", "selected from current date, unless a start date is specified");
        GUIDELINE.put("E3", "Cancelled appointments must be excluded");
        GUIDELINE.put("E4", "errors: unknown selection / no matching appointment");
        GUIDELINE.put("E5", "sensitive data ... and patient names must be excluded");
        GUIDELINE.put("E6", "The export format must be done in iCalendar (.ics) format");
        GUIDELINE.put("E7", "Gateway pattern: domain decoupled from the iCal library");
        GUIDELINE.put("X1", "payments, prescriptions and invoices are excluded");
        GUIDELINE.put("X2", "additional notes (free text) when closing and finalizing the appointment");
        GUIDELINE.put("D1", "deliverables exist: use cases, class diagram, data model, SSD, OCL, README");
        GUIDELINE.put("D2", "class diagram III shows gateway, export, data source, mapper, repositories");
        GUIDELINE.put("D3", "data model documents every table of the schema");
        GUIDELINE.put("D4", "README documents the launchers run.sh and run-poc.ps1");
        GUIDELINE.keySet().forEach(id -> COUNTS.put(id, new int[2]));
    }

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-01T14:00:00Z"), ZoneId.of("America/Toronto"));
    private static final Path SCHEMA = Path.of("db", "schema.sql");
    private static final Path SRC = Path.of("src", "soen342");
    private static final DateTimeFormatter ICS_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");

    private static int rawId = 900;

    private IterationIIIVerification() {}

    // ------------------------------------------------------------------ framework

    private static void check(String id, String description, ThrowingRunnable body) {
        int[] counts = COUNTS.get(id);
        if (counts == null) {
            throw new IllegalStateException("unknown requirement " + id);
        }
        counts[1]++;
        try {
            body.run();
            counts[0]++;
            System.out.println("PASS [" + id + "] " + description);
        } catch (Throwable t) {
            String reason = t.getMessage() == null ? t.getClass().getName() : t.getMessage();
            if (!(t instanceof AssertionError) && t.getMessage() != null) {
                reason = t.getClass().getSimpleName() + ": " + reason;
            }
            System.out.println("FAIL [" + id + "] " + description + " -> " + reason);
        }
    }

    private static void sectionAborted(String id, Throwable t) {
        COUNTS.get(id)[1]++;
        System.out.println("FAIL [" + id + "] section aborted -> " + t);
        t.printStackTrace(System.out);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void requireEquals(Object expected, Object actual, String what) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(what + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    /** The body must raise an IllegalArgumentException or IllegalStateException whose message contains the fragment. */
    private static void expectError(String fragment, ThrowingRunnable body) throws Exception {
        try {
            body.run();
        } catch (IllegalArgumentException | IllegalStateException e) {
            if (e.getMessage() == null || !e.getMessage().contains(fragment)) {
                throw new AssertionError("expected message containing \"" + fragment + "\" but was \""
                        + e.getMessage() + "\"");
            }
            return;
        }
        throw new AssertionError("no error thrown, expected \"" + fragment + "\"");
    }

    private static void expectMessage(String exact, ThrowingRunnable body) throws Exception {
        try {
            body.run();
        } catch (IllegalArgumentException | IllegalStateException e) {
            requireEquals(exact, e.getMessage(), "error message");
            return;
        }
        throw new AssertionError("no error thrown, expected \"" + exact + "\"");
    }

    private static void inTempDir(String sectionId, DirBody body) {
        Path directory = null;
        try {
            directory = Files.createTempDirectory("soen342-verify-");
            body.run(directory);
        } catch (Throwable t) {
            sectionAborted(sectionId, t);
        } finally {
            if (directory != null) {
                deleteTree(directory);
            }
        }
    }

    private static void deleteTree(Path directory) {
        try (Stream<Path> files = Files.walk(directory)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        } catch (java.io.IOException e) {
            System.out.println("WARN could not delete " + directory + ": " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ session / data helpers

    private record Env(Path db, DataSource dataSource, PatientRepository patients, ScheduleRepository schedules,
                       MedicalServiceRepository services, ReferralRepository referrals,
                       ResourceRepository resources, AppointmentRepository appointmentRepo,
                       AppointmentService appointments, HealthcareProfessionalSchedule availability,
                       AppointmentController controller, ReferralService referralService,
                       ConsultationRepository consultationRepo, ConsultationService consultations) {
        static Env open(Path db) {
            var dataSource = new DataSource(db, SCHEMA);
            var patients = new PatientRepository(dataSource);
            var schedules = new ScheduleRepository(dataSource);
            var services = new MedicalServiceRepository(dataSource);
            var referrals = new ReferralRepository(dataSource, patients, schedules);
            var resources = new ResourceRepository(dataSource);
            var appointmentRepo = new AppointmentRepository(dataSource, patients, schedules, services, referrals);
            var appointments = new AppointmentService(CLOCK, appointmentRepo, services,
                    new ResourceService(CLOCK, resources));
            var availability = new HealthcareProfessionalSchedule(CLOCK, appointments, schedules);
            var consultationRepo = new ConsultationRepository(dataSource);
            return new Env(db, dataSource, patients, schedules, services, referrals, resources, appointmentRepo,
                    appointments, availability,
                    new AppointmentController(patients, availability, appointments, referrals),
                    new ReferralService(referrals, availability), consultationRepo,
                    new ConsultationService(consultationRepo, appointments, CLOCK));
        }
    }

    private static void writeFile(Path file, String... lines) throws java.io.IOException {
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
    }

    /** One clinic, four patients, services 1 and 2, professionals Grace (1), James (2), Ada (3). */
    private static Env seeded(Path directory) throws Exception {
        Env e = Env.open(directory.resolve("clinic.db"));
        Path locations = directory.resolve("locations.csv");
        writeFile(locations, "Location ID,Name,Address", "1,Clinic A,1 Main Street");
        Path patients = directory.resolve("patients.csv");
        writeFile(patients, "Patient ID,First Name,Last Name,Date of Birth,Telephone,RAMQ No.",
                "1,Winnifred,Zeldaquist,1980-02-03,514-555-7771,ZZRAMQ0001",
                "2,Barnaby,Quillfeather,1975-07-19,514-555-7772,ZZRAMQ0002",
                "3,Ottoline,Prendergast,1990-11-30,514-555-7773,ZZRAMQ0003",
                "4,Cornelius,Fothergill,2001-05-05,514-555-7774,ZZRAMQ0004");
        Path services = directory.resolve("services.csv");
        writeFile(services, "Service ID,Name,Description,Requires Resources",
                "1,General Consultation,No resources,false", "2,Cardiac Review,No resources,false");
        Path availability = directory.resolve("availability.csv");
        writeFile(availability, "First Name,Last Name,Title,Specialty,Date,Start,End",
                "Grace,Miller,Dr.,Family Medicine,2027-01-04,09:00,09:30",
                "James,Carter,Dr.,Cardiology,2027-01-04,09:00,09:30",
                "Ada,Lovelace,Dr.,Radiology,2027-01-04,09:00,09:30");
        e.availability().loadClinicLocations(locations);
        e.patients().loadPatients(patients);
        e.appointments().loadMedicalServices(services);
        e.availability().importAvailability(availability, 1);
        return e;
    }

    private static LocalDateTime t(String isoMinutes) {
        return LocalDateTime.parse(isoMinutes);
    }

    private static Schedule slot(Env e, int id, int professionalId, String start, String end) {
        var schedule = new Schedule(id, professionalId, e.availability().clinicLocations().get(0), t(start), t(end));
        e.schedules().saveSchedules(List.of(schedule));
        return schedule;
    }

    private static Appointment book(Env e, Patient patient, Schedule schedule, int serviceId, Referral referral) {
        return e.appointments().createAppointment(patient, schedule,
                e.availability().findProfessional(schedule.professionalId()), serviceId, referral);
    }

    private static Appointment candidate(Env e, int id, int professionalId, String start, String end) {
        Patient patient = e.patients().patients().get(0);
        return new Appointment(id, t(start), t(end), "Confirmed", patient,
                e.availability().findProfessional(professionalId), e.availability().clinicLocations().get(0),
                e.services().findById(1), new AppointmentRequest(id, t(start), "Approved", patient), null);
    }

    private static boolean sqlAccepted(Env e, String... statements) {
        try (var connection = e.dataSource().getConnection(); var statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
            return true;
        } catch (SQLException rejected) {
            return false;
        }
    }

    private static int sqlInt(Env e, String sql) {
        try (var connection = e.dataSource().getConnection();
             var statement = connection.createStatement();
             var rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getInt(1);
        } catch (SQLException ex) {
            throw DataSource.failure(ex);
        }
    }

    private static List<String> sqlStrings(Env e, String sql) {
        try (var connection = e.dataSource().getConnection();
             var statement = connection.createStatement();
             var rows = statement.executeQuery(sql)) {
            var result = new ArrayList<String>();
            int columns = rows.getMetaData().getColumnCount();
            while (rows.next()) {
                var parts = new ArrayList<String>();
                for (int i = 1; i <= columns; i++) {
                    parts.add(rows.getString(i));
                }
                result.add(String.join("|", parts));
            }
            return result;
        } catch (SQLException ex) {
            throw DataSource.failure(ex);
        }
    }

    /** Request row then appointment row, for patient 1, professional 1, service 1 unless stated. */
    private static String[] appointmentSql(String start, String end) {
        int id = rawId++;
        return new String[] {
            "INSERT INTO appointment_request (request_id, patient_id, requested_at, status) VALUES (" + id
                    + ", 1, '2026-11-01T09:00:00', 'Approved')",
            "INSERT INTO appointment (appointment_id, request_id, patient_id, professional_id, service_id,"
                    + " start_time, end_time, status) VALUES (" + id + ", " + id + ", 1, 1, 1, '" + start
                    + "', '" + end + "', 'Confirmed')"};
    }

    private static Map<String, String> readSources() throws Exception {
        var result = new LinkedHashMap<String, String>();
        try (Stream<Path> files = Files.walk(Path.of("src"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                result.put(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8));
            }
        }
        return result;
    }

    private static String read(String first, String... more) throws Exception {
        return Files.readString(Path.of(first, more), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ main

    public static void main(String[] args) {
        persistence();
        formalSpecifications();
        calendarExport();
        externalSystems();
        deliverables();
        printReport();
    }

    private static void printReport() {
        System.out.println();
        System.out.println("TRACEABILITY REPORT");
        System.out.printf("%-4s | %-72s | %s%n", "Req", "Guideline sentence", "Checks passed/total");
        int failedRequirements = 0;
        int failedChecks = 0;
        int total = 0;
        for (var entry : COUNTS.entrySet()) {
            int[] counts = entry.getValue();
            String sentence = "\"" + GUIDELINE.get(entry.getKey()) + "\"";
            boolean ok = counts[1] > 0 && counts[0] == counts[1];
            System.out.printf("%-4s | %-72s | %d/%d%s%n", entry.getKey(), sentence, counts[0], counts[1],
                    ok ? "" : (counts[1] == 0 ? "  NO CHECKS" : "  FAILED"));
            failedChecks += counts[1] - counts[0];
            total += counts[1];
            if (!ok) {
                failedRequirements++;
            }
        }
        System.out.println("Total checks: " + total);
        int failures = failedChecks + (int) COUNTS.values().stream().filter(c -> c[1] == 0).count();
        System.out.println(failures == 0 && failedRequirements == 0 ? "ALL REQUIREMENTS VERIFIED"
                : failures + " FAILURES");
        System.exit(failures == 0 && failedRequirements == 0 ? 0 : 1);
    }

    // ================================================================== [P] persistency

    private static void persistence() {
        inTempDir("P1", dir -> {
            Path db = dir.resolve("clinic.db");
            Env e = Env.open(db);
            String model = read("docs", "UML_Data_Model", "System_Data_Model.md");
            var matcher = Pattern.compile("(?m)^class\\s+(\\w+)\\s*\\{\\s*\\R\\s*<<table>>").matcher(model);
            Set<String> modelTables = new TreeSet<>();
            while (matcher.find()) {
                modelTables.add(matcher.group(1));
            }
            Set<String> created = new TreeSet<>(sqlStrings(e,
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'"));
            check("P1", "data model lists " + modelTables.size() + " tables (the guideline-level data model)",
                    () -> require(modelTables.size() == 21, "found " + modelTables.size() + " tables in the model"));
            check("P1", "schema.sql creates exactly the data model's " + modelTables.size() + " tables in SQLite",
                    () -> requireEquals(modelTables, created, "tables"));
            check("P1", "no table of the data model is missing", () -> {
                var missing = new TreeSet<>(modelTables);
                missing.removeAll(created);
                require(missing.isEmpty(), "missing " + missing);
            });
            check("P1", "no extra table beyond the data model", () -> {
                var extra = new TreeSet<>(created);
                extra.removeAll(modelTables);
                require(extra.isEmpty(), "extra " + extra);
            });
            check("P1", "the database is a real SQLite file on disk", () -> {
                byte[] header = Files.readAllBytes(db);
                require(header.length > 100, "file too small");
                requireEquals("SQLite format 3", new String(header, 0, 15, StandardCharsets.US_ASCII), "header");
            });
            check("P1", "PRAGMA foreign_keys is ON for connections from DataSource",
                    () -> requireEquals(1, sqlInt(e, "PRAGMA foreign_keys"), "foreign_keys"));
            check("P1", "schema can be applied again by a second DataSource on the same file (idempotent)", () -> {
                Env again = Env.open(db);
                requireEquals(modelTables.size(), sqlInt(again,
                        "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'"),
                        "table count");
            });
            check("P1", "schema.sql declares foreign keys (REFERENCES) and two CHECK rules",
                    () -> {
                        String schema = read("db", "schema.sql");
                        require(schema.split("REFERENCES", -1).length - 1 >= 20, "too few REFERENCES");
                        require(schema.contains("CHECK (start_time < end_time)"), "no time CHECK");
                        require(schema.contains("CHECK (requested_specialty_id IS NOT NULL"), "no referral CHECK");
                    });
            check("P1", "a missing schema file is reported (negative)", () -> {
                var broken = new DataSource(dir.resolve("other.db"), dir.resolve("absent.sql"));
                try {
                    broken.getConnection().close();
                    throw new AssertionError("connection granted without schema");
                } catch (SQLException expected) {
                    require(expected.getMessage().contains("Cannot read schema"), expected.getMessage());
                }
            });
        });

        check("P2", "\"jdbc:sqlite\" appears only in DataSource.java", () -> {
            var holders = new ArrayList<String>();
            readSources().forEach((name, text) -> {
                if (text.contains("jdbc:sqlite")) {
                    holders.add(name);
                }
            });
            requireEquals(List.of("DataSource.java"), holders, "files with jdbc:sqlite");
        });
        check("P2", "DriverManager is used only in DataSource.java", () -> {
            var holders = new ArrayList<String>();
            readSources().forEach((name, text) -> {
                if (text.contains("DriverManager")) {
                    holders.add(name);
                }
            });
            requireEquals(List.of("DataSource.java"), holders, "files with DriverManager");
        });
        check("P2", "every getConnection() call outside DataSource goes through a DataSource object", () -> {
            var offenders = new ArrayList<String>();
            readSources().forEach((name, text) -> {
                if (!name.equals("DataSource.java")) {
                    var m = Pattern.compile("(\\w+)\\.getConnection\\(").matcher(text);
                    while (m.find()) {
                        if (!m.group(1).equals("dataSource")) {
                            offenders.add(name + ":" + m.group(1));
                        }
                    }
                    if (Pattern.compile("(?<![\\w.])getConnection\\(").matcher(text).find()) {
                        offenders.add(name + ":unqualified");
                    }
                }
            });
            require(offenders.isEmpty(), "offenders " + offenders);
        });
        check("P2", "repositories hold a DataSource and never import java.sql.DriverManager", () -> {
            var repositories = readSources().entrySet().stream().filter(x -> x.getKey().endsWith("Repository.java"))
                    .toList();
            require(repositories.size() >= 6, "found " + repositories.size() + " repositories");
            for (var repository : repositories) {
                require(repository.getValue().contains("DataSource dataSource"),
                        repository.getKey() + " has no DataSource field");
                require(!repository.getValue().contains("java.sql.DriverManager"),
                        repository.getKey() + " imports DriverManager");
            }
        });

        check("P3", "every *Repository.java declares a nested class implementing DataMapper", () -> {
            var offenders = new ArrayList<String>();
            int found = 0;
            for (var entry : readSources().entrySet()) {
                if (!entry.getKey().endsWith("Repository.java")) {
                    continue;
                }
                found++;
                String text = entry.getValue();
                int outer = text.indexOf("public final class " + entry.getKey().replace(".java", ""));
                var m = Pattern.compile("class\\s+\\w+\\s+implements\\s+DataMapper<").matcher(text);
                if (outer < 0 || !m.find() || m.start() < outer) {
                    offenders.add(entry.getKey());
                }
            }
            require(found >= 6, "only " + found + " repositories found");
            require(offenders.isEmpty(), "without nested DataMapper: " + offenders);
        });
        check("P3", "DataMapper declares toDomainObject and toDataRecord", () -> {
            var names = Arrays.stream(DataMapper.class.getDeclaredMethods()).map(m -> m.getName())
                    .collect(Collectors.toSet());
            require(names.contains("toDomainObject") && names.contains("toDataRecord"), "methods " + names);
        });
        check("P3", "domain classes do not depend on java.sql (mapping stays in the mappers)", () -> {
            var offenders = new ArrayList<String>();
            for (String name : List.of("Patient", "Appointment", "Referral", "Schedule", "HealthcareProfessional",
                    "ClinicalRecord", "Consultation", "Resource", "ResourceAllocation", "MedicalService",
                    "ClinicLocation", "Specialty", "AppointmentRequest")) {
                if (readSources().get(name + ".java").contains("java.sql")) {
                    offenders.add(name);
                }
            }
            require(offenders.isEmpty(), "domain classes importing java.sql: " + offenders);
        });

        inTempDir("P4", IterationIIIVerification::roundTrip);

        inTempDir("P5", dir -> {
            Env e = seeded(dir);
            check("P5", "FK rejects an appointment whose patient does not exist", () -> {
                String[] sql = appointmentSql("2026-12-01T09:00:00", "2026-12-01T09:30:00");
                require(sqlAccepted(e, sql[0]), "valid request should be accepted");
                require(!sqlAccepted(e, sql[1].replace(", 1, 1, 1, '2026", ", 999, 1, 1, '2026")),
                        "appointment with missing patient was accepted");
            });
            check("P5", "FK rejects an appointment whose professional does not exist", () -> {
                String[] sql = appointmentSql("2026-12-01T09:00:00", "2026-12-01T09:30:00");
                require(sqlAccepted(e, sql[0]), "valid request should be accepted");
                require(!sqlAccepted(e, sql[1].replace(", 1, 1, 1, '2026", ", 1, 999, 1, '2026")),
                        "appointment with missing professional was accepted");
            });
            check("P5", "FK rejects an appointment whose service does not exist", () -> {
                String[] sql = appointmentSql("2026-12-01T09:00:00", "2026-12-01T09:30:00");
                require(sqlAccepted(e, sql[0]), "valid request should be accepted");
                require(!sqlAccepted(e, sql[1].replace(", 1, 1, 1, '2026", ", 1, 1, 999, '2026")),
                        "appointment with missing service was accepted");
            });
            check("P5", "FK accepts the same appointment when every reference exists (boundary)", () -> {
                String[] sql = appointmentSql("2026-12-01T09:00:00", "2026-12-01T09:30:00");
                require(sqlAccepted(e, sql), "valid appointment rejected");
                // Remove the raw rows again: an appointment outside every schedule cannot be mapped back.
                require(sqlAccepted(e, "DELETE FROM appointment", "DELETE FROM appointment_request"), "cleanup");
            });
            check("P5", "FK rejects a schedule at an unknown location and a request of an unknown patient", () -> {
                require(!sqlAccepted(e, "INSERT INTO schedule (schedule_id, professional_id, location_id,"
                        + " start_time, end_time) VALUES (990, 1, 99, '2026-12-01T09:00:00', '2026-12-01T10:00:00')"),
                        "schedule with unknown location accepted");
                require(!sqlAccepted(e, "INSERT INTO appointment_request (request_id, patient_id, requested_at,"
                        + " status) VALUES (991, 99, '2026-11-01T09:00:00', 'Approved')"),
                        "request with unknown patient accepted");
            });
            check("P5", "deleting a patient that a request references is refused", () -> {
                int id = rawId++;
                require(sqlAccepted(e, "INSERT INTO appointment_request (request_id, patient_id, requested_at,"
                        + " status) VALUES (" + id + ", 1, '2026-11-01T09:00:00', 'Approved')"), "request rejected");
                require(!sqlAccepted(e, "DELETE FROM patient WHERE patient_id = 1"), "delete accepted");
                require(sqlAccepted(e, "DELETE FROM appointment_request WHERE request_id = " + id), "cleanup");
            });
            check("P5", "upserting the same patient twice keeps one row", () -> {
                Path csv = dir.resolve("one.csv");
                writeFile(csv, "Patient ID,First Name,Last Name,Date of Birth,Telephone,RAMQ No.",
                        "50,Marguerite,Beaulieu,1970-01-01,514-555-0000,ZZRAMQ0050");
                e.patients().loadPatients(csv);
                e.patients().loadPatients(csv);
                requireEquals(1, sqlInt(e, "SELECT COUNT(*) FROM patient WHERE patient_id = 50"), "rows for id 50");
                requireEquals(5, sqlInt(e, "SELECT COUNT(*) FROM patient"), "total rows");
            });
            check("P5", "a conflicting second record for the same patient id is refused and the row is unchanged", () -> {
                Path csv = dir.resolve("two.csv");
                writeFile(csv, "Patient ID,First Name,Last Name,Date of Birth,Telephone,RAMQ No.",
                        "50,Marguerite,Beaulieu-Roy,1970-01-01,514-555-1111,ZZRAMQ0050");
                expectError("Conflicting CSV record for ID 50", () -> e.patients().loadPatients(csv));
                requireEquals(5, sqlInt(e, "SELECT COUNT(*) FROM patient"), "total rows");
                requireEquals("Beaulieu", e.patients().identifyPatient(50).lastName(), "last name");
            });
            check("P5", "re-importing the same availability CSV does not duplicate professionals or schedules", () -> {
                int professionals = sqlInt(e, "SELECT COUNT(*) FROM healthcare_professional");
                int schedules = sqlInt(e, "SELECT COUNT(*) FROM schedule");
                int specialties = sqlInt(e, "SELECT COUNT(*) FROM specialty");
                int links = sqlInt(e, "SELECT COUNT(*) FROM professional_specialty")
                        + sqlInt(e, "SELECT COUNT(*) FROM professional_clinic_location");
                int added = e.availability().importAvailability(dir.resolve("availability.csv"), 1);
                requireEquals(0, added, "schedules added by re-import");
                requireEquals(professionals, sqlInt(e, "SELECT COUNT(*) FROM healthcare_professional"), "professionals");
                requireEquals(schedules, sqlInt(e, "SELECT COUNT(*) FROM schedule"), "schedules");
                requireEquals(specialties, sqlInt(e, "SELECT COUNT(*) FROM specialty"), "specialties");
                requireEquals(links, sqlInt(e, "SELECT COUNT(*) FROM professional_specialty")
                        + sqlInt(e, "SELECT COUNT(*) FROM professional_clinic_location"), "association rows");
            });
            check("P5", "re-importing the same CSV in a NEW session does not duplicate anything either", () -> {
                Env next = Env.open(e.db());
                int professionals = sqlInt(next, "SELECT COUNT(*) FROM healthcare_professional");
                int schedules = sqlInt(next, "SELECT COUNT(*) FROM schedule");
                requireEquals(0, next.availability().importAvailability(dir.resolve("availability.csv"), 1),
                        "added");
                requireEquals(professionals, sqlInt(next, "SELECT COUNT(*) FROM healthcare_professional"), "prof");
                requireEquals(schedules, sqlInt(next, "SELECT COUNT(*) FROM schedule"), "schedules");
            });
            check("P5", "an overlapping but different interval is refused by the re-import (negative)", () -> {
                Path csv = dir.resolve("overlap.csv");
                writeFile(csv, "First Name,Last Name,Title,Specialty,Date,Start,End",
                        "Grace,Miller,Dr.,Family Medicine,2027-01-04,09:15,09:45");
                expectError("overlaps existing availability", () -> e.availability().importAvailability(csv, 1));
            });
        });
    }

    /** P4: write with one session, read everything back with a brand new DataSource and repositories. */
    private static void roundTrip(Path dir) throws Exception {
        Path db = dir.resolve("clinic.db");
        Env a = Env.open(db);
        Path locations = dir.resolve("locations.csv");
        writeFile(locations, "Location ID,Name,Address", "1,Clinic A,1 Main Street", "2,Clinic B,2 Side Street");
        Path patients = dir.resolve("patients.csv");
        writeFile(patients, "Patient ID,First Name,Last Name,Date of Birth,Telephone,RAMQ No.",
                "1,Renée,Dubois,1985-03-27,514-555-0199,DUBR85032701",
                "2,Sam,Nobirth,,514-555-0200,NOBS00000001");
        Path services = dir.resolve("services.csv");
        writeFile(services, "Service ID,Name,Description,Requires Resources",
                "1,General Consultation,No resources,false", "2,Ultrasound,Needs the room,true");
        Path availability = dir.resolve("availability.csv");
        writeFile(availability, "First Name,Last Name,Title,Specialty,Date,Start,End,Location ID",
                "Grace,Miller,Dr.,Family Medicine,2026-12-01,09:00,10:00,1",
                "Grace,Miller,Dr.,Cardiology,2026-12-02,09:00,10:00,2",
                "James,Carter,Dr.,Cardiology,2026-12-01,09:00,10:00,2",
                "Grace,Miller,Dr.,Family Medicine,2026-11-01,15:00,15:30,1");
        a.availability().loadClinicLocations(locations);
        a.patients().loadPatients(patients);
        a.appointments().loadMedicalServices(services);
        a.availability().importAvailability(availability, null);
        a.resources().saveResource(new Resource(1, "Room A", "Room", "Available"));
        a.resources().saveRequirement(2, 1, 1);
        Patient renee = a.patients().identifyPatient(1);
        HealthcareProfessional james = a.availability().findProfessional(2);
        Referral referral = a.referralService().createReferral(renee, james, 2, 1,
                "Chest pain, \"stable\" since Monday", "High", "Cardiology consult");
        Appointment withReferral = a.controller().requestAppointment(1, 1, 2, referral.referralId());
        Appointment today = a.controller().requestAppointment(2, 4, 1);
        a.appointments().registerArrival(today.appointmentId());
        a.consultations().startConsultation(today.appointmentId(), 1);
        ClinicalRecord record = a.consultations().recordClinicalInformation("Observed élévation",
                "Hypertension", "Reduce salt", "Return in a month");
        Consultation consultation = a.consultations().endConsultation("Closing note, with \"quotes\"\nsecond line");
        Appointment todayFinal = a.appointments().findAppointment(today.appointmentId());

        Env b = Env.open(db);
        check("P4", "patient (incl. accents and a date of birth) equal field by field after a new session",
                () -> requireEquals(a.patients().patients(), b.patients().patients(), "patients"));
        check("P4", "patient without a date of birth keeps null", () ->
                require(b.patients().identifyPatient(2).dateOfBirth() == null, "date of birth not null"));
        check("P4", "clinic locations equal", () ->
                requireEquals(a.availability().clinicLocations(), b.schedules().findAllLocations(), "locations"));
        check("P4", "specialties equal", () ->
                requireEquals(a.availability().specialties(), b.schedules().findAllSpecialties(), "specialties"));
        check("P4", "professionals equal, with their specialty and location sets (association tables)", () -> {
            requireEquals(a.availability().healthcareProfessionals(), b.schedules().findAllProfessionals(),
                    "professionals");
            HealthcareProfessional grace = b.availability().findProfessional(1);
            requireEquals(2, grace.specialties().size(), "Grace specialties");
            requireEquals(2, grace.locations().size(), "Grace locations");
            requireEquals(3, sqlInt(b, "SELECT COUNT(*) FROM professional_specialty"), "specialty links");
            requireEquals(3, sqlInt(b, "SELECT COUNT(*) FROM professional_clinic_location"), "location links");
        });
        check("P4", "schedules equal (interval and location)", () ->
                requireEquals(List.copyOf(allSchedules(a)), b.schedules().findAllSchedules(), "schedules"));
        check("P4", "medical services equal, requiresResources derived from the requirement", () -> {
            requireEquals(a.appointments().medicalServices(), b.services().findAll(), "services");
            require(b.services().findById(2).requiresResources(), "service 2 should require resources");
            require(!b.services().findById(1).requiresResources(), "service 1 should not require resources");
        });
        check("P4", "appointment with request, referral and location equal after a new session", () -> {
            requireEquals(withReferral, b.appointmentRepo().findById(withReferral.appointmentId()), "appointment");
            requireEquals(withReferral.request(), b.appointmentRepo().findById(1).request(), "request");
            requireEquals(referral, b.appointmentRepo().findById(1).referral(), "linked referral");
        });
        check("P4", "appointment without referral keeps null referral and its final status", () -> {
            Appointment stored = b.appointmentRepo().findById(todayFinal.appointmentId());
            requireEquals(todayFinal, stored, "appointment");
            require(stored.referral() == null, "referral not null");
            requireEquals("Completed", stored.status(), "status");
        });
        check("P4", "referral with referralType and requested professional and specialty equal", () -> {
            Referral stored = b.referrals().findById(referral.referralId());
            requireEquals(referral, stored, "referral");
            requireEquals("Cardiology consult", stored.referralType(), "type");
            requireEquals(1, stored.requestedProfessional().professionalId(), "requested professional");
            requireEquals(2, stored.requestedSpecialty().specialtyId(), "requested specialty");
            requireEquals(2, stored.referringProfessional().professionalId(), "referring professional");
        });
        check("P4", "resource, requirement and allocation round trip", () -> {
            requireEquals(List.of(new Resource(1, "Room A", "Room", "Available")),
                    b.resources().findRequiredResources(2), "required resources of service 2");
            requireEquals(List.of(), b.resources().findRequiredResources(1), "required resources of service 1");
            requireEquals(List.of("2|1|1"), sqlStrings(b, "SELECT service_id, resource_id, quantity"
                    + " FROM resource_requirement"), "requirement rows");
            requireEquals(List.of("1|1|Allocated"), sqlStrings(b,
                    "SELECT appointment_id, resource_id, status FROM resource_allocation"), "allocation rows");
            require(b.resources().isBooked(1, t("2026-12-01T09:15"), t("2026-12-01T09:45")),
                    "room should be booked in a new session");
        });
        check("P4", "consultation equal after a new session", () -> {
            Appointment stored = b.appointmentRepo().findById(today.appointmentId());
            Consultation found = b.consultationRepo().findConsultationByAppointment(stored);
            require(found != null, "consultation missing");
            requireEquals(consultation.consultationId(), found.consultationId(), "id");
            requireEquals(consultation.consultationDate(), found.consultationDate(), "date");
            requireEquals(stored, found.appointment(), "appointment");
        });
        check("P4", "clinical record with all fields and additional notes equal", () -> {
            ClinicalRecord found = b.consultationRepo().findClinicalRecordByConsultation(consultation.consultationId());
            requireEquals(record.withAdditionalNotes("Closing note, with \"quotes\"\nsecond line"), found,
                    "clinical record");
        });
        check("P4", "a third session sees exactly the same counts (no growth by reading)", () -> {
            Env c = Env.open(db);
            requireEquals(b.appointmentRepo().findAll().size(), c.appointmentRepo().findAll().size(), "appointments");
            requireEquals(2, c.appointmentRepo().findAll().size(), "appointments");
            requireEquals(1, c.referrals().findAll().size(), "referrals");
        });
    }

    private static List<Schedule> allSchedules(Env e) {
        return e.schedules().findAllSchedules();
    }

    // ================================================================== [O] OCL rules

    private static void formalSpecifications() {
        check("O0", "OCL_expression.md contains six invariant sections, each with an inv constraint", () -> {
            String ocl = read("docs", "OCL_expression", "OCL_expression.md");
            int invariants = Pattern.compile("(?m)^inv\\s+\\w+\\s*:").matcher(ocl).results().toList().size();
            require(invariants >= 6, "only " + invariants + " inv constraints");
            for (int i = 1; i <= 6; i++) {
                var section = Pattern.compile("(?s)### " + i + "\\. .*?(?=### " + (i + 1) + "\\. |\\z)").matcher(ocl);
                require(section.find(), "section " + i + " missing");
                require(Pattern.compile("(?m)^inv\\s+\\w+\\s*:").matcher(section.group()).find(),
                        "section " + i + " has no inv");
            }
            System.out.println("INFO OCL_expression.md has " + invariants + " inv constraints"
                    + " (section 3 also lists a partial alternative)");
        });

        inTempDir("O1", dir -> {
            Env e = seeded(dir);
            String message = "appointment start time must be earlier than its end time";
            check("O1", "domain: start == end rejected", () -> expectError(message,
                    () -> candidate(e, 1, 1, "2026-12-01T09:00", "2026-12-01T09:00")));
            check("O1", "domain: start > end rejected", () -> expectError(message,
                    () -> candidate(e, 1, 1, "2026-12-01T09:01", "2026-12-01T09:00")));
            check("O1", "domain: start a whole day after end rejected", () -> expectError(message,
                    () -> candidate(e, 1, 1, "2026-12-02T09:00", "2026-12-01T09:00")));
            check("O1", "domain: end = start + 1 minute accepted", () ->
                    require(candidate(e, 1, 1, "2026-12-01T09:00", "2026-12-01T09:01") != null, "null"));
            check("O1", "domain: an interval crossing midnight is accepted", () ->
                    require(candidate(e, 1, 1, "2026-12-01T23:59", "2026-12-02T00:29") != null, "null"));
            check("O1", "DB: start == end rejected by CHECK", () ->
                    require(!sqlAccepted(e, appointmentSql("2026-12-01T09:00:00", "2026-12-01T09:00:00")),
                            "accepted"));
            check("O1", "DB: start > end rejected by CHECK", () ->
                    require(!sqlAccepted(e, appointmentSql("2026-12-01T09:01:00", "2026-12-01T09:00:00")),
                            "accepted"));
            check("O1", "DB: end = start + 1 minute accepted", () ->
                    require(sqlAccepted(e, appointmentSql("2026-12-01T09:00:00", "2026-12-01T09:01:00")),
                            "rejected"));
        });

        inTempDir("O2", dir -> {
            Env e = seeded(dir);
            Patient p = e.patients().patients().get(0);
            HealthcareProfessional grace = e.availability().findProfessional(1);
            Specialty specialty = e.availability().specialties().get(0);
            check("O2", "domain: referral without a referring professional rejected", () ->
                    expectError("a referring professional is required",
                            () -> new Referral(1, p, null, specialty, null, "r", "High", "Created", null)));
            check("O2", "domain: referral with a referring professional accepted", () ->
                    require(new Referral(1, p, grace, specialty, null, "r", "High", "Created", null) != null, "null"));
            check("O2", "ReferralService: missing referring professional rejected", () ->
                    expectError("a referring professional is required", () ->
                            e.referralService().createReferral(p, null, 1, null, "reason", "High", null)));
            check("O2", "ReferralService: nothing was stored after the rejection", () ->
                    requireEquals(0, e.referrals().findAll().size(), "referrals"));
            check("O2", "DB: NULL referring_professional_id rejected", () ->
                    require(!sqlAccepted(e, "INSERT INTO referral (referral_id, patient_id, referring_professional_id,"
                            + " requested_specialty_id, clinical_reason, priority, status)"
                            + " VALUES (" + rawId++ + ", 1, NULL, 1, 'r', 'High', 'Created')"), "accepted"));
            check("O2", "DB: unknown referring professional rejected by the foreign key", () ->
                    require(!sqlAccepted(e, "INSERT INTO referral (referral_id, patient_id, referring_professional_id,"
                            + " requested_specialty_id, clinical_reason, priority, status)"
                            + " VALUES (" + rawId++ + ", 1, 999, 1, 'r', 'High', 'Created')"), "accepted"));
            check("O2", "DB: valid referring professional accepted", () ->
                    require(sqlAccepted(e, "INSERT INTO referral (referral_id, patient_id, referring_professional_id,"
                            + " requested_specialty_id, clinical_reason, priority, status)"
                            + " VALUES (" + rawId++ + ", 1, 1, 1, 'r', 'High', 'Created')"), "rejected"));
        });

        inTempDir("O3", dir -> {
            Env e = seeded(dir);
            Patient p = e.patients().patients().get(0);
            HealthcareProfessional grace = e.availability().findProfessional(1);
            check("O3", "service: specialty only accepted", () -> {
                Referral r = e.referralService().createReferral(p, grace, 1, null, "reason", "High", null);
                require(r.requestedSpecialty() != null && r.requestedProfessional() == null, "wrong targets");
            });
            check("O3", "service: professional only accepted", () -> {
                Referral r = e.referralService().createReferral(p, grace, null, 2, "reason", "High", null);
                require(r.requestedSpecialty() == null && r.requestedProfessional() != null, "wrong targets");
            });
            check("O3", "service: specialty and professional both accepted", () -> {
                Referral r = e.referralService().createReferral(p, grace, 1, 2, "reason", "High", "Type");
                require(r.requestedSpecialty() != null && r.requestedProfessional() != null, "wrong targets");
            });
            check("O3", "service: neither rejected and nothing stored", () -> {
                int before = e.referrals().findAll().size();
                expectError("a requested specialty or professional is required", () ->
                        e.referralService().createReferral(p, grace, null, null, "reason", "High", null));
                requireEquals(before, e.referrals().findAll().size(), "referrals stored");
            });
            check("O3", "domain: neither rejected", () -> expectError("a requested specialty or professional",
                    () -> new Referral(1, p, grace, null, null, "r", "High", "Created", null)));
            check("O3", "service: unknown specialty id rejected", () -> expectError("specialty not found", () ->
                    e.referralService().createReferral(p, grace, 9999, null, "reason", "High", null)));
            check("O3", "service: specialty id 0 (boundary) rejected", () -> expectError("specialty not found", () ->
                    e.referralService().createReferral(p, grace, 0, null, "reason", "High", null)));
            check("O3", "service: unknown requested professional rejected", () ->
                    expectError("requested professional not found", () ->
                            e.referralService().createReferral(p, grace, null, 9999, "reason", "High", null)));
            check("O3", "service: valid specialty with unknown professional still rejected", () ->
                    expectError("requested professional not found", () ->
                            e.referralService().createReferral(p, grace, 1, 9999, "reason", "High", null)));
            String columns = "INSERT INTO referral (referral_id, patient_id, referring_professional_id,"
                    + " requested_professional_id, requested_specialty_id, clinical_reason, priority, status) VALUES (";
            check("O3", "DB: specialty only accepted", () ->
                    require(sqlAccepted(e, columns + rawId++ + ", 1, 1, NULL, 1, 'r', 'High', 'Created')"), "rejected"));
            check("O3", "DB: professional only accepted", () ->
                    require(sqlAccepted(e, columns + rawId++ + ", 1, 1, 2, NULL, 'r', 'High', 'Created')"), "rejected"));
            check("O3", "DB: both accepted", () ->
                    require(sqlAccepted(e, columns + rawId++ + ", 1, 1, 2, 1, 'r', 'High', 'Created')"), "rejected"));
            check("O3", "DB: neither rejected by CHECK", () ->
                    require(!sqlAccepted(e, columns + rawId++ + ", 1, 1, NULL, NULL, 'r', 'High', 'Created')"),
                            "accepted"));
        });

        inTempDir("O4", dir -> {
            Env e = seeded(dir);
            Schedule grace = new Schedule(300, 1, e.availability().clinicLocations().get(0),
                    t("2026-12-01T09:00"), t("2026-12-01T12:00"));
            Schedule james = new Schedule(301, 2, e.availability().clinicLocations().get(0),
                    t("2026-12-01T09:00"), t("2026-12-01T12:00"));
            String outside = "appointment is outside the professional's availability";
            check("O4", "interval exactly equal to the schedule accepted", () ->
                    e.appointments().validateAppointment(candidate(e, 10, 1, "2026-12-01T09:00", "2026-12-01T12:00"), grace));
            check("O4", "interval fully inside the schedule accepted", () ->
                    e.appointments().validateAppointment(candidate(e, 10, 1, "2026-12-01T10:00", "2026-12-01T10:30"), grace));
            check("O4", "starting 1 minute before the schedule rejected", () -> expectError(outside, () ->
                    e.appointments().validateAppointment(candidate(e, 10, 1, "2026-12-01T08:59", "2026-12-01T09:30"), grace)));
            check("O4", "ending 1 minute after the schedule rejected", () -> expectError(outside, () ->
                    e.appointments().validateAppointment(candidate(e, 10, 1, "2026-12-01T11:30", "2026-12-01T12:01"), grace)));
            check("O4", "entirely outside the schedule (next day) rejected", () -> expectError(outside, () ->
                    e.appointments().validateAppointment(candidate(e, 10, 1, "2026-12-02T09:00", "2026-12-02T09:30"), grace)));
            check("O4", "another professional's schedule rejected", () -> expectError(outside, () ->
                    e.appointments().validateAppointment(candidate(e, 10, 1, "2026-12-01T09:00", "2026-12-01T09:30"), james)));
            check("O4", "the same interval is accepted with that professional's own schedule", () ->
                    e.appointments().validateAppointment(candidate(e, 10, 2, "2026-12-01T09:00", "2026-12-01T09:30"), james));
            check("O4", "end to end: createAppointment books an interval equal to the schedule", () -> {
                Schedule exact = slot(e, 310, 1, "2026-12-03T09:00", "2026-12-03T09:30");
                Appointment booked = book(e, e.patients().patients().get(0), exact, 1, null);
                requireEquals(exact.startTime(), booked.startTime(), "start");
                requireEquals(exact.endTime(), booked.endTime(), "end");
            });
            check("O4", "end to end: booking in the past is refused", () -> {
                Schedule past = slot(e, 311, 1, "2026-10-01T09:00", "2026-10-01T09:30");
                expectError("date not available", () -> book(e, e.patients().patients().get(0), past, 1, null));
            });
        });

        inTempDir("O5", dir -> {
            Env e = seeded(dir);
            Patient p1 = e.patients().patients().get(0);
            Patient p2 = e.patients().patients().get(1);
            Schedule existing = slot(e, 400, 1, "2026-12-01T09:00", "2026-12-01T09:30");
            Appointment first = book(e, p1, existing, 1, null);
            Schedule cancelledSlot = slot(e, 401, 1, "2026-12-01T11:00", "2026-12-01T11:30");
            Appointment toCancel = book(e, p1, cancelledSlot, 1, null);
            e.appointments().updateStatus(toCancel.appointmentId(), "Cancelled");
            Schedule wideGrace = new Schedule(410, 1, e.availability().clinicLocations().get(0),
                    t("2026-12-01T08:00"), t("2026-12-01T18:00"));
            Schedule wideJames = new Schedule(411, 2, e.availability().clinicLocations().get(0),
                    t("2026-12-01T08:00"), t("2026-12-01T18:00"));
            String booked = "the professional is already booked at that time";
            record Case(String name, String start, String end, boolean ok) {}
            for (var c : List.of(
                    new Case("identical 09:00-09:30", "2026-12-01T09:00", "2026-12-01T09:30", false),
                    new Case("candidate containing the existing 08:30-10:00", "2026-12-01T08:30", "2026-12-01T10:00", false),
                    new Case("candidate contained in the existing 09:10-09:20", "2026-12-01T09:10", "2026-12-01T09:20", false),
                    new Case("overlapping the start 08:45-09:15", "2026-12-01T08:45", "2026-12-01T09:15", false),
                    new Case("overlapping the end 09:15-09:45", "2026-12-01T09:15", "2026-12-01T09:45", false),
                    new Case("one minute overlap at the start 08:31-09:01", "2026-12-01T08:31", "2026-12-01T09:01", false),
                    new Case("one minute overlap at the end 09:29-09:59", "2026-12-01T09:29", "2026-12-01T09:59", false),
                    new Case("back-to-back after 09:30-10:00", "2026-12-01T09:30", "2026-12-01T10:00", true),
                    new Case("back-to-back before 08:30-09:00", "2026-12-01T08:30", "2026-12-01T09:00", true),
                    new Case("overlapping a Cancelled appointment 11:00-11:30", "2026-12-01T11:00", "2026-12-01T11:30", true))) {
                check("O5", "same professional, " + c.name() + (c.ok() ? " accepted" : " rejected"), () -> {
                    ThrowingRunnable validate = () -> e.appointments().validateAppointment(
                            candidate(e, 500, 1, c.start(), c.end()), wideGrace);
                    if (c.ok()) {
                        validate.run();
                    } else {
                        expectError(booked, validate);
                    }
                });
            }
            check("O5", "same time, different professional accepted", () ->
                    e.appointments().validateAppointment(
                            candidate(e, 501, 2, "2026-12-01T09:00", "2026-12-01T09:30"), wideJames));
            check("O5", "an appointment does not conflict with itself (same id, e.g. a status update)", () ->
                    e.appointments().validateAppointment(candidate(e, first.appointmentId(), 1,
                            "2026-12-01T09:00", "2026-12-01T09:30"), wideGrace));
            check("O5", "end to end: createAppointment on an overlapping schedule rejected, nothing persisted", () -> {
                int stored = e.appointmentRepo().findAll().size();
                Schedule overlapping = slot(e, 402, 1, "2026-12-01T09:15", "2026-12-01T09:45");
                expectError("date not available", () -> book(e, p2, overlapping, 1, null));
                requireEquals(stored, e.appointmentRepo().findAll().size(), "stored appointments");
                requireEquals(stored, e.appointments().allAppointments().size(), "in-memory appointments");
            });
            check("O5", "end to end: createAppointment back-to-back (09:30-10:00) accepted and persisted", () -> {
                Schedule after = slot(e, 403, 1, "2026-12-01T09:30", "2026-12-01T10:00");
                Appointment created = book(e, p2, after, 1, null);
                requireEquals(created, Env.open(e.db()).appointmentRepo().findById(created.appointmentId()),
                        "stored appointment");
            });
            check("O5", "end to end through the controller: second booking of the same schedule rejected", () -> {
                Appointment ok = e.controller().requestAppointment(1, 1, 1);
                require(ok.professional().professionalId() == 1, "wrong professional");
                expectError("date not available", () -> e.controller().requestAppointment(2, 1, 1));
            });
            check("O5", "a cancelled appointment frees the slot: the same schedule can be booked again", () -> {
                Appointment cancelled = e.appointments().updateStatus(
                        e.appointments().allAppointments().stream().filter(a -> a.startTime().equals(t("2027-01-04T09:00")))
                                .findFirst().orElseThrow().appointmentId(), "Cancelled");
                require("Cancelled".equals(cancelled.status()), "status");
                Appointment again = e.controller().requestAppointment(2, 1, 1);
                requireEquals(t("2027-01-04T09:00"), again.startTime(), "rebooked start");
            });
        });

        inTempDir("O6", dir -> {
            Env seed = seeded(dir);
            seed.resources().saveResource(new Resource(1, "Room A", "Room", "Available"));
            seed.resources().saveResource(new Resource(2, "Room B", "Room", "Available"));
            seed.services().saveAll(List.of(new MedicalService(11, "Ultrasound", "room A", false),
                    new MedicalService(12, "Minor surgery", "room A", false),
                    new MedicalService(13, "X-ray", "room B", false)));
            seed.resources().saveRequirement(11, 1, 1);
            seed.resources().saveRequirement(12, 1, 1);
            seed.resources().saveRequirement(13, 2, 1);
            Env e = Env.open(dir.resolve("clinic.db"));
            Patient p1 = e.patients().patients().get(0);
            Patient p2 = e.patients().patients().get(1);
            Patient p3 = e.patients().patients().get(2);
            String unavailable = "required resource unavailable";
            Schedule graceRoom = slot(e, 600, 1, "2026-12-03T10:00", "2026-12-03T10:30");
            Schedule jamesOverlap = slot(e, 601, 2, "2026-12-03T10:15", "2026-12-03T10:45");
            Schedule jamesAfter = slot(e, 602, 2, "2026-12-03T10:30", "2026-12-03T11:00");
            Schedule adaRoomB = slot(e, 603, 3, "2026-12-03T10:00", "2026-12-03T10:30");
            Schedule jamesNoRoom = slot(e, 604, 2, "2026-12-03T10:00", "2026-12-03T10:30");
            Appointment first = book(e, p1, graceRoom, 11, null);
            check("O6", "first booking of room A accepted and allocated", () ->
                    requireEquals(1, sqlInt(e, "SELECT COUNT(*) FROM resource_allocation WHERE appointment_id = "
                            + first.appointmentId()), "allocations"));
            check("O6", "same room, overlapping interval, different professional rejected with nothing persisted", () -> {
                int appointments = e.appointmentRepo().findAll().size();
                int allocations = sqlInt(e, "SELECT COUNT(*) FROM resource_allocation");
                int requests = sqlInt(e, "SELECT COUNT(*) FROM appointment_request");
                expectError(unavailable, () -> book(e, p2, jamesOverlap, 12, null));
                requireEquals(appointments, e.appointmentRepo().findAll().size(), "stored appointments");
                requireEquals(appointments, e.appointments().allAppointments().size(), "in-memory appointments");
                requireEquals(allocations, sqlInt(e, "SELECT COUNT(*) FROM resource_allocation"), "allocations");
                requireEquals(requests, sqlInt(e, "SELECT COUNT(*) FROM appointment_request"), "requests");
            });
            check("O6", "same room, back-to-back (10:30-11:00) accepted", () -> {
                Appointment after = book(e, p2, jamesAfter, 12, null);
                requireEquals(1, sqlInt(e, "SELECT COUNT(*) FROM resource_allocation WHERE appointment_id = "
                        + after.appointmentId()), "allocations");
            });
            check("O6", "different room at the same time accepted", () -> {
                Appointment other = book(e, p3, adaRoomB, 13, null);
                requireEquals(2, sqlInt(e, "SELECT resource_id FROM resource_allocation WHERE appointment_id = "
                        + other.appointmentId()), "room used");
            });
            check("O6", "service without resource requirements is unaffected at the same time as a room booking", () -> {
                int allocations = sqlInt(e, "SELECT COUNT(*) FROM resource_allocation");
                Appointment plain = book(e, p3, jamesNoRoom, 1, null);
                requireEquals(t("2026-12-03T10:00"), plain.startTime(), "start");
                requireEquals(allocations, sqlInt(e, "SELECT COUNT(*) FROM resource_allocation"), "allocations");
            });
            check("O6", "the room stays booked in a new session (rule enforced from stored data)", () -> {
                Env next = Env.open(e.db());
                require(next.resources().isBooked(1, t("2026-12-03T10:15"), t("2026-12-03T10:45")), "not booked");
                require(!next.resources().isBooked(1, t("2026-12-03T11:00"), t("2026-12-03T11:30")), "booked");
                require(!next.resources().isBooked(1, t("2026-12-03T09:30"), t("2026-12-03T10:00")), "booked before");
            });
            check("O6", "room freed when the other appointment is Cancelled", () -> {
                Schedule graceLater = slot(e, 610, 1, "2026-12-03T12:00", "2026-12-03T12:30");
                Schedule jamesLater = slot(e, 611, 2, "2026-12-03T12:15", "2026-12-03T12:45");
                Appointment holder = book(e, p1, graceLater, 11, null);
                expectError(unavailable, () -> book(e, p2, jamesLater, 12, null));
                e.appointments().updateStatus(holder.appointmentId(), "Cancelled");
                Appointment replacement = book(e, p2, jamesLater, 12, null);
                requireEquals("Confirmed", replacement.status(), "status");
            });
            check("O6", "a service needing a room is refused when its resource is booked (boundary: 1 minute overlap)", () -> {
                Schedule graceNight = slot(e, 620, 1, "2026-12-04T10:00", "2026-12-04T10:30");
                Schedule jamesNight = slot(e, 621, 2, "2026-12-04T10:29", "2026-12-04T10:59");
                book(e, p1, graceNight, 11, null);
                expectError(unavailable, () -> book(e, p2, jamesNight, 12, null));
            });
        });
    }

    // ================================================================== [E] iCal export

    private static final String TYPE_A = "Cardiology consult";
    private static final String TYPE_B = "Physio assessment";
    private static final String TYPE_C = "Orphan type";

    private record Export(String label, CalendarFile file, List<Appointment> expected, boolean professionalCalendar) {}

    private record Ev(String uid, String summary, LocalDateTime start, LocalDateTime end) {}

    private static String unfold(String ics) {
        return ics.replace("\r\n ", "").replace("\r\n\t", "").replace("\n ", "").replace("\n\t", "");
    }

    private static List<Ev> parseEvents(String ics) {
        var events = new ArrayList<Ev>();
        String uid = null;
        String summary = null;
        LocalDateTime start = null;
        LocalDateTime end = null;
        for (String line : unfold(ics).split("\\R")) {
            if (line.equals("BEGIN:VEVENT")) {
                uid = null;
                summary = null;
                start = null;
                end = null;
            } else if (line.startsWith("UID")) {
                uid = line.substring(line.indexOf(':') + 1);
            } else if (line.startsWith("SUMMARY")) {
                summary = line.substring(line.indexOf(':') + 1);
            } else if (line.startsWith("DTSTART")) {
                start = LocalDateTime.parse(line.substring(line.lastIndexOf(':') + 1).replace("Z", ""), ICS_TIME);
            } else if (line.startsWith("DTEND")) {
                end = LocalDateTime.parse(line.substring(line.lastIndexOf(':') + 1).replace("Z", ""), ICS_TIME);
            } else if (line.equals("END:VEVENT")) {
                events.add(new Ev(uid, summary, start, end));
            }
        }
        return events;
    }

    private static Set<String> intervals(List<Appointment> appointments) {
        return appointments.stream().map(a -> a.startTime() + "/" + a.endTime())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static void sameAppointments(CalendarFile file, Appointment... expected) {
        var actual = parseEvents(file.content()).stream().map(ev -> ev.start() + "/" + ev.end())
                .collect(Collectors.toCollection(ArrayList::new));
        requireEquals(expected.length, actual.size(), "number of events");
        requireEquals(intervals(List.of(expected)), new TreeSet<>(actual), "event intervals");
    }

    private static void calendarExport() {
        inTempDir("E1", dir -> {
            Env e = seeded(dir);
            var exports = new ArrayList<Export>();
            Patient p1 = e.patients().identifyPatient(1);
            Patient p2 = e.patients().identifyPatient(2);
            Patient p3 = e.patients().identifyPatient(3);
            HealthcareProfessional grace = e.availability().findProfessional(1);
            HealthcareProfessional james = e.availability().findProfessional(2);
            String confidentialReasonA = "ZZREASON-A chest pain with palpitations";
            Referral ra1 = e.referralService().createReferral(p1, james, null, 1, confidentialReasonA, "High", TYPE_A);
            Referral ra2 = e.referralService().createReferral(p3, grace, null, 2, "ZZREASON-A2 syncope", "High", TYPE_A);
            Referral rb1 = e.referralService().createReferral(p2, james, null, 1, "ZZREASON-B1 knee pain", "Low", TYPE_B);
            Referral rb2 = e.referralService().createReferral(p3, james, null, 1, "ZZREASON-B2 back pain", "Low", TYPE_B);
            e.referralService().createReferral(p2, james, null, 1, "ZZREASON-C no appointment", "Low", TYPE_C);

            Appointment a1 = book(e, p1, slot(e, 701, 1, "2026-11-01T15:00", "2026-11-01T15:30"), 1, null);
            Appointment a2 = book(e, p1, slot(e, 702, 1, "2026-11-09T09:00", "2026-11-09T09:30"), 2, ra1);
            Appointment a3 = book(e, p2, slot(e, 703, 1, "2026-11-09T10:00", "2026-11-09T10:30"), 1, null);
            Appointment a4 = book(e, p1, slot(e, 704, 1, "2026-11-16T09:00", "2026-11-16T09:30"), 1, null);
            Appointment a5 = book(e, p2, slot(e, 705, 1, "2026-11-20T09:00", "2026-11-20T09:30"), 2, rb1);
            Appointment a6 = book(e, p2, slot(e, 706, 2, "2026-11-12T10:00", "2026-11-12T10:30"), 1, null);
            Appointment a7 = book(e, p3, slot(e, 707, 2, "2026-11-13T10:00", "2026-11-13T10:30"), 2, ra2);
            Appointment a8 = book(e, p3, slot(e, 708, 2, "2026-11-14T10:00", "2026-11-14T10:30"), 1, ra2);
            Appointment a9 = book(e, p3, slot(e, 709, 1, "2026-11-23T09:00", "2026-11-23T09:30"), 1, rb2);
            Appointment a10 = book(e, p1, slot(e, 710, 2, "2026-11-24T09:00", "2026-11-24T09:30"), 2, null);
            e.appointments().updateStatus(a4.appointmentId(), "Cancelled");
            e.appointments().updateStatus(a8.appointmentId(), "Cancelled");
            e.appointments().updateStatus(a9.appointmentId(), "Completed");
            e.appointments().updateStatus(a10.appointmentId(), "Arrived");
            // A real consultation holds confidential clinical text; its appointment is a1 (today).
            e.appointments().registerArrival(a1.appointmentId());
            e.consultations().startConsultation(a1.appointmentId(), 1);
            e.consultations().recordClinicalInformation("ZZOBS elevated pressure", "ZZDIAG hypertension stage two",
                    "ZZTREAT reduce salt", "ZZFOLLOW return in a month");
            e.consultations().endConsultation("ZZNOTE prefers morning visits");

            var service = new AppointmentExportService(e.appointmentRepo(), new ICalendar4jGateway());
            var ui = new AppointmentExportInterface(new AppointmentExportController(service, e.patients(),
                    e.availability(), e.referrals(), CLOCK));

            // E1: selection
            check("E1", "by professional Grace: exactly her non-cancelled appointments", () -> {
                CalendarFile f = ui.selectProfessional(1, null);
                exports.add(new Export("professional Grace", f, List.of(a1, a2, a3, a5, a9), true));
                sameAppointments(f, a1, a2, a3, a5, a9);
            });
            check("E1", "by professional James: exactly his non-cancelled appointments", () -> {
                CalendarFile f = ui.selectProfessional(2, null);
                exports.add(new Export("professional James", f, List.of(a6, a7, a10), true));
                sameAppointments(f, a6, a7, a10);
            });
            check("E1", "by professional without appointments is an error, not an empty file", () ->
                    expectMessage("no appointments found from 2026-11-01", () -> ui.selectProfessional(3, null)));
            check("E1", "by patient 1: exactly the patient's appointments", () -> {
                CalendarFile f = ui.selectPatient(1, null);
                exports.add(new Export("patient 1", f, List.of(a1, a2, a10), false));
                sameAppointments(f, a1, a2, a10);
            });
            check("E1", "by patient 2: appointments with both professionals", () -> {
                CalendarFile f = ui.selectPatient(2, null);
                exports.add(new Export("patient 2", f, List.of(a3, a5, a6), false));
                sameAppointments(f, a3, a5, a6);
            });
            check("E1", "by patient 3: exactly the patient's non-cancelled appointments", () -> {
                CalendarFile f = ui.selectPatient(3, null);
                exports.add(new Export("patient 3", f, List.of(a7, a9), false));
                sameAppointments(f, a7, a9);
            });
            check("E1", "by referral type A: exactly the appointments linked to a referral of that type", () -> {
                CalendarFile f = ui.selectReferralType(TYPE_A, null);
                exports.add(new Export("referral type A", f, List.of(a2, a7), false));
                sameAppointments(f, a2, a7);
            });
            check("E1", "by referral type B: exactly the appointments linked to a referral of that type", () -> {
                CalendarFile f = ui.selectReferralType(TYPE_B, null);
                exports.add(new Export("referral type B", f, List.of(a5, a9), false));
                sameAppointments(f, a5, a9);
            });
            check("E1", "referral type with a referral but no appointment gives the no-appointments error", () ->
                    expectMessage("no appointments found from 2026-11-01", () -> ui.selectReferralType(TYPE_C, null)));
            check("E1", "type selection ignores appointments without any referral", () ->
                    require(parseEvents(ui.selectReferralType(TYPE_A, null).content()).stream()
                            .noneMatch(ev -> ev.start().equals(a1.startTime())), "unlinked appointment exported"));
            check("E1", "selection is by exact referral type (a prefix does not match)", () ->
                    expectMessage("no referral of that type", () -> ui.selectReferralType("Cardiology", null)));

            // E2: current date vs start date (selection side, the exact boundaries are in the next block)
            check("E2", "null start date uses the clock date (2026-11-01): today's 15:00 appointment included", () -> {
                var starts = parseEvents(ui.selectProfessional(1, null).content()).stream()
                        .map(Ev::start).toList();
                require(starts.contains(t("2026-11-01T15:00")), "today's appointment missing");
            });
            check("E2", "explicit start 2026-11-10 drops the earlier appointments", () ->
                    sameAppointments(ui.selectProfessional(1, LocalDate.of(2026, 11, 10)), a5, a9));
            check("E2", "explicit start 2026-11-23 keeps an appointment on that exact date", () ->
                    sameAppointments(ui.selectProfessional(1, LocalDate.of(2026, 11, 23)), a9));
            check("E2", "explicit start the day after the last appointment gives the no-appointments error", () ->
                    expectMessage("no appointments found from 2026-11-24",
                            () -> ui.selectProfessional(1, LocalDate.of(2026, 11, 24))));
            check("E2", "explicit start before the clock date also works (appointments from that date on)", () ->
                    sameAppointments(ui.selectProfessional(1, LocalDate.of(2026, 10, 1)), a1, a2, a3, a5, a9));
            check("E2", "a start date applies to patient and referral type selections too", () -> {
                sameAppointments(ui.selectPatient(1, LocalDate.of(2026, 11, 10)), a10);
                sameAppointments(ui.selectReferralType(TYPE_A, LocalDate.of(2026, 11, 10)), a7);
            });

            // E3: statuses
            check("E3", "Cancelled excluded for professional selection (a4 on 2026-11-16, a8 on 2026-11-14)", () -> {
                String text = ui.selectProfessional(1, null).content() + ui.selectProfessional(2, null).content();
                require(!text.contains("20261116T") && !text.contains("20261114T"), "cancelled exported");
            });
            check("E3", "Cancelled excluded for patient selection", () -> {
                require(!ui.selectPatient(1, null).content().contains("20261116T"), "patient 1 cancelled exported");
                require(!ui.selectPatient(3, null).content().contains("20261114T"), "patient 3 cancelled exported");
            });
            check("E3", "Cancelled excluded for referral type selection", () ->
                    require(!ui.selectReferralType(TYPE_A, null).content().contains("20261114T"), "cancelled exported"));
            check("E3", "an appointment that is only Cancelled leaves nothing to export", () -> {
                Env solo = Env.open(dir.resolve("solo.db"));
                solo.availability().loadClinicLocations(dir.resolve("locations.csv"));
                solo.patients().loadPatients(dir.resolve("patients.csv"));
                solo.appointments().loadMedicalServices(dir.resolve("services.csv"));
                solo.availability().importAvailability(dir.resolve("availability.csv"), 1);
                Appointment only = book(solo, solo.patients().identifyPatient(1),
                        slot(solo, 800, 1, "2026-12-01T09:00", "2026-12-01T09:30"), 1, null);
                solo.appointments().updateStatus(only.appointmentId(), "Cancelled");
                var soloUi = new AppointmentExportInterface(new AppointmentExportController(
                        new AppointmentExportService(solo.appointmentRepo(), new ICalendar4jGateway()),
                        solo.patients(), solo.availability(), solo.referrals(), CLOCK));
                expectError("no appointments found from", () -> soloUi.selectProfessional(1, null));
                expectError("no appointments found from", () -> soloUi.selectPatient(1, null));
            });
            check("E3", "spec says only Cancelled is excluded: Completed (a9) is exported (code matches spec)", () ->
                    require(parseEvents(ui.selectProfessional(1, null).content()).stream()
                            .anyMatch(ev -> ev.start().equals(a9.startTime())), "completed appointment excluded"));
            check("E3", "spec says only Cancelled is excluded: Arrived (a10) is exported (code matches spec)", () ->
                    require(parseEvents(ui.selectProfessional(2, null).content()).stream()
                            .anyMatch(ev -> ev.start().equals(a10.startTime())), "arrived appointment excluded"));
            check("E3", "spec says only Cancelled is excluded: Completed a1 with a clinical record is exported", () ->
                    require(parseEvents(ui.selectPatient(1, null).content()).stream()
                            .anyMatch(ev -> ev.start().equals(a1.startTime())), "a1 excluded"));

            // E4: errors
            check("E4", "unknown professional: \"professional not found\"", () ->
                    expectMessage("professional not found", () -> ui.selectProfessional(99, null)));
            check("E4", "unknown patient: \"patient not found\"", () ->
                    expectMessage("patient not found", () -> ui.selectPatient(99, null)));
            check("E4", "unknown referral type: \"no referral of that type\"", () ->
                    expectMessage("no referral of that type", () -> ui.selectReferralType("Nope", null)));
            check("E4", "blank referral type: \"no referral of that type\"", () ->
                    expectMessage("no referral of that type", () -> ui.selectReferralType("  ", null)));
            check("E4", "null referral type: \"no referral of that type\"", () ->
                    expectMessage("no referral of that type", () -> ui.selectReferralType(null, null)));
            check("E4", "professional id 0 and negative ids are refused, an unused id is not found", () -> {
                expectError("IDs must be positive integers", () -> ui.selectProfessional(0, null));
                expectError("IDs must be positive integers", () -> ui.selectPatient(-1, null));
                expectMessage("professional not found", () -> ui.selectProfessional(4, null));
            });
            check("E4", "no matches: \"no appointments found from 2030-01-01\"", () ->
                    expectMessage("no appointments found from 2030-01-01",
                            () -> ui.selectProfessional(1, LocalDate.of(2030, 1, 1))));
            check("E4", "no matches for a patient without appointments, date is the clock date", () ->
                    expectMessage("no appointments found from 2026-11-01", () -> ui.selectPatient(4, null)));
            check("E4", "a failed selection leaves nothing to download", () -> {
                ui.selectPatient(1, null);
                expectError("no appointments found", () -> ui.selectPatient(4, null));
                expectError("Select appointments to export first", () -> ui.downloadCalendar(dir.resolve("none")));
            });
            check("E4", "download before any selection is refused", () -> {
                var fresh = new AppointmentExportInterface(new AppointmentExportController(service, e.patients(),
                        e.availability(), e.referrals(), CLOCK));
                expectError("Select appointments to export first", () -> fresh.downloadCalendar(dir.resolve("none")));
            });
            check("E4", "criteria reject an unknown selection type and a missing start date", () -> {
                expectError("selection must be", () -> new AppointmentExportCriteria("Room", 1, null, LocalDate.now(CLOCK)));
                expectError("a start date is required", () ->
                        new AppointmentExportCriteria(AppointmentExportCriteria.PATIENT, 1, null, null));
            });

            // E5: confidentiality
            var secrets = new ArrayList<String>();
            for (Patient patient : e.patients().patients()) {
                secrets.addAll(List.of(patient.firstName(), patient.lastName(), patient.phoneNumber(),
                        patient.insuranceNumber(), patient.dateOfBirth().toString(),
                        patient.dateOfBirth().toString().replace("-", "")));
            }
            secrets.addAll(List.of("ZZOBS", "ZZDIAG", "ZZTREAT", "ZZFOLLOW", "ZZNOTE", "ZZREASON", "hypertension",
                    "elevated pressure", "reduce salt", "chest pain", "palpitations", "syncope", "knee pain",
                    "back pain", "RAMQ"));
            check("E5", "at least seven exports were produced to scan", () ->
                    require(exports.size() >= 7, "only " + exports.size() + " exports"));
            for (var export : exports) {
                check("E5", "no patient, clinical or referral data in the export: " + export.label(), () -> {
                    String text = unfold(export.file().content()).lines().filter(l -> !l.startsWith("UID"))
                            .collect(Collectors.joining("\n")).toLowerCase(Locale.ROOT);
                    var leaked = secrets.stream().filter(s -> text.contains(s.toLowerCase(Locale.ROOT))).toList();
                    require(leaked.isEmpty(), "leaked " + leaked);
                });
                check("E5", "no LOCATION, ATTENDEE or DESCRIPTION line: " + export.label(), () ->
                        require(!Pattern.compile("(?m)^(LOCATION|ATTENDEE|DESCRIPTION|ORGANIZER|COMMENT)[;:]")
                                .matcher(unfold(export.file().content())).find(), "forbidden property found"));
                check("E5", "SUMMARY is only a medical service name: " + export.label(), () -> {
                    var names = e.appointments().medicalServices().stream().map(MedicalService::name).toList();
                    for (Ev ev : parseEvents(export.file().content())) {
                        require(names.contains(ev.summary()), "summary \"" + ev.summary() + "\"");
                    }
                });
                if (export.professionalCalendar()) {
                    check("E5", "professional calendar contains no patient name: " + export.label(), () -> {
                        String text = unfold(export.file().content()).toLowerCase(Locale.ROOT);
                        for (Patient patient : e.patients().patients()) {
                            require(!text.contains(patient.firstName().toLowerCase(Locale.ROOT))
                                    && !text.contains(patient.lastName().toLowerCase(Locale.ROOT)),
                                    "patient name " + patient.lastName() + " found");
                        }
                    });
                }
            }
            check("E5", "the file name carries no patient name either", () -> {
                for (var export : exports) {
                    String name = export.file().fileName().toLowerCase(Locale.ROOT);
                    for (Patient patient : e.patients().patients()) {
                        require(!name.contains(patient.lastName().toLowerCase(Locale.ROOT)), name);
                    }
                }
            });
            check("E5", "the toSafeCalendarEvents output does not depend on the selection type", () -> {
                var all = e.appointmentRepo().findAll();
                requireEquals(service.toSafeCalendarEvents(all, AppointmentExportCriteria.PROFESSIONAL),
                        service.toSafeCalendarEvents(all, AppointmentExportCriteria.PATIENT), "events");
            });

            // E6: format
            check("E6", "calendar files were produced for the format checks", () ->
                    require(!exports.isEmpty(), "no exports"));
            for (var export : exports) {
                CalendarFile f = export.file();
                check("E6", "file name ends .ics and content type is text/calendar: " + export.label(), () -> {
                    require(f.fileName().endsWith(".ics"), "file name " + f.fileName());
                    requireEquals("text/calendar", f.contentType(), "content type");
                });
                check("E6", "parses with iCal4j CalendarBuilder and has VERSION:2.0 and PRODID: " + export.label(), () -> {
                    var calendar = new CalendarBuilder().build(new StringReader(f.content()));
                    List<VEvent> parsed = calendar.getComponents(Component.VEVENT);
                    requireEquals(export.expected().size(), parsed.size(), "parsed VEVENT count");
                    String text = f.content();
                    require(text.startsWith("BEGIN:VCALENDAR") && text.stripTrailing().endsWith("END:VCALENDAR"),
                            "VCALENDAR envelope");
                    require(text.contains("VERSION:2.0"), "VERSION:2.0");
                    require(text.contains("PRODID:"), "PRODID");
                });
                check("E6", "VEVENT count equals the number of appointments and BEGIN/END balance: " + export.label(), () -> {
                    String text = f.content();
                    requireEquals(export.expected().size(), text.split("BEGIN:VEVENT", -1).length - 1, "BEGIN:VEVENT");
                    requireEquals(export.expected().size(), text.split("END:VEVENT", -1).length - 1, "END:VEVENT");
                });
                check("E6", "every VEVENT has DTSTART < DTEND, SUMMARY and UID; UIDs unique: " + export.label(), () -> {
                    var events = parseEvents(f.content());
                    var uids = new HashSet<String>();
                    for (Ev ev : events) {
                        require(ev.start() != null && ev.end() != null, "missing DTSTART/DTEND");
                        require(ev.start().isBefore(ev.end()), "DTSTART not before DTEND");
                        require(ev.summary() != null && !ev.summary().isBlank(), "missing SUMMARY");
                        require(ev.uid() != null && !ev.uid().isBlank(), "missing UID");
                        require(uids.add(ev.uid()), "duplicate UID " + ev.uid());
                    }
                });
                check("E6", "DTSTART/DTEND equal the appointment times: " + export.label(), () ->
                        requireEquals(intervals(export.expected()), new TreeSet<>(parseEvents(f.content()).stream()
                                .map(ev -> ev.start() + "/" + ev.end()).toList()), "intervals"));
            }
            check("E6", "UIDs are unique across two exports of the same selection", () -> {
                var first = parseEvents(ui.selectProfessional(1, null).content()).stream().map(Ev::uid).toList();
                var second = parseEvents(ui.selectProfessional(1, null).content()).stream().map(Ev::uid).toList();
                require(first.stream().noneMatch(second::contains), "UID reused between exports");
            });
            check("E6", "events are in start-time order", () -> {
                var starts = parseEvents(ui.selectProfessional(1, null).content()).stream().map(Ev::start).toList();
                requireEquals(starts.stream().sorted().toList(), starts, "event order");
            });
            check("E6", "downloadCalendar writes a .ics file whose bytes equal the content (UTF-8)", () -> {
                CalendarFile f = ui.selectPatient(1, null);
                Path written = ui.downloadCalendar(dir.resolve("out").resolve("nested"));
                require(written.getFileName().toString().endsWith(".ics"), "extension");
                require(Files.isRegularFile(written), "not a regular file");
                require(Arrays.equals(f.content().getBytes(StandardCharsets.UTF_8), Files.readAllBytes(written)),
                        "bytes differ");
                requireEquals(f.fileName(), written.getFileName().toString(), "file name");
            });
            check("E6", "file names differ per selection and are file-system safe", () -> {
                var names = exports.stream().map(x -> x.file().fileName()).collect(Collectors.toSet());
                require(names.size() >= 6, "names " + names);
                for (String name : names) {
                    require(name.matches("[a-z0-9-]+\\.ics"), "unsafe name " + name);
                }
            });

            // E7: gateway
            check("E7", "only ICalendar4jGateway.java mentions net.fortuna in src", () -> {
                var holders = new ArrayList<String>();
                readSources().forEach((name, text) -> {
                    if (text.contains("net.fortuna")) {
                        holders.add(name);
                    }
                });
                requireEquals(List.of("ICalendar4jGateway.java"), holders, "files mentioning net.fortuna");
            });
            check("E7", "ICalendar4jGateway implements ICalendarGateway", () ->
                    require(ICalendarGateway.class.isAssignableFrom(ICalendar4jGateway.class), "not an implementation"));
            check("E7", "CalendarExportEvent has exactly summary, start and end (3 record components)", () -> {
                RecordComponent[] components = CalendarExportEvent.class.getRecordComponents();
                requireEquals(List.of("summary", "startTime", "endTime"),
                        Arrays.stream(components).map(RecordComponent::getName).toList(), "components");
                requireEquals(List.of(String.class, LocalDateTime.class, LocalDateTime.class),
                        Arrays.stream(components).map(RecordComponent::getType).toList(), "types");
            });
            check("E7", "ICalendarGateway.createCalendar takes only CalendarExportEvent objects", () -> {
                var method = ICalendarGateway.class.getMethod("createCalendar", List.class);
                require(method.getGenericParameterTypes()[0].getTypeName().contains("CalendarExportEvent"),
                        method.getGenericParameterTypes()[0].getTypeName());
                requireEquals(1, ICalendarGateway.class.getDeclaredMethods().length, "gateway methods");
            });
            check("E7", "AppointmentExportService works with a fake gateway and only hands it CalendarExportEvent", () -> {
                var received = new ArrayList<List<CalendarExportEvent>>();
                ICalendarGateway fake = events -> {
                    received.add(events);
                    return new CalendarFile("ignored.ics", "text/x-fake", "FAKE-CALENDAR " + events.size());
                };
                var fakeService = new AppointmentExportService(e.appointmentRepo(), fake);
                var criteria = new AppointmentExportCriteria(AppointmentExportCriteria.PROFESSIONAL, 1, null,
                        LocalDate.of(2026, 11, 1));
                CalendarFile result = fakeService.exportAppointments(criteria);
                requireEquals("FAKE-CALENDAR 5", result.content(), "content from the fake");
                requireEquals("text/x-fake", result.contentType(), "content type from the fake");
                requireEquals("appointments-professional-1.ics", result.fileName(), "file name set by the service");
                requireEquals(1, received.size(), "gateway calls");
                for (Object event : received.get(0)) {
                    require(event instanceof CalendarExportEvent, "not a CalendarExportEvent: " + event.getClass());
                }
                requireEquals(5, received.get(0).size(), "events");
            });
            check("E7", "the fake gateway receives only the service name, start and end of each appointment", () -> {
                var received = new ArrayList<CalendarExportEvent>();
                ICalendarGateway fake = events -> {
                    received.addAll(events);
                    return new CalendarFile("x.ics", "text/x-fake", "FAKE");
                };
                var fakeUi = new AppointmentExportInterface(new AppointmentExportController(
                        new AppointmentExportService(e.appointmentRepo(), fake), e.patients(), e.availability(),
                        e.referrals(), CLOCK));
                fakeUi.selectPatient(2, null);
                var expected = List.of(a3, a6, a5);
                requireEquals(expected.size(), received.size(), "events");
                for (int i = 0; i < expected.size(); i++) {
                    requireEquals(expected.get(i).medicalService().name(), received.get(i).summary(), "summary");
                    requireEquals(expected.get(i).startTime(), received.get(i).startTime(), "start");
                    requireEquals(expected.get(i).endTime(), received.get(i).endTime(), "end");
                }
            });
            check("E7", "with the fake gateway the no-match error is still raised before the gateway is called", () -> {
                var calls = new int[1];
                ICalendarGateway fake = events -> {
                    calls[0]++;
                    return new CalendarFile("x.ics", "text/x-fake", "FAKE");
                };
                var fakeService = new AppointmentExportService(e.appointmentRepo(), fake);
                expectError("no appointments found from 2030-01-01", () -> fakeService.exportAppointments(
                        new AppointmentExportCriteria(AppointmentExportCriteria.PATIENT, 4, null, LocalDate.of(2030, 1, 1))));
                requireEquals(0, calls[0], "gateway calls");
            });

            // E2 exact boundaries in a database of their own.
            Env b = Env.open(dir.resolve("boundary.db"));
            b.availability().loadClinicLocations(dir.resolve("locations.csv"));
            b.patients().loadPatients(dir.resolve("patients.csv"));
            b.appointments().loadMedicalServices(dir.resolve("services.csv"));
            b.availability().importAvailability(dir.resolve("availability.csv"), 1);
            Patient bp = b.patients().identifyPatient(1);
            HealthcareProfessional bg = b.availability().findProfessional(1);
            record Planned(String name, String start, String end) {}
            var planned = List.of(
                    new Planned("b1", "2026-10-31T23:59", "2026-11-01T00:29"),
                    new Planned("b2", "2026-11-01T00:00", "2026-11-01T00:30"),
                    new Planned("b3", "2026-11-01T23:59", "2026-11-02T00:29"),
                    new Planned("b4", "2026-11-10T00:00", "2026-11-10T00:30"),
                    new Planned("b5", "2026-11-09T23:59", "2026-11-10T00:29"),
                    new Planned("b6", "2026-11-20T09:00", "2026-11-20T09:30"));
            var byName = new LinkedHashMap<String, Appointment>();
            int next = 1;
            for (Planned p : planned) {
                Schedule s = slot(b, 900 + next, 1, p.start(), p.end());
                var request = new AppointmentRequest(next, t("2026-10-01T08:00"), "Approved", bp);
                var appointment = new Appointment(next, s.startTime(), s.endTime(), "Confirmed", bp, bg,
                        s.location(), b.services().findById(1), request, null);
                b.appointmentRepo().save(appointment);
                byName.put(p.name(), appointment);
                next++;
            }
            var boundaryUi = new AppointmentExportInterface(new AppointmentExportController(
                    new AppointmentExportService(b.appointmentRepo(), new ICalendar4jGateway()), b.patients(),
                    b.availability(), b.referrals(), CLOCK));
            Appointment b1 = byName.get("b1");
            Appointment b2 = byName.get("b2");
            Appointment b3 = byName.get("b3");
            Appointment b4 = byName.get("b4");
            Appointment b5 = byName.get("b5");
            Appointment b6 = byName.get("b6");
            check("E2", "null start: appointment at 00:00 on the clock date included, 23:59 the day before excluded",
                    () -> sameAppointments(boundaryUi.selectProfessional(1, null), b2, b3, b4, b5, b6));
            check("E2", "explicit 2026-11-10: appointment at exactly 00:00 included, 23:59 the day before excluded",
                    () -> sameAppointments(boundaryUi.selectProfessional(1, LocalDate.of(2026, 11, 10)), b4, b6));
            check("E2", "explicit 2026-11-09: appointment starting 23:59 that day included, 23:59 on 11-01 excluded",
                    () -> sameAppointments(boundaryUi.selectProfessional(1, LocalDate.of(2026, 11, 9)), b5, b4, b6));
            check("E2", "explicit 2026-10-31: everything from that date included (23:59 start)",
                    () -> sameAppointments(boundaryUi.selectProfessional(1, LocalDate.of(2026, 10, 31)),
                            b1, b2, b3, b4, b5, b6));
            check("E2", "explicit 2026-11-20 keeps only the appointment of that date", () ->
                    sameAppointments(boundaryUi.selectProfessional(1, LocalDate.of(2026, 11, 20)), b6));
            check("E2", "explicit 2026-11-21 leaves nothing", () ->
                    expectMessage("no appointments found from 2026-11-21",
                            () -> boundaryUi.selectProfessional(1, LocalDate.of(2026, 11, 21))));
            check("E2", "an explicit later date excludes the clock-date appointments that the default includes", () -> {
                int byDefault = parseEvents(boundaryUi.selectProfessional(1, null).content()).size();
                int later = parseEvents(boundaryUi.selectProfessional(1, LocalDate.of(2026, 11, 2)).content()).size();
                require(later < byDefault, "default " + byDefault + " later " + later);
            });
        });
    }

    // ================================================================== [X] external systems

    private static void externalSystems() {
        check("X1", "no class, record, interface or enum declared in src is named Payment/Invoice/Prescription/Medication",
                () -> {
                    var offenders = new ArrayList<String>();
                    var declaration = Pattern.compile("\\b(class|record|interface|enum)\\s+(\\w+)");
                    readSources().forEach((file, text) -> {
                        var m = declaration.matcher(text);
                        while (m.find()) {
                            if (m.group(2).toLowerCase(Locale.ROOT).matches(".*(payment|invoice|prescription|medication).*")) {
                                offenders.add(file + ":" + m.group(2));
                            }
                        }
                    });
                    require(offenders.isEmpty(), "declarations " + offenders);
                });
        check("X1", "no source or class file name in src contains Payment/Invoice/Prescription/Medication", () -> {
            try (Stream<Path> files = Files.walk(Path.of("src"))) {
                var offenders = files.map(p -> p.getFileName().toString().toLowerCase(Locale.ROOT))
                        .filter(n -> n.matches(".*(payment|invoice|prescription|medication).*")).toList();
                require(offenders.isEmpty(), "files " + offenders);
            }
        });
        check("X1", "schema.sql has no payment, invoice, prescription or medication table or column", () -> {
            String schema = read("db", "schema.sql").toLowerCase(Locale.ROOT);
            require(schema.contains("create table"), "schema unreadable");
            require(!schema.matches("(?s).*(payment|invoice|prescription|medication).*"), "forbidden word in schema");
        });
        check("X1", "the live database has no such table either", () -> {
            Path dir = Files.createTempDirectory("soen342-verify-x1-");
            try {
                Env e = Env.open(dir.resolve("clinic.db"));
                requireEquals(0, sqlInt(e, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND "
                        + "(name LIKE '%payment%' OR name LIKE '%invoice%' OR name LIKE '%prescription%'"
                        + " OR name LIKE '%medication%')"), "forbidden tables");
                requireEquals(0, sqlInt(e, "SELECT COUNT(*) FROM pragma_table_info('clinical_record') WHERE name LIKE"
                        + " '%prescription%' OR name LIKE '%payment%' OR name LIKE '%invoice%'"), "forbidden columns");
                requireEquals(1, sqlInt(e, "SELECT COUNT(*) FROM pragma_table_info('clinical_record')"
                        + " WHERE name = 'additional_notes'"), "additional_notes column");
            } finally {
                deleteTree(dir);
            }
        });
        check("X1", "the guideline replacement exists: ClinicalRecord.additionalNotes", () ->
                require(Arrays.stream(ClinicalRecord.class.getRecordComponents())
                        .anyMatch(c -> c.getName().equals("additionalNotes") && c.getType() == String.class),
                        "no additionalNotes component"));

        inTempDir("X2", IterationIIIVerification::consultationFlow);
    }

    private static void consultationFlow(Path dir) throws Exception {
        Env e = seeded(dir);
        Patient p1 = e.patients().identifyPatient(1);
        Patient p2 = e.patients().identifyPatient(2);
        int baseId = 1000;
        Appointment future = book(e, p1, slot(e, baseId++, 1, "2026-11-09T09:00", "2026-11-09T09:30"), 1, null);
        Appointment cancelled = book(e, p1, slot(e, baseId++, 1, "2026-11-01T09:30", "2026-11-01T10:00"), 1, null);
        e.appointments().updateStatus(cancelled.appointmentId(), "Cancelled");
        Appointment tomorrow = book(e, p1, slot(e, baseId++, 1, "2026-11-02T00:00", "2026-11-02T00:30"), 1, null);
        Appointment late = book(e, p1, slot(e, baseId++, 1, "2026-11-01T23:30", "2026-11-01T23:59"), 1, null);
        Appointment rescheduled = book(e, p1, slot(e, baseId++, 1, "2026-11-01T10:00", "2026-11-01T10:30"), 1, null);
        e.appointments().updateStatus(rescheduled.appointmentId(), "Rescheduled");
        Appointment completed = book(e, p1, slot(e, baseId++, 1, "2026-11-01T10:30", "2026-11-01T11:00"), 1, null);
        e.appointments().updateStatus(completed.appointmentId(), "Completed");
        Appointment plain = book(e, p2, slot(e, baseId++, 1, "2026-11-01T11:00", "2026-11-01T11:30"), 1, null);

        check("X2", "arrival: unknown appointment rejected", () ->
                expectMessage("appointment not found", () -> e.appointments().registerArrival(9999)));
        check("X2", "arrival: appointment on another day rejected", () ->
                expectMessage("no appointment scheduled today", () -> e.appointments().registerArrival(future.appointmentId())));
        check("X2", "arrival: appointment starting at 00:00 tomorrow rejected (boundary)", () ->
                expectMessage("no appointment scheduled today", () -> e.appointments().registerArrival(tomorrow.appointmentId())));
        check("X2", "arrival: cancelled appointment today rejected", () ->
                expectMessage("appointment is cancelled", () -> e.appointments().registerArrival(cancelled.appointmentId())));
        check("X2", "arrival: a Completed appointment cannot be marked arrived", () ->
                expectMessage("appointment cannot be marked as arrived",
                        () -> e.appointments().registerArrival(completed.appointmentId())));
        check("X2", "arrival: another patient's appointment rejected", () ->
                expectMessage("appointment does not match this patient",
                        () -> e.appointments().registerArrival(plain.appointmentId(), p1.patientId())));
        check("X2", "arrival: a rejected arrival leaves the status unchanged", () ->
                requireEquals("Confirmed", e.appointments().findAppointment(future.appointmentId()).status(), "status"));
        check("X2", "arrival: Rescheduled today becomes Arrived", () ->
                requireEquals("Arrived", e.appointments().registerArrival(rescheduled.appointmentId()).status(), "status"));
        check("X2", "arrival: 23:30 today (last hour of the day) accepted (boundary)", () ->
                requireEquals("Arrived", e.appointments().registerArrival(late.appointmentId()).status(), "status"));
        check("X2", "arrival: registering twice rejected", () ->
                expectMessage("arrival already registered", () -> e.appointments().registerArrival(rescheduled.appointmentId())));
        check("X2", "start: patient must have arrived", () ->
                expectMessage("patient has not arrived for this appointment",
                        () -> e.consultations().startConsultation(plain.appointmentId(), 1)));
        check("X2", "start: only the appointment's professional may start", () -> {
            e.appointments().registerArrival(plain.appointmentId());
            expectMessage("appointment does not belong to this professional",
                    () -> e.consultations().startConsultation(plain.appointmentId(), 2));
        });
        check("X2", "record and end need a consultation in progress", () -> {
            expectMessage("no consultation in progress", () -> e.consultations().recordClinicalInformation("o", "d", "t", "f"));
            expectMessage("no consultation in progress", () -> e.consultations().endConsultation("n"));
        });

        record NoteCase(String label, String input, String stored) {}
        var longNote = new StringBuilder("N");
        for (int i = 0; longNote.length() < 1999; i++) {
            longNote.append(i % 17 == 16 ? ' ' : (char) ('a' + i % 26));
        }
        longNote.append('x');
        String longText = longNote.toString();
        require(longText.length() == 2000, "test text length " + longText.length());
        var cases = List.of(
                new NoteCase("blank string", "", ""),
                new NoteCase("null", null, ""),
                new NoteCase("only spaces", "   ", ""),
                new NoteCase("multi-line", "Line one\nLine two\n\nLine four: done", "Line one\nLine two\n\nLine four: done"),
                new NoteCase("commas, quotes, semicolons", "He said \"ok\", then 'left'; back\\slash 100% _x_",
                        "He said \"ok\", then 'left'; back\\slash 100% _x_"),
                new NoteCase("accents", "Évaluation très satisfaisante, suivi à Montréal — ñ ü ç",
                        "Évaluation très satisfaisante, suivi à Montréal — ñ ü ç"),
                new NoteCase("SQL-like text", "x'); DROP TABLE clinical_record; --", "x'); DROP TABLE clinical_record; --"),
                new NoteCase("2,000 characters", longText, longText));
        var finished = new LinkedHashMap<NoteCase, int[]>();
        int minute = 0;
        for (NoteCase noteCase : cases) {
            String start = String.format("2026-11-01T%02d:%02d", 12 + minute / 60, minute % 60);
            String end = String.format("2026-11-01T%02d:%02d", 12 + (minute + 5) / 60, (minute + 5) % 60);
            minute += 5;
            Patient patient = minute % 2 == 0 ? p1 : p2;
            Appointment appointment = book(e, patient, slot(e, baseId++, 1, start, end), 1, null);
            check("X2", "flow with " + noteCase.label() + ": arrival, start, record, end(notes) -> Completed", () -> {
                e.appointments().registerArrival(appointment.appointmentId(), patient.patientId());
                Consultation consultation = e.consultations().startConsultation(appointment.appointmentId(), 1);
                requireEquals("Arrived", e.appointments().findAppointment(appointment.appointmentId()).status(),
                        "status during the consultation");
                ClinicalRecord record = e.consultations().recordClinicalInformation("observations", "diagnosis",
                        "treatment", "follow-up");
                require(record.additionalNotes() == null, "notes should be empty before closing");
                Consultation done = e.consultations().endConsultation(noteCase.input());
                requireEquals("Completed", done.appointment().status(), "status after closing");
                finished.put(noteCase, new int[] {appointment.appointmentId(), consultation.consultationId()});
            });
        }
        check("X2", "consultation closed: a second endConsultation and a second start are rejected", () -> {
            int[] ids = finished.values().iterator().next();
            expectMessage("no consultation in progress", () -> e.consultations().endConsultation("again"));
            expectMessage("patient has not arrived for this appointment",
                    () -> e.consultations().startConsultation(ids[0], 1));
        });
        check("X2", "ending without recording clinical information is rejected", () -> {
            Appointment extra = book(e, p2, slot(e, 1999, 1, "2026-11-01T14:00", "2026-11-01T14:30"), 1, null);
            e.appointments().registerArrival(extra.appointmentId());
            e.consultations().startConsultation(extra.appointmentId(), 1);
            expectError("record the clinical information before ending the consultation",
                    () -> e.consultations().endConsultation("too early"));
            e.consultations().recordClinicalInformation("o", "d", "t", "f");
            expectError("already recorded", () -> e.consultations().recordClinicalInformation("o2", "d2", "t2", "f2"));
            e.consultations().endConsultation("closing");
        });

        Env fresh = Env.open(e.db());
        for (var entry : finished.entrySet()) {
            NoteCase noteCase = entry.getKey();
            int[] ids = entry.getValue();
            check("X2", "new session reads the additional notes back identical: " + noteCase.label(), () -> {
                ClinicalRecord stored = fresh.consultationRepo().findClinicalRecordByConsultation(ids[1]);
                require(stored != null, "clinical record missing");
                requireEquals(noteCase.stored(), stored.additionalNotes(), "additional notes");
                requireEquals("observations", stored.observations(), "observations kept");
                requireEquals("Completed", fresh.appointments().findAppointment(ids[0]).status(), "stored status");
            });
        }
        check("X2", "the 2,000-character note is stored in full in the database", () ->
                requireEquals(2000, sqlInt(fresh, "SELECT LENGTH(additional_notes) FROM clinical_record"
                        + " WHERE consultation_id = " + finished.get(cases.get(7))[1]), "stored length"));
        check("X2", "the clinical_record table survived the SQL-like note", () ->
                require(sqlInt(fresh, "SELECT COUNT(*) FROM clinical_record") >= cases.size(), "rows lost"));
    }

    // ================================================================== [D] deliverables

    private static void deliverables() {
        List<String> files = List.of("docs/Use_Case_Model/Use_Case_Model.md",
                "docs/UML_Class_Diagram/UML_Class_Diagram_Final.md", "docs/UML_Data_Model/System_Data_Model.md",
                "docs/System_Sequence_diagram/11_Calendar_Export_System_Diagram.md",
                "docs/OCL_expression/OCL_expression.md", "README.md");
        for (String file : files) {
            check("D1", file + " exists and is not empty", () -> {
                Path path = Path.of(file);
                require(Files.isRegularFile(path), "missing");
                require(!Files.readString(path, StandardCharsets.UTF_8).isBlank(), "empty");
            });
        }
        check("D2", "class diagram III mentions ICalendarGateway, ICalendar4jGateway, AppointmentExportService, DataSource and DataMapper",
                () -> {
                    String diagram = read("docs", "UML_Class_Diagram", "UML_Class_Diagram_Final.md");
                    for (String name : List.of("ICalendarGateway", "ICalendar4jGateway", "AppointmentExportService",
                            "DataSource", "DataMapper")) {
                        require(diagram.contains(name), "missing " + name);
                    }
                });
        check("D2", "class diagram III mentions every *Repository class that exists in src", () -> {
            String diagram = read("docs", "UML_Class_Diagram", "UML_Class_Diagram_Final.md");
            var repositories = readSources().keySet().stream().filter(n -> n.endsWith("Repository.java"))
                    .map(n -> n.replace(".java", "")).toList();
            require(repositories.size() >= 6, "found " + repositories);
            var missing = repositories.stream().filter(r -> !diagram.contains(r)).toList();
            require(missing.isEmpty(), "missing " + missing);
        });
        check("D2", "class diagram III mentions the export classes (criteria, event, file, controller, interface)", () -> {
            String diagram = read("docs", "UML_Class_Diagram", "UML_Class_Diagram_Final.md");
            for (String name : List.of("AppointmentExportCriteria", "CalendarExportEvent", "CalendarFile",
                    "AppointmentExportController", "AppointmentExportInterface")) {
                require(diagram.contains(name), "missing " + name);
            }
        });
        check("D3", "data model mentions every table created by schema.sql", () -> {
            String model = read("docs", "UML_Data_Model", "System_Data_Model.md");
            var tables = new LinkedHashSet<String>();
            var m = Pattern.compile("(?im)^CREATE TABLE IF NOT EXISTS\\s+(\\w+)").matcher(read("db", "schema.sql"));
            while (m.find()) {
                tables.add(m.group(1));
            }
            require(tables.size() >= 21, "only " + tables.size() + " tables parsed from schema.sql");
            var missing = tables.stream().filter(t -> !model.contains(t)).toList();
            require(missing.isEmpty(), "missing " + missing);
        });
        check("D4", "README mentions run.sh and run-poc.ps1", () -> {
            String readme = read("README.md");
            require(readme.contains("run.sh"), "no run.sh");
            require(readme.contains("run-poc.ps1"), "no run-poc.ps1");
        });
        check("D4", "README documents the verification launchers (--verify / -Verify)", () -> {
            String readme = read("README.md");
            require(readme.contains("--verify") && readme.contains("-Verify"), "verify options not documented");
        });
        check("D4", "both launchers exist and offer --verify / -Verify", () -> {
            require(read("run.sh").contains("--verify"), "run.sh");
            require(read("run-poc.ps1").contains("Verify"), "run-poc.ps1");
        });
    }
}
