# SOEN342_F26_PROJECT

Kadio Paul-Philippe Ehui - 40269547 (Team Leader) Section H HB
Luca Nasrallah - 40316548 - Section H HB
Juan Carlos Bastidas - 40228022 - Section H HC

---
## Final Version

This is the final version of the Appointment Tracking System. It is fully functional: SQLite persistence, the business rules specified in OCL, and export of booked appointments to iCalendar (`.ics`) files through the Gateway pattern. To see it working, follow the [demo walkthrough](./DEMO.md), which uses the system live and then runs the automated tests for each layer.

### Deliverables (final versions)

Files ending in _Final are the selected final versions. Files without a suffix are final when only one version exists; earlier versions are retained to show project progression.

| Deliverable | Final version |
| --- | --- |
| Demo video | [demo/SOEN_342_DEMO.mp4](./demo/SOEN_342_DEMO.mp4). It follows the [demo walkthrough](./DEMO.md). |
| Use-case model | [Use_Case_Model.md](./docs/Use_Case_Model/Use_Case_Model.md), with the fully dressed [critical use cases](./docs/Use_Case_Model/Critical_Use_Case/) |
| Domain model | [UML_Domain_model.md](./docs/UML_Domain_Model/UML_Domain_model.md) ([PNG](./docs/UML_Domain_Model/UML_Domain_Model_Final.png)) |
| UML class diagram | [UML_Class_Diagram_Final.md](./docs/UML_Class_Diagram/UML_Class_Diagram_Final.md) ([PNG](./docs/UML_Class_Diagram/UML_Class_Diagram_Final.png)) |
| System Data Model in UML | [System_Data_Model.md](./docs/UML_Data_Model/System_Data_Model.md), implemented by [db/schema.sql](./db/schema.sql) |
| System sequence diagrams | [1_Book_Appointment_SSD_Final.md](./docs/System_Sequence_diagram/1_Book_Appointment_SSD_Final.md), [2_Conduct_Consultation_SSD_Final.md](./docs/System_Sequence_diagram/2_Conduct_Consultation_SSD_Final.md), [3_Create_Referral_SSD_Final.md](./docs/System_Sequence_diagram/3_Create_Referral_SSD_Final.md), and SSDs 4 to 13 in the [same folder](./docs/System_Sequence_diagram/) (one version each). [11_Calendar_Export_System_Diagram.md](./docs/System_Sequence_diagram/11_Calendar_Export_System_Diagram.md) is the sequence diagram for the sample export. |
| Operation contracts | [Contracts_System_Operations_Final.md](./docs/System_operations_contracts/Contracts_System_Operations_Final.md) |
| Interaction diagrams | [Booking_Appointment_Interaction_Diagram.md](./docs/UML_Interactions_diagram/Booking_Appointment_Interaction_Diagram.md) (one version), [Conduct_Consultation_Interaction_Diagram_Final.md](./docs/UML_Interactions_diagram/Conduct_Consultation_Interaction_Diagram_Final.md), [Create_Referral_Interaction_Diagram_Final.md](./docs/UML_Interactions_diagram/Create_Referral_Interaction_Diagram_Final.md) |
| OCL constraints | [OCL_expression.md](./docs/OCL_expression/OCL_expression.md) |
| State machines modelling the system behaviour | [State_Machines.md](./docs/State_Machine/State_Machines.md): the appointment lifecycle and the console session, checked against the code by `-States` |
| Final project code with README | [src/soen342](./src/soen342/), this file |

### How the requirements are met

| Requirement | Implementation |
| --- | --- |
| Persistency with SQLite (Object-Relational Structural and Data Source Architectural Patterns) | `DataSource` (Data Source) opens SQLite connections and creates the schema. Each repository uses a nested `DataMapper` (Data Mapper). Tables use Identity Field, Foreign Key Mapping and Association Table Mapping, as described in the data model. |
| Business rules (OCL) | Start before end: `Appointment` and a database CHECK. Referring professional and requested specialty or professional: `Referral`, `ReferralService` and database constraints. Availability and professional double booking: `AppointmentService.validateAppointment`. Resource double booking: `ResourceService`. Back-to-back appointments (9:00-9:30 and 9:30-10:00) are not overlapping. |
| iCal export | Staff select a professional, a patient or a referral type; the start date defaults to today; cancelled appointments are excluded. Events hold only the medical service name and the start and end times: no names, RAMQ or insurance numbers, diagnoses or notes. `ICalendarGateway` is the Gateway; `ICalendar4jGateway` is the only class that uses iCal4j. |
| External systems | Payments, invoices, prescriptions and electronic transfers are not implemented. Option 10 stores free-text additional notes when the consultation closes and the appointment becomes `Completed`. |

