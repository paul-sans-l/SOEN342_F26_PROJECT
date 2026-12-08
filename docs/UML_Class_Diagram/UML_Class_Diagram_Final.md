# Partial UML Class Diagram

The diagram combines the domain model and the design classes in one view. Domain associations,
presentation-to-service dependencies, and service responsibilities are shown together.

Consultation follow-ups use an approved `AppointmentRequest` linked to a confirmed `Appointment`.
`ResourceAllocation` links each allocated `Resource` to an `Appointment` so that resource bookings can be checked for overlap. The persistence layer uses repositories (`PatientRepository`, `AppointmentRepository`, `ScheduleRepository`,
`MedicalServiceRepository`, `ReferralRepository`, `ResourceRepository`) for storage access, a data mapper for object-relational mapping, and a data source to provide database
connections.

Administrative staff can export appointments matching one professional, one patient, or a referral
type. The optional start date defaults to the current date; cancelled and earlier appointments are
excluded. `AppointmentExportService` maps appointments to events containing only a summary (the medical service name) and the
start and end times, omitting patient names for professional calendars and excluding RAMQ numbers, insurance
details, diagnoses, and other confidential medical information. `ICalendarGateway` isolates the
domain from iCal4j; its adapter handles library-specific calendar creation and serialization. It is the Gateway in the Gateway pattern.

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
direction LR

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

class ResourceAllocation {
    <<Object>>
    ID allocationId
    DateTime allocatedAt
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
    String referralType
}

%% =========================
%% PRESENTATION AND DESIGN CLASSES
%% =========================

class Main {
    <<Console>>
    +run()
}

class BookingInterface {
    <<Boundary>>
    +identification(firstName, lastName, insuranceNumber)
    +requestAppointment(scheduleId, serviceId, referralId)
    +registerArrival(appointmentId)
}

class AppointmentController {
    <<Controller>>
    +requestAppointment(patientId, scheduleId, serviceId, referralId)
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
    +findByPatient(patientId)
    +findMatchingAppointments(criteria)
}

class ScheduleRepository {
    <<Repository>>
    +saveLocations(locations)
    +saveAvailability(specialties, professionals, schedules)
    +saveSchedules(schedules)
    +findAllLocations()
    +findAllSpecialties()
    +findAllProfessionals()
    +findAllSchedules()
}

class MedicalServiceRepository {
    <<Repository>>
    +saveAll(services)
    +findAll()
    +findById(serviceId)
}

class ReferralRepository {
    <<Repository>>
    +save(referral)
    +findById(referralId)
    +findAll()
    +existsWithType(referralType)
}

class ConsultationRepository {
    <<Repository>>
    +saveConsultation(consultation)
    +saveClinicalRecord(clinicalRecord)
    +findConsultationByAppointment(appointment)
    +findClinicalRecordByConsultation(consultationId)
}

class ResourceRepository {
    <<Repository>>
    +saveResource(resource)
    +saveRequirement(serviceId, resourceId, quantity)
    +findRequiredResources(serviceId)
    +saveAllocations(appointmentId, resources, allocatedAt)
    +isBooked(resourceId, startTime, endTime)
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
    +validateAppointment(appointment, schedule)
    +registerArrival(appointmentId)
    +updateStatus(appointmentId, status)
    +cancelAppointment()
}

class HealthcareProfessionalSchedule {
    <<Expert>>
    +searchAvailability()
    +retrieveAvailableSlots()
    +makeAvailability()
    +selectProfessional()
    +findSpecialty(specialtyId)
    +findProfessional(professionalId)
}

class ResourceService {
    <<Expert>>
    +checkRequiredResources(serviceId, startTime, endTime)
    +allocate(appointmentId, resources)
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
    +identifyProfessional(professionalId)
    +startConsultation(appointmentId)
    +recordClinicalInformation(observations, diagnosis, treatmentRecommendations, followUpRequirements)
    +requestFollowUpAppointment(startTime, endTime)
    +endConsultation(additionalNotes)
}

class ConsultationController {
    <<Controller>>
    +startConsultation(appointmentId, professionalId)
    +recordClinicalInformation(observations, diagnosis, treatmentRecommendations, followUpRequirements)
    +requestFollowUpAppointment(startTime, endTime)
    +endConsultation(additionalNotes)
}

class ConsultationService {
    <<Expert>>
    +startConsultation(appointmentId, professionalId)
    +recordClinicalInformation(observations, diagnosis, treatmentRecommendations, followUpRequirements)
    +requestFollowUpAppointment(startTime, endTime)
    +endConsultation(additionalNotes)
}

class ReferralInterface {
    <<Boundary>>
    +searchPatient(insuranceNumber)
    +selectPatient(patientId)
    +createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType)
}

class ReferralController {
    <<Controller>>
    +searchPatient(insuranceNumber)
    +selectPatient(patientId)
    +createReferral(clinicalReason, priority, specialtyId, requestedProfessionalId, referralType, professional)
    -validateReferralInformation(clinicalReason, priority, specialtyId, requestedProfessionalId)
}

class ReferralService {
    <<Expert>>
    +createReferral(patient, professional, specialtyId, requestedProfessionalId, clinicalReason, priority, referralType)
    +validateReferralInformation(clinicalReason, priority, specialtyId, requestedProfessionalId)
}

class AppointmentExportInterface {
    <<Boundary>>
    +selectProfessional(professionalId, startDate)
    +selectPatient(patientId, startDate)
    +selectReferralType(referralType, startDate)
    +downloadCalendar(directory)
}

