package soen342;

import java.io.IOException;
import java.io.StringWriter;
import java.util.List;
import java.util.UUID;

import net.fortuna.ical4j.data.CalendarOutputter;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.ParameterList;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.property.CalScale;
import net.fortuna.ical4j.model.property.ProdId;
import net.fortuna.ical4j.model.property.Uid;
import net.fortuna.ical4j.model.property.Version;
import net.fortuna.ical4j.validate.ValidationException;

/** Adapter of the Gateway pattern: the only class that knows the iCal4j library. */
public final class ICalendar4jGateway implements ICalendarGateway {
    static final String DEFAULT_FILE_NAME = "appointments.ics";
    static final String CONTENT_TYPE = "text/calendar";
    private static final String PRODID = "-//SOEN342 Appointment Tracking System//Appointment Export//EN";

    @Override
    public CalendarFile createCalendar(List<CalendarExportEvent> events) {
        var calendar = new Calendar();
        calendar.add(new ProdId(PRODID));
        calendar.add(new Version(new ParameterList(), Version.VALUE_2_0));
        calendar.add(new CalScale(CalScale.VALUE_GREGORIAN));
        for (CalendarExportEvent event : events) {
            var vevent = new VEvent(event.startTime(), event.endTime(), event.summary());
            vevent.add(new Uid(UUID.randomUUID() + "@soen342.appointments"));
            calendar.add(vevent);
        }
        var writer = new StringWriter();
        try {
            new CalendarOutputter().output(calendar, writer);
        } catch (IOException | ValidationException e) {
            throw new IllegalStateException("Cannot create the calendar: " + e.getMessage(), e);
        }
        return new CalendarFile(DEFAULT_FILE_NAME, CONTENT_TYPE, writer.toString());
    }
}