### Requirements

- **JDK 17 or newer**, with `java` and `javac` available on `PATH`. Verify with `javac -version`.
- All dependencies are bundled in [lib/](https://github.com/paul-sans-l/SOEN342_F26_PROJECT/tree/main/lib):
  - `sqlite-jdbc`: SQLite driver.
  - `ical4j`: iCalendar generation.
  - `slf4j-api`, `commons-codec`, `commons-lang3`, `threeten-extra`: supporting libraries.

Both launchers automatically include all JARs in `lib/` in the classpath. The macOS/Linux launcher also detects installed JDKs through `JAVA_HOME`, Homebrew or `/usr/libexec/java_home`.

### Run

Run the launcher from the repository root. It compiles the sources and opens the console menu.

| | Windows (PowerShell) | macOS / Linux (Terminal) |
| --- | --- | --- |
| Console menu | `.\run-poc.ps1` | `./run.sh` |
| Different availability CSV | `.\run-poc.ps1 -AvailabilityCsv path.csv` | `./run.sh path.csv` |

The `SLF4J(W): No SLF4J providers were found` lines printed at start-up come from iCal4j's logging library and are harmless.

The database is created at `data/clinic.db` on first use. On later runs the console prints `Loaded from database: ...` and continues with the stored data. Delete `data/clinic.db` to start again with an empty database. Exported calendars are written to `exports/` by default.

| Option | What it does |
| --- | --- |
| 1-7 | Iteration II operations: import, view, make and search availability, book, export availability to CSV. Booking now asks for an optional referral ID. |
| 8. Create a referral | Referring professional, patient, clinical reason, priority, requested specialty or professional, and optional referral type. |
| 9. Register patient arrival | Marks today's confirmed appointment as `Arrived`. |
| 10. Conduct consultation | Records the clinical information and the additional notes, then marks the appointment `Completed`. |
| 11. Export appointments to iCalendar (.ics) | Exports by professional, patient or referral type from a start date (blank for today). |

### Automated checks

Each command compiles the application and runs its checks against a temporary database, leaving `data/clinic.db` untouched. Checks report `PASS`/`FAIL` and exit with an error on failure.

| Windows (PowerShell) | macOS / Linux | Verification |
|---|---|---|
| `.\run-poc.ps1 -Demo` | `./run.sh --demo` | Iteration II walkthrough using SQLite. |
| `.\run-poc.ps1 -Check` | `./run.sh --check` | Persistence across sessions. |
| `.\run-poc.ps1 -Rules` | `./run.sh --rules` | OCL business and referral rules. |
| `.\run-poc.ps1 -Export` | `./run.sh --export` | iCalendar filtering, confidentiality and file validity. |
| `.\run-poc.ps1 -Consultation` | `./run.sh --consultation` | Arrival, consultation, notes and completion workflow. |
| `.\run-poc.ps1 -Verify` | `./run.sh --verify` | Iteration III requirements and deliverable traceability. |
| `.\run-poc.ps1 -States` | `./run.sh --states` | State-machine transitions and rejected events. |
| `.\run-poc.ps1 -All` | `./run.sh --all` | Runs the demo and all checks, reporting individual and overall results. |

### Try it by hand

The sample schedules are in November 2026, so create future availability before booking:

1. Option 1, then Enter at each prompt to load the sample CSVs.
2. Option 4: professional `1`, clinic `1`, a future Monday as start and end date, `weekly`, `MONDAY`, `09:00`, `12:00`.
3. Option 8: referring professional `1`, insurance number `LAVE99010101`, any reason and priority, specialty `1`, referral type `Cardiology consult`.
4. Option 6: book the new slot for the same patient and enter the referral ID.
5. Option 11: export by `professional` `1` or by `referral type` `Cardiology consult`. The `.ics` file in `exports/` holds only the service name and times, and can be imported into Google Calendar, Apple Calendar or Outlook.
6. Exit with `0` and start again: `Loaded from database: ...` shows the data was kept.

Options 9 and 10 apply to an appointment scheduled for today: create availability for today's date with a later start time, book it, then register the arrival and conduct the consultation.

---
## Phase II updates

Phase II extends the appointment-tracking design with waitlists and resource requirements and adds a runnable Java console proof of concept (PoC).

| Area | What changed |
| --- | --- |
| [Use-case model](./docs/Use_Case_Model/Use_Case_Model.md#use-case-diagram) | The Mermaid diagram groups four critical and 17 non-critical cases. Phase II adds availability search and creation, waitlist management and phone offers, and conditional resource checks. The Mermaid diagram replaces the standalone use-case PNG. |
| [UML domain model](./docs/UML_Domain_Model/UML_Domain_model.md#iteration-ii-domain-model) | Iteration II adds waitlist entries, appointment offers, and the distinction between resources required by a medical service and resources allocated to an appointment. |
| [System sequence diagrams](./docs/System_Sequence_diagram/) | All ten SSDs now have editable Mermaid Markdown. The booking SSD uses `scheduleId` and `serviceId`. The consultation SSD shows a confirmed follow-up appointment, and its outdated PNG was removed. |
| [UML interaction diagrams](./docs/UML_Interactions_diagram/) | Design-level interactions cover Book Appointment, Conduct Consultation, and Create Referral. The booking interaction and [operation contract](./docs/System_operations_contracts/Contracts_System_Operations.md#1-book-appointment) use the identified patient and the full interval of the selected schedule. |
| [UML class diagram (final)](./docs/UML_Class_Diagram/UML_Class_Diagram_Final.md) | Domain classes, presentation and service classes, the persistence layer, and the iCalendar Gateway in one view. The Iteration II version is kept in [UML_Class_Diagram_II.md](./docs/UML_Class_Diagram/UML_Class_Diagram_II.md). |
| [System data model](./docs/UML_Data_Model/System_Data_Model.md) | SQLite tables, keys, and constraints for the persistent domain classes of the Iteration III class diagram. |
| [Java PoC](./src/soen342/) and [sample data](./data/) | The console runs the five required operations in one in-memory workflow. It imports availability, creates recurring intervals, searches for free schedules, books a selected interval, and exports availability to CSV. Separate CSVs supply clinics, patients, and services. |

The use-case model includes staff changes to waitlist priority. Its SSD was added in Iteration III: [13_Update_Waitlist_Priority_SSD.md](./docs/System_Sequence_diagram/13_Update_Waitlist_Priority_SSD.md).

## Run the Iteration II PoC

This section describes the Iteration II walkthrough. For running the final system, including macOS and Linux, see [Final Version: Run](#run).

Run [the launcher](./run-poc.ps1) in PowerShell from the repository root with JDK 17 or newer on `PATH`. It compiles the Java sources and opens the console menu.

```powershell
.\run-poc.ps1
```

To suggest a different file for **Import availability**, pass its path when launching.

```powershell
.\run-poc.ps1 -AvailabilityCsv 'C:\path\to\availability.csv'
```

### Run the automated walkthrough

```powershell
.\run-poc.ps1 -Demo
```

The demo starts with empty in-memory data, imports fictional patients and professionals from the [demo CSVs](./data/demo/), and prints the whole console session. It uses November 1, 2026 in Toronto as a fixed test date so the sample availability can be searched and booked. The menu repeats after each action. Follow each `Choice:` line to see what runs next. A blank answer accepts the default shown in brackets.

### What the demo output means

The automated walkthrough demonstrates the five required PoC operations through the following sequence:

| Step | Expected output and behavior |
|---|---|
| **1. Import availability** | Loads 1 clinic, 8 fictional patients, 1 medical service and 10 schedule intervals for 7 healthcare professionals from the demo CSVs. |
| **2. View clinic and patients** | Displays Demo Clinic (`1 Demo Avenue`) and the eight patients, initially with no appointments. Clinic ID `1` is used for availability creation. |
| **3. Make availability** | Creates recurring Monday availability for Grace Miller, from 09:00 to 12:00, between November 9 and 16, 2026. The two resulting schedules have IDs `11` and `12`. |
| **4. Search availability** | Searching Family Medicine from November 2–16 returns four free intervals for Grace Miller: `1`, `2`, `11` and `12`. |
| **5. Book appointment** | Books schedule `11` for Emily Walker (patient `1`) and General Consultation (service `1`). The appointment is confirmed for November 9, 09:00–12:00. |
| **6. Verify booking** | Emily's appointment appears under her patient record. The other seven patients remain unbooked. Searching Grace Miller's availability on November 9 returns `No availability found`, as the only interval that day is booked. |
| **7. Export availability** | Exports 12 schedule rows (10 imported and 2 created) to a temporary CSV. The output path is printed in the demo results. |
| **8. Exit** | `PASS` confirms the expected booking, availability changes and CSV export results. |

The demo uses November 1, 2026, in Toronto as a fixed test date. A `T` in timestamps such as `2026-11-09T09:00` separates the date from the time. The appointment reserves the entire selected interval, and its status remains in memory for the current PoC run.

### Use the interactive menu

An interactive run starts empty and uses today's date. On the first import, accept the sample supporting CSVs or type `custom` to select your own clinic, patient, and service files. Later imports reuse those records. Use option 4 to create future intervals when the handout's dates are in the past. Weekly recurrence accepts selected weekdays. Monthly recurrence uses a day of the month and skips months without that day.

Use option 7 with a new path to save a copy, or enter the path of your working CSV to replace it. The export includes a `Location ID` column for reimport with the matching clinic CSV. The demo service has no additional resource requirements. Services that require resources return the unavailable-resource outcome while reservation design is deferred.

## Repository tree (Iteration II)

Iteration III adds [db/schema.sql](./db/schema.sql), the jars in [lib/](./lib/), the persistence, referral, consultation and export classes in [src/soen342](./src/soen342/), and the checks in [tests/soen342](./tests/soen342/).

The Phase II additions in `src/` and `data/` run the PoC. The documents in `docs/` describe the behaviors, system responses, and domain relationships that the Java code follows.

```text
.
├── README.md
├── data/                                            # CSV inputs for the console
│   ├── clinic_locations.csv                         # Demo clinic and location ID
│   ├── medical_services.csv                         # Demo service and resource requirement flag
│   ├── patients.csv                                 # Example patients for identification
│   ├── professional_availability.csv                # Availability rows from the handout
│   └── demo/                                        # Fictional data for the automated walkthrough
│       ├── patients.csv                             # Eight fictional patients
│       └── professional_availability.csv            # Ten intervals for seven fictional professionals
├── docs/
│   ├── System_Sequence_diagram/                     # Actor requests, responses, and alternate flows
│   ├── System_operations_contracts/
│   │   └── Contracts_System_Operations.md           # Preconditions and results of system operations
│   ├── UML_Class_Diagram/
│   │   ├── UML_Class_Diagram_II.md                   # Iteration II class diagram
│   │   └── UML_Class_Diagram_Final.md                  # Final class diagram
│   ├── UML_Data_Model/
│   │   └── System_Data_Model.md                     # SQLite tables, keys, and relationships
│   ├── UML_Domain_Model/
│   │   └── UML_Domain_model.md                      # Iteration I and II entities and relationships
│   ├── UML_Interactions_diagram/                    # How objects carry out the system operations
│   │   ├── Booking_Appointment_Interaction_Diagram.md
│   │   ├── Conduct_Consultation_Interaction_Diagram.md
│   │   └── Create_Referral_Interaction_Diagram.md
│   └── Use_Case_Model/
│       ├── Use_Case_Model.md                        # Critical and non-critical cases in one diagram
│       └── Critical_Use_Case/                       # Written success and alternate flows
│           ├── Use_Case_Book_Appointment.md
│           ├── Use_Case_Create_Referral.md
│           └── Use_Case_Register_Patient_Arrival.md
├── run-poc.ps1                                      # Launches the console or runs the demo
├── run.sh                                           # macOS/Linux launcher (Iteration III)
├── src/
│   └── soen342/                                     # Java source for the Iteration II PoC
│       ├── Main.java                                # Console entry point and menu
│       ├── BookingInterface.java                    # Patient identification and booking boundary
│       ├── AppointmentController.java               # Resolves patient, schedule, and service for booking
│       ├── AppointmentService.java                  # Rechecks availability and records the appointment
│       ├── PatientRepository.java                   # Loads and identifies patients
│       ├── HealthcareProfessionalSchedule.java      # Creates, searches, imports, and exports schedules
│       ├── RepetitionPattern.java                   # Weekly and monthly availability patterns
│       ├── Csv.java                                 # Reads and writes UTF-8 CSV files
│       ├── Appointment.java                         # Confirmed booking for the selected interval
│       ├── AppointmentRequest.java                  # Request linked to the confirmed appointment
│       ├── ClinicLocation.java                      # Clinic hosting a schedule
│       ├── HealthcareProfessional.java              # Provider, specialties, and practice locations
│       ├── MedicalService.java                      # Service selected when booking
│       ├── Patient.java                             # Patient identity and contact details
│       ├── Schedule.java                            # One bookable interval
│       └── Specialty.java                           # Specialty used in availability searches
└── tests/
    └── soen342/
        └── PocDemo.java                             # Exercises all seven options and verifies the export
```

