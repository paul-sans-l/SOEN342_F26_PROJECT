package soen342;

import java.util.List;
import java.util.Locale;

/** Expert: finds the matching appointments, removes private data and asks the gateway for the calendar file. */
public final class AppointmentExportService {
    private final AppointmentRepository appointments;
    private final ICalendarGateway gateway;

    public AppointmentExportService(AppointmentRepository appointments, ICalendarGateway gateway) {
        this.appointments = appointments;
        this.gateway = gateway;
    }

    public CalendarFile exportAppointments(AppointmentExportCriteria criteria) {
        var found = appointments.findMatchingAppointments(criteria);
        if (found.isEmpty()) {
            throw new IllegalArgumentException("no appointments found from " + criteria.startDate());
        }
        CalendarFile file = gateway.createCalendar(toSafeCalendarEvents(found, criteria.selectionType()));
        return new CalendarFile(fileName(criteria), file.contentType(), file.content());
    }

    /**
     * Only the medical service name and the start and end times are copied. No patient name, RAMQ or
     * insurance number, diagnosis, clinical note or referral reason is ever put in an event, whatever the
     * selection type (so a professional's calendar never shows patient names).
     */
    public List<CalendarExportEvent> toSafeCalendarEvents(List<Appointment> found, String selectionType) {
        return found.stream()
                .map(appointment -> new CalendarExportEvent(appointment.medicalService().name(),
                        appointment.startTime(), appointment.endTime()))
                .toList();
    }

    private static String fileName(AppointmentExportCriteria criteria) {
        String target = AppointmentExportCriteria.REFERRAL_TYPE.equals(criteria.selectionType())
                ? criteria.referralType() : String.valueOf(criteria.selectionId());
        String safe = ("appointments-" + criteria.selectionType() + "-" + target)
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return safe + ".ics";
    }
}