class AppointmentExportController {
    <<Controller>>
    +exportAppointments(selectionType, selection, startDate)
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
    +toSafeCalendarEvents(appointments, selectionType)
}

class CalendarExportEvent {
    <<Value Object>>
    String summary
    DateTime startTime
    DateTime endTime
}

class CalendarFile {
    <<Value Object>>
    String fileName
    String contentType
    String content
}

class ICalendarGateway {
    <<interface>>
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
Appointment "1" -- "0..*" ResourceAllocation : has
Resource "1" -- "0..*" ResourceAllocation : reserves

Appointment "1" -- "0..1" Consultation
HealthcareProfessional "1" -- "0..*" Consultation
Patient "1" -- "0..*" Consultation
Consultation "1" -- "0..1" ClinicalRecord

Patient "1" -- "0..*" Referral
HealthcareProfessional "1" -- "0..*" Referral : referring professional
HealthcareProfessional "0..1" -- "0..*" Referral : requested professional
Specialty "0..1" -- "0..*" Referral : requested specialty
Referral "0..1" -- "0..*" Appointment

%% =========================
%% DESIGN DEPENDENCIES
%% =========================

Main --> BookingInterface : starts booking and arrival
Main --> ReferralInterface : starts referrals
Main --> ConsultationInterface : starts consultations
Main --> AppointmentExportInterface : starts exports

BookingInterface --> AppointmentController : submits requests

AppointmentController ..> PatientRepository : uses
AppointmentController ..> AppointmentService : uses
AppointmentController ..> HealthcareProfessionalSchedule : uses
AppointmentController ..> ResourceService : uses
AppointmentController ..> WaitingListService : uses
AppointmentController ..> ReferralRepository : looks up referrals

PatientRepository ..> Patient : manages
PatientRepository ..> DataMapper : maps stored patient data
PatientRepository ..> DataSource : accesses storage

AppointmentService ..> Appointment : manages
AppointmentService ..> AppointmentRequest : manages
AppointmentService ..> AppointmentRepository : persists and retrieves
AppointmentService ..> MedicalServiceRepository : loads services

HealthcareProfessionalSchedule ..> HealthcareProfessional : accesses
HealthcareProfessionalSchedule ..> Schedule : manages
HealthcareProfessionalSchedule ..> Specialty : accesses
HealthcareProfessionalSchedule ..> ClinicLocation : accesses
HealthcareProfessionalSchedule ..> ScheduleRepository : persists and retrieves

ResourceService ..> Resource : checks availability
ResourceService ..> MedicalService : checks requirements
ResourceService ..> ResourceAllocation : allocates and checks
ResourceService ..> ResourceRepository : persists and retrieves

WaitingListService ..> WaitlistEntry : manages
WaitingListService ..> AppointmentOffer : manages
WaitingListService ..> HealthcareProfessionalSchedule : uses
WaitingListService ..> AppointmentService : uses

AppointmentRepository ..> DataMapper : maps appointments
AppointmentRepository ..> DataSource : accesses storage
AppointmentRepository ..> Appointment : persists and retrieves
DataMapper ..> DataSource : reads and writes records
ScheduleRepository ..> DataMapper : maps schedules
ScheduleRepository ..> DataSource : accesses storage
MedicalServiceRepository ..> DataMapper : maps services
MedicalServiceRepository ..> DataSource : accesses storage
ReferralRepository ..> DataMapper : maps referrals
ReferralRepository ..> DataSource : accesses storage
ResourceRepository ..> DataMapper : maps resources
ResourceRepository ..> DataSource : accesses storage

ConsultationInterface --> ConsultationController : submits requests
ConsultationController ..> ConsultationService : uses
ConsultationService ..> Appointment : verifies and completes
ConsultationService ..> Consultation : manages
ConsultationService ..> ClinicalRecord : manages
ConsultationService ..> HealthcareProfessionalSchedule : checks follow-up availability
ConsultationService ..> AppointmentService : books follow-ups
ConsultationService ..> ConsultationRepository : persists and retrieves
ConsultationRepository ..> DataMapper : maps consultations
ConsultationRepository ..> DataSource : accesses storage

ReferralInterface --> ReferralController : submits requests
ReferralController ..> PatientRepository : looks up patients
ReferralController ..> ReferralService : uses
ReferralService ..> Referral : manages
ReferralService ..> Patient : accesses
ReferralService ..> HealthcareProfessional : accesses
ReferralService ..> Specialty : accesses
ReferralService ..> ReferralRepository : persists and retrieves
ReferralService ..> HealthcareProfessionalSchedule : identifies specialty and professional

AppointmentExportInterface --> AppointmentExportController : submits export criteria
AppointmentExportController ..> AppointmentExportService : uses
AppointmentExportController ..> AppointmentExportCriteria : creates
AppointmentExportController ..> PatientRepository : checks the patient exists
AppointmentExportController ..> HealthcareProfessionalSchedule : checks the professional exists
AppointmentExportController ..> ReferralRepository : checks the referral type exists
AppointmentExportService ..> AppointmentRepository : finds matching appointments
AppointmentExportService ..> ICalendarGateway : creates calendar file
AppointmentExportService ..> CalendarExportEvent : creates safe events
ICalendar4jGateway ..|> ICalendarGateway : implements
ICalendar4jGateway ..> iCal4j : uses for serialization
ICalendarGateway ..> CalendarFile : returns
```
