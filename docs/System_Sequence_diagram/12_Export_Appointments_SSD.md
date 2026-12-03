# Export Appointments to Calendar

This is the system-level view of the use case "Export Appointments to Calendar". The design-level view is [11_Calendar_Export_System_Diagram.md](./11_Calendar_Export_System_Diagram.md).

```mermaid
sequenceDiagram
    actor Staff as Administrative Staff
    participant System

    Note over Staff,System: startDate may be empty. Then the current date is used.
    alt Export by professional
        Staff->>System: selectProfessional(professionalId, startDate)
        alt Professional not found
            System-->>Staff: error: professional not found
        else No appointments
            System-->>Staff: no appointments found from startDate
        else Appointments found
            Note over System,Staff: Events contain only the service name and start/end time. Never RAMQ number, insurance, diagnosis or clinical notes. No patient name on a professional's calendar. Cancelled appointments are excluded.
            System-->>Staff: calendar exported (fileName, numberOfEvents)
        end
    else Export by patient
        Staff->>System: selectPatient(patientId, startDate)
        alt Patient not found
            System-->>Staff: error: patient not found
        else No appointments
            System-->>Staff: no appointments found from startDate
        else Appointments found
            Note over System,Staff: Events contain only the service name and start/end time. Never RAMQ number, insurance, diagnosis or clinical notes. Cancelled appointments are excluded.
            System-->>Staff: calendar exported (fileName, numberOfEvents)
        end
    else Export by referral type
        Staff->>System: selectReferralType(referralType, startDate)
        alt No referral of that type
            System-->>Staff: error: no referral of that type
        else No appointments
            System-->>Staff: no appointments found from startDate
        else Appointments found
            Note over System,Staff: Events contain only the service name and start/end time. Never RAMQ number, insurance, diagnosis or clinical notes. Cancelled appointments are excluded.
            System-->>Staff: calendar exported (fileName, numberOfEvents)
        end
    end
```

## Guideline basis

- Selection and start date. Required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments. The appointments are selected from current date, unless a start date is specified. Cancelled appointments must be excluded."
- Confidentiality. Required by the Iteration III guidelines (iCal Integration): "When exporting, sensitive data such as patients RAMQ numbers, insurance details, diagnoses, and other confidential medical information must be excluded. When exporting a healthcare professional's calendar, patient names must also be excluded, to maintain patients confidentiality."
- Format. Required by the Iteration III guidelines (iCal Integration): "The export format must be done in iCalendar (.ics) format"
