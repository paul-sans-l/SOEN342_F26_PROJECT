package soen342;

/** The finished export: file name (ending in .ics), content type (text/calendar) and the iCalendar text. */
public record CalendarFile(String fileName, String contentType, String content) {}
