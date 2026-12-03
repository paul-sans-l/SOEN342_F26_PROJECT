package soen342;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

/** Boundary for exporting appointments; remembers the last calendar so it can be downloaded. */
public final class AppointmentExportInterface {
    private final AppointmentExportController controller;
    private CalendarFile calendar;

    public AppointmentExportInterface(AppointmentExportController controller) {
        this.controller = controller;
    }

    public CalendarFile selectProfessional(int professionalId, LocalDate startDate) {
        return remember(AppointmentExportCriteria.PROFESSIONAL, String.valueOf(professionalId), startDate);
    }

    public CalendarFile selectPatient(int patientId, LocalDate startDate) {
        return remember(AppointmentExportCriteria.PATIENT, String.valueOf(patientId), startDate);
    }

    public CalendarFile selectReferralType(String referralType, LocalDate startDate) {
        return remember(AppointmentExportCriteria.REFERRAL_TYPE, referralType, startDate);
    }

    /** Writes the remembered calendar (UTF-8) into the directory, creating it, and returns the file path. */
    public Path downloadCalendar(Path directory) throws IOException {
        if (calendar == null) {
            throw new IllegalStateException("Select appointments to export first");
        }
        Files.createDirectories(directory);
        Path file = directory.resolve(calendar.fileName());
        Files.writeString(file, calendar.content(), StandardCharsets.UTF_8);
        return file;
    }

    private CalendarFile remember(String selectionType, String selection, LocalDate startDate) {
        calendar = null;
        calendar = controller.exportAppointments(selectionType, selection, startDate);
        return calendar;
    }
}
