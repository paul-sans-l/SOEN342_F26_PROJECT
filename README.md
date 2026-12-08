# SOEN342_F26_PROJECT

Kadio Paul-Philippe Ehui - 40269547 (Team Leader) Section H HB
Luca Nasrallah - 40316548 - Section H HB
Juan Carlos Bastidas - 40228022 - Section H HC

---
## Final Version

This is the final version of the Appointment Tracking System. It is fully functional: SQLite persistence, the business rules specified in OCL, and export of booked appointments to iCalendar (`.ics`) files through the Gateway pattern. To see it working, follow the [demo walkthrough](./DEMO.md), which uses the system live and then runs the automated tests for each layer.

### Deliverables (final versions)

**Naming rule:** when an artifact went through several versions, its final version ends in `_Final`. The other files of that artifact (no suffix, `_I`, `_II`) are earlier versions, kept so the progress across iterations can be followed. A file without `_Final` is final when it is the only version of its artifact. Every link in this table points to a final version.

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

- JDK 17 or newer, with `java` and `javac` on `PATH`. Check with `javac -version`.
  - macOS: `/usr/bin/java` is only a placeholder that prints "Unable to locate a Java Runtime" until a JDK is installed. With Homebrew, run `brew install openjdk`, then add it to `PATH` (once, in `~/.zshrc`):
    ```bash
    echo 'export PATH="/opt/homebrew/opt/openjdk/bin:$PATH"' >> ~/.zshrc && source ~/.zshrc
    ```
  - Windows: install a JDK (for example Eclipse Temurin) and make sure `javac` is on `PATH`.
  - `run.sh` also finds a JDK that is installed but not on `PATH` (from `JAVA_HOME`, Homebrew, or `/usr/libexec/java_home`).
- The jars in [lib/](./lib/), already in the repository: `sqlite-jdbc` (SQLite driver), and `ical4j` with its dependencies `slf4j-api`, `commons-codec`, `commons-lang3` and `threeten-extra`. The launchers add every jar in `lib/` to the classpath.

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

Each command compiles the code and runs one check against a temporary database, so `data/clinic.db` is not touched. Every check prints `PASS`/`FAIL` lines, ends with `ALL CHECKS PASSED` (the demo prints one `PASS` line), and exits with an error if a check fails.

| Windows (PowerShell) | macOS / Linux | What it verifies |
| --- | --- | --- |
| `.\run-poc.ps1 -Demo` | `./run.sh --demo` | The Iteration II walkthrough, now running on SQLite. |
| `.\run-poc.ps1 -Check` | `./run.sh --check` | Data is stored and read back in a new session. |
| `.\run-poc.ps1 -Rules` | `./run.sh --rules` | The six OCL business rules and the referral rules. |
| `.\run-poc.ps1 -Export` | `./run.sh --export` | Selection, start date, cancelled exclusion, confidentiality, and a valid `.ics` file parsed by iCal4j. |
| `.\run-poc.ps1 -Consultation` | `./run.sh --consultation` | Arrival, consultation, additional notes and `Completed` status, and that no payment or prescription code exists. |
| `.\run-poc.ps1 -Verify` | `./run.sh --verify` | Requirement-by-requirement check of the Iteration III guideline (persistency, OCL rules, iCal export, out-of-scope systems, deliverables) with a traceability table. |
| `.\run-poc.ps1 -States` | `./run.sh --states` | Every state, transition and rejected event of the [state machines](./docs/State_Machine/State_Machines.md), on the real services and the real console. |
| `.\run-poc.ps1 -All` | `./run.sh --all` | Runs the demo and all six checks above, each in its own process, then prints one PASS/FAIL line per program and an overall result. |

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

Options **1, 4, 5, 6, and 7** cover the five PoC requirements. Options **2 and 3** let staff inspect the data and check what happened after booking.

| What you see | What happened |
| --- | --- |
| **Choice 1 — Import availability** | The demo loads **1 clinic, 8 patients, and 1 medical service**, then imports **10 schedule intervals** for **7 healthcare professionals** at Demo Clinic. The availability CSV supplies the professionals and their specialties. |
| **Choice 2 — View clinic locations** | `1 \| Demo Clinic \| 1 Demo Avenue` shows the clinic's ID, name, and address. The demo uses clinic ID `1` when creating availability. |
| **Choice 3 — View patients and their appointments** | The list shows eight patients, from `Patient 1 \| Emily Walker` to `Patient 8 \| Emma Wilson`. Each shows `No appointments reserved`. |
| **Choice 4 — Make availability** | The demo selects **Grace Miller** at Demo Clinic and asks for Mondays from **09:00 to 12:00** between November 9 and 16. Both Mondays match, so the system creates **schedule `11` on November 9** and **schedule `12` on November 16**. |
| **Choice 5 — Search availability** | The demo searches **Family Medicine** from November 2 through 16. It finds four free intervals for Grace Miller, with `1` and `2` from the imported CSV and `11` and `12` from the recurring availability. The `T` in `2026-11-09T09:00` separates the date from the time. |
| **Choice 6 — Book an appointment** | The app identifies **Emily Walker** as patient `1` and books schedule `11` for service `1`, **General Consultation**. `Confirmed \| appointment 1` means the entire **09:00–12:00** interval is reserved. Schedule `11` identifies the time slot. Appointment `1` identifies the booking. |
| **Choice 3 again — Check the reservation** | Emily's confirmed General Consultation appears under her name for **November 9, 09:00 to 12:00, at Demo Clinic with Grace Miller**. The other seven patients still have no reservations. |
| **Choice 7 — Export availability** | The app writes **12 schedule rows** to a temporary CSV, including the 10 imported rows and the 2 it created. The path appears on the `Demo export` line at the end. The export includes all stored schedule intervals. Appointment status stays in memory for the current run. |
| **Choice 5 again — Check the booked slot** | The demo searches for Grace Miller on **November 9 only**. `No availability found` is expected because her only interval on that date is booked. |
| **Choice 0 — Exit** | `PASS` means all seven choices produced the expected results, the appointment appeared under the right patient, the booked slot disappeared from search, and the export contained the expected rows. |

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

