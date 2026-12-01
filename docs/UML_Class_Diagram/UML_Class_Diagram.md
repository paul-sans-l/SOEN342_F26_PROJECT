# Partial UML Class Diagram

## Current Version: Iteration II with iCalendar Export

This version combines the Iteration II domain model with the implemented booking and availability
operations, and adds the iCalendar export design. Payment tracking, prescription tracking, fees for
uninsured services, invoices, and electronic transfer to RAMQ or pharmacies are excluded. Additional
details may be recorded as free text in `ClinicalRecord.additionalNotes`.

Administrative staff can export appointments for a professional, a patient, or a referral type.
The default start date is the current date; appointments before the selected date and cancelled
appointments are excluded. Exports omit RAMQ numbers, insurance details, diagnoses, and other
confidential medical information. Patient names are also omitted from professional calendars.
The application creates a plain-text `.ics` file through an iCalendar gateway and does not directly
integrate with online calendar services.

```mermaid
---
config:
  layout: elk
  elk:
    mergeEdges: false
  class:
    hideEmptyMembersBox: false
---

classDiagram
direction LR

class Patient {
    ID patientId
    String firstName
    String lastName
    Date dateOfBirth
    String phoneNumber
    String insuranceNumber
    +identifyPatient(firstName, lastName, insuranceNumber)
    +identifyPatient(patientId)
    +patients()
}

class HealthcareProfessional {
    ID professionalId
    String firstName
    String lastName
    String professionalInformation
    +selectProfessional(professionalId)
    +healthcareProfessionals()
}

class AdministrativeStaff {
    ID staffId
}

class Specialty {
    ID specialtyId
    String name
    +specialties()
}

class Schedule {
    ID scheduleId
    DateTime startTime
    DateTime endTime
    +makeAvailability(professionalId, locationId, startDate, endDate, repetitionPattern, startTime, endTime)
    +searchAvailability(specialtyId, startDate, endDate)
    +searchAvailabilityForProfessional(professionalId, startDate, endDate)
    +overlaps(startTime, endTime)
}

class ClinicLocation {
    ID locationId
    String name
    String address
    +clinicLocations()
}

class AppointmentRequest {
    ID requestId
    DateTime requestedAt
    String status
    +createAppointment(patient, schedule, professional, serviceId)
}

class Appointment {
    ID appointmentId
    DateTime startTime
    DateTime endTime
    String status
    +createAppointment(patient, schedule, professional, serviceId)
    +appointmentsForPatient(patientId)
    +isAvailable(schedule)
}

class WaitlistEntry {
    ID waitlistEntryId
    DateTime requestedAt
    Date preferredStartDate
    Date preferredEndDate
    Integer priority
    String status
    DateTime removedAt
}

class AppointmentOffer {
    ID offerId
    DateTime offeredAt
    String channel
    String outcome
    DateTime respondedAt
}

class MedicalService {
    ID serviceId
    String name
    String description
    +loadMedicalServices(file)
    +medicalServices()
}

class Resource {
    ID resourceId
    String name
    String resourceType
    String status
}

class ResourceRequirement {
    ID requirementId
    Integer quantity
}

class ResourceAllocation {
    ID allocationId
    DateTime allocatedAt
    String status
}

class Consultation {
    ID consultationId
    DateTime consultationDate
}

class ClinicalRecord {
    ID clinicalRecordId
    String observations
    String diagnosis
    String treatmentRecommendations
    String followUpRequirements
    String additionalNotes
}

class Referral {
    ID referralId
    String clinicalReason
    String priority
    String status
}

class BookingInterface {
    <<Boundary>>
    +identification(firstName, lastName, insuranceNumber)
    +requestAppointment(scheduleId, serviceId)
}

class AppointmentController {
    <<Controller>>
    +identifyPatient(firstName, lastName, insuranceNumber)
    +requestAppointment(patientId, scheduleId, serviceId)
}

class PatientRepository {
    <<Repository>>
    +loadPatients(file)
    +identifyPatient(firstName, lastName, insuranceNumber)
    +identifyPatient(patientId)
}

class AppointmentService {
    <<Service>>
    +loadMedicalServices(file)
    +medicalServices()
    +appointmentsForPatient(patientId)
    +isAvailable(schedule)
    +createAppointment(patient, schedule, professional, serviceId)
}

class HealthcareProfessionalSchedule {
    <<Service>>
    +loadClinicLocations(file)
    +importAvailability(file, defaultLocationId)
    +exportAvailability(file)
    +clinicLocations()
    +healthcareProfessionals()
    +specialties()
    +selectProfessional(professionalId)
    +makeAvailability(professionalId, locationId, startDate, endDate, repetitionPattern, startTime, endTime)
    +searchAvailability(specialtyId, startDate, endDate)
    +searchAvailabilityForProfessional(professionalId, startDate, endDate)
}

class AppointmentExportInterface {
    <<Boundary>>
    +selectProfessional(professionalId, startDate)
    +selectPatient(patientId, startDate)
    +selectReferralType(referralType, startDate)
    +downloadCalendar()
}

class AppointmentExportController {
    <<Controller>>
    +exportAppointments(criteria)
}

class AppointmentExportCriteria {
    <<Value Object>>
    String selectionType
    ID selectionId
    String referralType
    Date startDate
}

class AppointmentExportService {
    <<Service>>
    +exportAppointments(criteria)
    +findMatchingAppointments(criteria, startDate)
    +toSafeCalendarEvents(appointments, selectionType)
}

class CalendarExportEvent {
    <<Value Object>>
    String summary
    DateTime startTime
    DateTime endTime
    String location
}

class CalendarFile {
    <<Value Object>>
    String fileName
    String contentType
    Bytes content
}

class ICalendarGateway {
    <<Gateway>>
    +createCalendar(events)
}

class ICalendar4jGateway {
    <<Adapter>>
    +createCalendar(events)
}

class iCal4j {
    <<External Library>>
}

class ExternalCalendarApplication {
    <<External System>>
}

class RAMQ {
    <<External System>>
}

class Pharmacy {
    <<External System>>
}

HealthcareProfessional "0..*" -- "0..*" Specialty
HealthcareProfessional "1" -- "0..*" Schedule
HealthcareProfessional "0..*" -- "1..*" ClinicLocation
ClinicLocation "1" -- "0..*" Schedule
AdministrativeStaff "0..*" -- "1..*" ClinicLocation

Patient "1" -- "0..*" AppointmentRequest
AdministrativeStaff "0..1" -- "0..*" AppointmentRequest
AppointmentRequest "1" -- "0..1" Appointment
AppointmentRequest "1" -- "0..1" WaitlistEntry
Patient "1" -- "0..*" Appointment
HealthcareProfessional "1" -- "0..*" Appointment
MedicalService "1" -- "0..*" Appointment

Patient "1" -- "0..*" WaitlistEntry
HealthcareProfessional "0..1" -- "0..*" WaitlistEntry
Specialty "0..1" -- "0..*" WaitlistEntry
AdministrativeStaff "0..*" -- "0..*" WaitlistEntry
WaitlistEntry "1" -- "0..*" AppointmentOffer
Schedule "1" -- "0..*" AppointmentOffer
AdministrativeStaff "1" -- "0..*" AppointmentOffer
AppointmentOffer "0..1" -- "0..1" Appointment

MedicalService "1" -- "0..*" ResourceRequirement
Resource "1" -- "0..*" ResourceRequirement
Appointment "1" -- "0..*" ResourceAllocation
Resource "1" -- "0..*" ResourceAllocation
Appointment "1" -- "0..1" Consultation
HealthcareProfessional "1" -- "0..*" Consultation
Patient "1" -- "0..*" Consultation
Consultation "1" -- "0..1" ClinicalRecord
Patient "1" -- "0..*" Referral
HealthcareProfessional "1" -- "0..*" Referral
Specialty "0..1" -- "0..*" Referral
Referral "0..1" -- "0..*" Appointment

BookingInterface --> AppointmentController : submits booking
AppointmentController ..> PatientRepository : identifies patient
AppointmentController ..> HealthcareProfessionalSchedule : finds schedule
AppointmentController ..> AppointmentService : books appointment
PatientRepository ..> Patient : loads and identifies
HealthcareProfessionalSchedule ..> HealthcareProfessional : selects
HealthcareProfessionalSchedule ..> Schedule : creates and searches
AppointmentService ..> Appointment : creates
AppointmentService ..> AppointmentRequest : creates

AdministrativeStaff --> AppointmentExportInterface : requests export
AppointmentExportInterface --> AppointmentExportController : submits criteria
AppointmentExportController --> AppointmentExportService : exports appointments
AppointmentExportController ..> AppointmentExportCriteria : creates
AppointmentExportService ..> Appointment : selects matching appointments
AppointmentExportService ..> Patient : applies privacy rules
AppointmentExportService ..> HealthcareProfessional : applies selection and privacy rules
AppointmentExportService ..> Referral : filters by referral type
AppointmentExportService ..> CalendarExportEvent : creates safe events
AppointmentExportService --> ICalendarGateway : requests calendar creation
ICalendar4jGateway ..|> ICalendarGateway : implements
ICalendar4jGateway ..> iCal4j : serializes iCalendar
ICalendarGateway ..> CalendarFile : returns
AppointmentExportInterface ..> CalendarFile : downloads
CalendarFile ..> ExternalCalendarApplication : imported by user
ClinicalRecord ..> RAMQ : electronic transfer excluded
ClinicalRecord ..> Pharmacy : electronic transfer excluded
```

