# Export Calendar Sequence Diagram
 
```mermaid
sequenceDiagram
    autonumber
    actor Staff as Administrative Staff
 
    box transparent Presentation layer
        participant Console as console:Main
        participant UI as exportUI:AppointmentExportInterface
    end
 
    box transparent Domain layer
        participant Controller as exportController:AppointmentExportController
        participant Criteria as criteria:AppointmentExportCriteria
        participant Service as exportService:AppointmentExportService
        participant Appt as a:Appointment
        participant Svc as service:MedicalService
        participant Event as event:CalendarExportEvent
        participant File as file:CalendarFile
    end
 
    box transparent Persistence layer
        participant Repo as appointmentRepository:AppointmentRepository
    end
 
    box transparent Gateway
        participant Gateway as gateway:ICalendar4jGateway
    end
 
    box transparent External library
        participant Lib as iCal4j
    end
 
    Staff->>Console: choose "Export appointments to iCal"
    Console-->>Staff: ask for selection type, ID and optional start date
    Staff->>Console: Professional, professionalId, startDate
    Console->>+UI: selectProfessional(professionalId, startDate)
    UI->>+Controller: exportAppointments("Professional", professionalId, startDate)
 
    opt startDate is empty
        Controller->>Controller: startDate = today
    end
 
    Controller->>Criteria: «create»(selectionType, selectionId, referralType, startDate)
    Controller->>+Service: exportAppointments(criteria)
    Service->>+Repo: findMatchingAppointments(criteria)
    Note right of Repo: Selects appointments of the professional<br/>that start on or after startDate<br/>and whose status is not Cancelled.<br/>DataMapper and DataSource are omitted.
    Repo-->>-Service: appointments[0..*]
 
    alt No matching appointments
        Service-->>Controller: empty result
        Controller-->>UI: no appointments to export
        UI-->>Console: no appointments to export
        Console-->>Staff: no appointments found from startDate
    else One or more appointments
        Service->>Service: toSafeCalendarEvents(appointments, "Professional")
        loop for each appointment a
            Service->>+Appt: startTime(), endTime(), medicalService()
            Appt-->>-Service: times, MedicalService
            Service->>+Svc: name()
            Svc-->>-Service: service name
            Service->>Event: «create»(summary, startTime, endTime)
        end
        Note over Service,Event: Only the summary and the start and end times are copied.<br/>No RAMQ number, insurance, diagnosis or clinical notes.<br/>Professional calendar: no patient name in the summary.
 
        Service->>+Gateway: createCalendar(events)
        Note over Service,Gateway: The service only knows the ICalendarGateway interface.<br/>ICalendar4jGateway is the adapter that implements it.
        Gateway->>Lib: new Calendar() with PRODID, VERSION 2.0, CALSCALE
        loop for each event
            Gateway->>Lib: new VEvent(start, end, summary) with UID
        end
        Gateway->>Lib: CalendarOutputter.output(calendar)
        Lib-->>Gateway: iCalendar text
        Gateway->>File: «create»(fileName, "text/calendar", content)
        Gateway-->>-Service: CalendarFile
        Service-->>Controller: CalendarFile
        Controller-->>UI: CalendarFile
        UI->>UI: downloadCalendar(directory) writes the .ics file
        UI-->>Console: saved file path
        Console-->>Staff: export saved (path, number of events)
    end
 
    deactivate Service
    deactivate Controller
    deactivate UI
```
 
### Actor
 
* Administrative Staff: the person who uses the system. Only staff can export appointments.

### Presentation layer: what the user sees
 
* `console:Main`: the console menu that starts the export. It shows questions, reads the user's answers, and prints results.
* `exportUI:AppointmentExportInterface`: the boundary class for exporting. It receives the user's choice, sends it to the controller, and saves the final file to disk.

### Domain layer: the business logic
 
* `exportController:AppointmentExportController`: the controller. It is the first domain object to receive the request. It prepares the request and gives the work to the service. It does not do the work itself.
* `criteria:AppointmentExportCriteria`: a small value object that holds the search filters: the selection type (professional, patient, or referral type), the ID, the referral type (empty here), and the start date.
* `exportService:AppointmentExportService`: the expert class. It does the real work: it finds the appointments, removes private data, and asks for the calendar file.
* `a:Appointment`: one booked appointment. Its start time, end time, and medical service are read for the export.
* `service:MedicalService`: the medical service of the appointment. Only its name is used in the event summary.
* `event:CalendarExportEvent`: a safe copy of one appointment. It holds only a summary, the start time, and the end time. It never holds private data.
* `file:CalendarFile`: the finished result. It holds the file name, the file type (`text/calendar`), and the `.ics` content.

### Persistence layer: storage
 
* `appointmentRepository:AppointmentRepository`: reads appointments from the SQLite database. It hides the SQL code from the rest of the system. It uses `DataMapper` and `DataSource` internally, but the diagram leaves them out to keep it short.

### Gateway
 
* `gateway:ICalendar4jGateway`: the adapter that implements the `ICalendarGateway` interface. It is the only class that knows the iCal4j library. The service knows only the interface. iCal4j can therefore be replaced by another library by changing only this class.

### External library
 
* `iCal4j`: the Java library that builds the calendar and writes it in the iCalendar format. It is a third-party library, not part of the project code.
 