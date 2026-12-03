package soen342;

import java.util.List;

/** Gateway pattern: the domain depends on this interface, never on an iCalendar library. */
public interface ICalendarGateway {
    CalendarFile createCalendar(List<CalendarExportEvent> events);
}