### Sample iCalendar Export Sequence

```mermaid
sequenceDiagram
    actor Staff as Administrative Staff
    participant UI as AppointmentExportInterface
    participant Controller as AppointmentExportController
    participant Service as AppointmentExportService
    participant Criteria as AppointmentExportCriteria
    participant Appointment as Appointment
    participant Gateway as ICalendarGateway
    participant Adapter as ICalendar4jGateway
    participant iCal4j
    participant CalendarFile

    Staff->>UI: selectPatient(patientId, startDate)
    UI->>Controller: exportAppointments(criteria)
    Controller->>Criteria: create selection criteria
    Criteria-->>Controller: criteria
    Controller->>Service: exportAppointments(criteria)
    Service->>Appointment: find matching future non-cancelled appointments
    Appointment-->>Service: matching appointments
    Service->>Service: omit confidential fields and professional-calendar patient names
    Service->>Service: create safe CalendarExportEvent list
    Service->>Gateway: createCalendar(events)
    Gateway->>Adapter: createCalendar(events)
    Adapter->>iCal4j: serialize iCalendar data
    iCal4j-->>Adapter: .ics text
    Adapter-->>Gateway: CalendarFile
    Gateway-->>Service: CalendarFile
    Service-->>Controller: CalendarFile
    Controller-->>UI: CalendarFile
    UI-->>Staff: download .ics file
```

