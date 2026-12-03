package soen342;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

public final class PocDemo {
    private PocDemo() {}

    public static void main(String[] args) throws IOException {
        Path export = Files.createTempFile("soen342-availability-demo-", ".csv");
        Path databaseDirectory = Files.createTempDirectory("soen342-demo-db-");
        boolean passed = false;
        try {
            runDemo(export, new DataSource(databaseDirectory.resolve("clinic.db"), Path.of("db", "schema.sql")));
            passed = true;
        } finally {
            if (!passed) {
                Files.deleteIfExists(export);
            }
            try (var files = Files.list(databaseDirectory)) {
                for (Path file : files.toList()) {
                    Files.deleteIfExists(file);
                }
            }
            Files.deleteIfExists(databaseDirectory);
        }
    }

    private static void runDemo(Path export, DataSource dataSource) throws IOException {
        Clock clock = Clock.fixed(Instant.parse("2026-11-01T14:00:00Z"), ZoneId.of("America/Toronto"));
        Path demoData = Path.of("data", "demo");
        Path availabilityCsv = demoData.resolve("professional_availability.csv");
        Path patientCsv = demoData.resolve("patients.csv");
        List<String> answers = List.of(
                "1", "", "custom", "", patientCsv.toString(), "", "", // Import the demo CSVs.
                "2",                                       // View the loaded clinic.
                "3",                                       // Patients have no reservations yet.
                "4", "1", "1", "2026-11-09", "2026-11-16",  // Create two Monday intervals.
                "weekly", "MONDAY", "09:00", "12:00",
                "5", "specialty", "1", "2026-11-02", "2026-11-16",
                "6", "Emily", "Walker", "DEMO-001", "professional", "1",
                "2026-11-09", "2026-11-09", "11", "1", "", // Service 1, no referral.
                "3",                                       // View the confirmed reservation.
                "7", export.toString(),
                "5", "professional", "1", "2026-11-09", "2026-11-09", // Check the booked slot.
                "0");

        var screen = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        screen.println("Unattended PoC demo | Fixed test date: 2026-11-01 (Toronto)");
        screen.println("The demo uses fictional patient and professional records. It exports to a temporary CSV.");
        var transcript = new ByteArrayOutputStream();
        try (var output = new PrintStream(transcript, true, StandardCharsets.UTF_8);
             var input = new BufferedReader(new StringReader(String.join("\n", answers))) {
                 @Override
                 public String readLine() throws IOException {
                     String answer = super.readLine();
                     if (answer != null) {
                         output.println(answer);
                     }
                     return answer;
                 }
             }) {
            new Main(input, output, clock, dataSource, availabilityCsv).run();
        }
        String console = transcript.toString(StandardCharsets.UTF_8);
        screen.print(console);
        verifyConsole(console);

        Csv.Table exported = Csv.read(export);
        if (exported.rows().size() != 12 || !exported.header().contains("Location ID")
                || !exported.rows().contains(List.of("Grace", "Miller", "Dr.", "Family Medicine",
                        "2026-11-09", "09:00", "12:00", "1"))
                || !exported.rows().contains(List.of("Grace", "Miller", "Dr.", "Family Medicine",
                        "2026-11-16", "09:00", "12:00", "1"))) {
            throw new IllegalStateException("The export should include all twelve schedules and their clinic IDs");
        }
        screen.println("\nPASS: All seven options, reservation display, booked-slot search check, and CSV verification.");
        screen.println("Demo export: " + export);
    }

    private static void verifyConsole(String console) {
        if (console.contains("Error:")) {
            throw new IllegalStateException("An option reported an error during the demo");
        }
        List<String> expectedInOrder = List.of(
                "Choice: 1", "Clinic locations: 1 | Patients: 8 | Medical services: 1",
                "Availability schedules imported: 10",
                "Choice: 2", "Clinic locations:", "1 | Demo Clinic | 1 Demo Avenue",
                "Choice: 3", "Patients and their appointments:", "Patient 1 | Emily Walker",
                "No appointments reserved", "Patient 8 | Emma Wilson",
                "Choice: 4", "7 | Benjamin Hayes", "Availability created: 2",
                "Choice: 5", "1 | 2026-11-02T09:00 to 2026-11-02T09:30",
                "2 | 2026-11-02T09:30 to 2026-11-02T10:00",
                "11 | 2026-11-09T09:00 to 2026-11-09T12:00",
                "12 | 2026-11-16T09:00 to 2026-11-16T12:00",
                "Choice: 6", "Successful identification: patient 1",
                "Confirmed | appointment 1 | 2026-11-09T09:00 to 2026-11-09T12:00",
                "Choice: 3", "Patient 1 | Emily Walker",
                "Appointment 1 | Confirmed | 2026-11-09 09:00 to 12:00 | Demo Clinic | Grace Miller | General Consultation",
                "Choice: 7", "Availability schedules exported: 12",
                "Choice: 5", "No availability found",
                "Choice: 0");
        int next = 0;
        for (String expected : expectedInOrder) {
            int found = console.indexOf(expected, next);
            if (found == -1) {
                throw new IllegalStateException("Missing expected console output: " + expected);
            }
            next = found + expected.length();
        }
    }
}