## Previous Version: Separate Domain and Design Views

```mermaid
---
config:
  layout: elk
  elk:
    mergeEdges: false
  class:
    hideEmptyMembersBox: true
---

classDiagram
direction TB

%% =========================
%% DOMAIN OBJECTS
%% =========================

class Patient {
    <<Object>>
    ID patientId
    String firstName
    String lastName
    Date dateOfBirth
    String phoneNumber
    String insuranceNumber
}

class HealthcareProfessional {
    <<Object>>
    ID professionalId
    String firstName
    String lastName
    String professionalInformation
}

class AdministrativeStaff {
    <<Object>>
    ID staffId
}

class Specialty {
    <<Object>>
    ID specialtyId
    String name
}

class Schedule {
    <<Object>>
    ID scheduleId
    DateTime startTime
    DateTime endTime
}

class ClinicLocation {
    <<Object>>
    ID locationId
    String name
    String address
}

class AppointmentRequest {
    <<Object>>
    ID requestId
    DateTime requestedAt
    String status
}

class Appointment {
    <<Object>>
    ID appointmentId
    DateTime startTime
    DateTime endTime
    String status
}

class WaitlistEntry {
    <<Object>>
    ID waitlistEntryId
    DateTime requestedAt
    Date preferredStartDate
    Date preferredEndDate
    Integer priority
    String status
    DateTime removedAt
}

class AppointmentOffer {
    <<Object>>
    ID offerId
    DateTime offeredAt
    String channel
    String outcome
    DateTime respondedAt
}

class MedicalService {
    <<Object>>
    ID serviceId
    String name
    String description
}

class Resource {
    <<Object>>
    ID resourceId
    String name
    String resourceType
    String status
}

class Consultation {
    <<Object>>
    ID consultationId
    DateTime consultationDate
}

class ClinicalRecord {
    <<Object>>
    ID clinicalRecordId
    String observations
    String diagnosis
    String treatmentRecommendations
    String followUpRequirements
    String additionalNotes
}

class Referral {
    <<Object>>
    ID referralId
    String clinicalReason
    String priority
    String status
}

%% =========================
%% DESIGN CLASSES
%% =========================

class BookingInterface {
    <<Boundary>>
    +requestAppointment(startTime, endTime)
    +requestAppointmentForPatient(patientId, startTime, endTime)
    +displayOperationResult()
}

class AppointmentController {
    <<Controller>>
    +requestAppointment(patientId, startTime, endTime)
    +cancelAppointment()
    +registerArrival(appointmentId)
}

class PatientRepository {
    <<Repository>>
    +identifyPatient(patientId)
    +searchPatient(insuranceNumber)
}

class AppointmentRepository {
    <<Repository>>
    +save(appointment)
    +findById(appointmentId)
    +findMatchingAppointments(criteria, startDate)
}

class DataMapper {
    <<Data Mapper>>
    +toDomainObject(record)
    +toDataRecord(entity)
}

class DataSource {
    <<Data Source>>
    +getConnection()
}

class AppointmentService {
    <<Expert>>
    +createAppointment()
    +validateAppointment()
    +cancelAppointment()
}

class HealthcareProfessionalSchedule {
    <<Expert>>
    +searchAvailability()
    +retrieveAvailableSlots()
    +makeAvailability()
    +selectProfessional()
}

class ResourceService {
    <<Expert>>
    +checkRequiredResources(startTime, endTime)
}

class WaitingListService {
    <<Expert>>
    +registerOnWaitlist(patient, criteria)
    +listEligiblePatients()
    +offerAppointment()
    +acceptOffer()
    +declineOffer()
    +removeFromWaitingList()
}

class ConsultationInterface {
    <<Boundary>>
    +startConsultation(appointmentId)
    +recordClinicalInformation(details)
    +requestFollowUpAppointment(startTime, endTime)
    +endConsultation(additionalNotes)
}

class ConsultationController {
    <<Controller>>
    +startConsultation(appointmentId, professional)
    +recordClinicalInformation(details)
    +requestFollowUpAppointment(startTime, endTime)
    +endConsultation(additionalNotes)
}

class ConsultationService {
    <<Expert>>
    +startConsultation(appointmentId, professional)
    +recordClinicalInformation(details)
    +requestFollowUpAppointment(startTime, endTime)
    +endConsultation(additionalNotes)
}

class ReferralInterface {
    <<Boundary>>
    +searchPatient(insuranceNumber)
    +selectPatient(patientId)
    +createReferral(clinicalReason, priority, specialtyId)
}

class ReferralController {
    <<Controller>>
    +searchPatient(insuranceNumber)
    +selectPatient(patientId)
    +createReferral(clinicalReason, priority, specialtyId, professional)
    -validateReferralInformation(clinicalReason, priority)
}

class ReferralService {
    <<Expert>>
    +createReferral(patient, professional, specialtyId, clinicalReason, priority)
    +validateReferralInformation(clinicalReason, priority)
}

class AppointmentExportInterface {
    <<Boundary>>
    +selectProfessional(professionalId, startDate)
    +selectPatient(patientId, startDate)
    +selectReferralType(referralType, startDate)
    +downloadCalendar()
}

class AppointmentExportController {
    <<Controller>>
    +exportAppointments(criteria)
}

class AppointmentExportCriteria {
    <<Value Object>>
    String selectionType
    ID selectionId
    String referralType
    Date startDate
}

class AppointmentExportService {
    <<Expert>>
    +exportAppointments(criteria)
    +findMatchingAppointments(criteria, startDate)
    +toSafeCalendarEvents(appointments, selectionType)
}

class CalendarExportEvent {
    <<Value Object>>
    String summary
    DateTime startTime
    DateTime endTime
    String location
}

class CalendarFile {
    <<Value Object>>
    String fileName
    String contentType
    Bytes content
}

class ICalendarGateway {
    <<Gateway>>
    +createCalendar(events)
}

class ICalendar4jGateway {
    <<Adapter>>
    +createCalendar(events)
}

class iCal4j {
    <<External Dependency>>
}

%% =========================
%% DOMAIN ASSOCIATIONS
%% =========================

HealthcareProfessional "0..*" -- "0..*" Specialty
HealthcareProfessional "1" -- "0..*" Schedule
HealthcareProfessional "0..*" -- "1..*" ClinicLocation
ClinicLocation "1" -- "0..*" Schedule
AdministrativeStaff "0..*" -- "1..*" ClinicLocation

Patient "1" -- "0..*" AppointmentRequest
AdministrativeStaff "0..1" -- "0..*" AppointmentRequest
AppointmentRequest "1" -- "0..1" Appointment

Patient "1" -- "0..*" Appointment
HealthcareProfessional "1" -- "0..*" Appointment
MedicalService "1" -- "0..*" Appointment

Patient "1" -- "0..*" WaitlistEntry
HealthcareProfessional "0..1" -- "0..*" WaitlistEntry
Specialty "0..1" -- "0..*" WaitlistEntry
AdministrativeStaff "0..*" -- "0..*" WaitlistEntry
WaitlistEntry "1" -- "0..*" AppointmentOffer
Schedule "1" -- "0..*" AppointmentOffer
AdministrativeStaff "1" -- "0..*" AppointmentOffer
AppointmentOffer "0..1" -- "0..1" Appointment

MedicalService "0..*" -- "0..*" Resource

Appointment "1" -- "0..1" Consultation
HealthcareProfessional "1" -- "0..*" Consultation
Patient "1" -- "0..*" Consultation
Consultation "1" -- "0..1" ClinicalRecord

Patient "1" -- "0..*" Referral
HealthcareProfessional "1" -- "0..*" Referral
Specialty "0..1" -- "0..*" Referral
Referral "0..1" -- "0..*" Appointment

%% =========================
%% DEPENDENCIES
%% =========================

BookingInterface --> AppointmentController : submits requests

AppointmentController ..> PatientRepository : uses
AppointmentController ..> AppointmentService : uses
AppointmentController ..> HealthcareProfessionalSchedule : uses
AppointmentController ..> ResourceService : uses
AppointmentController ..> WaitingListService : uses

PatientRepository ..> Patient : manages
PatientRepository ..> DataMapper : maps stored patient data
PatientRepository ..> DataSource : accesses storage

AppointmentService ..> Appointment : manages
AppointmentService ..> AppointmentRequest : manages
AppointmentService ..> AppointmentRepository : persists and retrieves

HealthcareProfessionalSchedule ..> HealthcareProfessional : accesses
HealthcareProfessionalSchedule ..> Schedule : manages
HealthcareProfessionalSchedule ..> Specialty : accesses
HealthcareProfessionalSchedule ..> ClinicLocation : accesses

ResourceService ..> Resource : checks availability
ResourceService ..> MedicalService : checks requirements

WaitingListService ..> WaitlistEntry : manages
WaitingListService ..> AppointmentOffer : manages
WaitingListService ..> HealthcareProfessionalSchedule : uses
WaitingListService ..> AppointmentService : uses

AppointmentRepository ..> DataMapper : maps appointments
AppointmentRepository ..> DataSource : accesses storage
AppointmentRepository ..> Appointment : persists and retrieves
DataMapper ..> DataSource : reads and writes records

ConsultationInterface --> ConsultationController : submits requests
ConsultationController ..> ConsultationService : uses
ConsultationService ..> Appointment : verifies and completes
ConsultationService ..> Consultation : manages
ConsultationService ..> ClinicalRecord : manages
ConsultationService ..> HealthcareProfessionalSchedule : checks follow-up availability
ConsultationService ..> AppointmentService : books follow-ups

ReferralInterface --> ReferralController : submits requests
ReferralController ..> PatientRepository : looks up patients
ReferralController ..> ReferralService : uses
ReferralService ..> Referral : manages
ReferralService ..> Patient : accesses
ReferralService ..> HealthcareProfessional : accesses
ReferralService ..> Specialty : accesses

AppointmentExportInterface --> AppointmentExportController : submits export criteria
AppointmentExportController ..> AppointmentExportService : uses
AppointmentExportController ..> AppointmentExportCriteria : creates
AppointmentExportService ..> AppointmentRepository : finds matching appointments
AppointmentExportService ..> ICalendarGateway : creates calendar file
AppointmentExportService ..> CalendarExportEvent : creates safe events
ICalendar4jGateway ..|> ICalendarGateway : implements
ICalendar4jGateway ..> iCal4j : uses for serialization
ICalendarGateway ..> CalendarFile : returns

```
