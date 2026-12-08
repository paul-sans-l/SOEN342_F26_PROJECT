# System Data Model

This is the relational (SQLite) model of the persistent domain classes in the [Iteration III class diagram](../UML_Class_Diagram/UML_Class_Diagram_Final.md). Each persistent class maps to one table. `ResourceRequirement` comes from the [Iteration II domain model](../UML_Domain_Model/UML_Domain_model.md) and refines the many-to-many association between `MedicalService` and `Resource`.

The model uses three Object-Relational Structural Patterns. Identity Field gives every table a surrogate integer primary key. Foreign Key Mapping represents one-to-many and one-to-one associations with a foreign key column. Association Table Mapping represents many-to-many associations with a table of two foreign keys.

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
%% TABLES
%% =========================

class patient {
    <<table>>
    PK INTEGER patient_id
    TEXT first_name
    TEXT last_name
    TEXT date_of_birth
    TEXT phone_number
    TEXT insurance_number
}

class healthcare_professional {
    <<table>>
    PK INTEGER professional_id
    TEXT first_name
    TEXT last_name
    TEXT professional_information
}

class administrative_staff {
    <<table>>
    PK INTEGER staff_id
}

class specialty {
    <<table>>
    PK INTEGER specialty_id
    TEXT name
}

class clinic_location {
    <<table>>
    PK INTEGER location_id
    TEXT name
    TEXT address
}

class schedule {
    <<table>>
    PK INTEGER schedule_id
    FK INTEGER professional_id
    FK INTEGER location_id
    TEXT start_time
    TEXT end_time
}

class appointment_request {
    <<table>>
    PK INTEGER request_id
    FK INTEGER patient_id
    FK INTEGER staff_id
    TEXT requested_at
    TEXT status
}

class appointment {
    <<table>>
    PK INTEGER appointment_id
    FK INTEGER request_id
    FK INTEGER offer_id
    FK INTEGER referral_id
    FK INTEGER patient_id
    FK INTEGER professional_id
    FK INTEGER service_id
    TEXT start_time
    TEXT end_time
    TEXT status
}

class waitlist_entry {
    <<table>>
    PK INTEGER waitlist_entry_id
    FK INTEGER patient_id
    FK INTEGER professional_id
    FK INTEGER specialty_id
    TEXT requested_at
    TEXT preferred_start_date
    TEXT preferred_end_date
    INTEGER priority
    TEXT status
    TEXT removed_at
}

class appointment_offer {
    <<table>>
    PK INTEGER offer_id
    FK INTEGER waitlist_entry_id
    FK INTEGER schedule_id
    FK INTEGER staff_id
    TEXT offered_at
    TEXT channel
    TEXT outcome
    TEXT responded_at
}

class medical_service {
    <<table>>
    PK INTEGER service_id
    TEXT name
    TEXT description
}

class resource {
    <<table>>
    PK INTEGER resource_id
    TEXT name
    TEXT resource_type
    TEXT status
}

class resource_requirement {
    <<table>>
    PK INTEGER requirement_id
    FK INTEGER service_id
    FK INTEGER resource_id
    INTEGER quantity
}

class resource_allocation {
    <<table>>
    PK INTEGER allocation_id
    FK INTEGER appointment_id
    FK INTEGER resource_id
    TEXT allocated_at
    TEXT status
}

class consultation {
    <<table>>
    PK INTEGER consultation_id
    FK INTEGER appointment_id
    FK INTEGER professional_id
    FK INTEGER patient_id
    TEXT consultation_date
}

class clinical_record {
    <<table>>
    PK INTEGER clinical_record_id
    FK INTEGER consultation_id
    TEXT observations
    TEXT diagnosis
    TEXT treatment_recommendations
    TEXT follow_up_requirements
    TEXT additional_notes
}

class referral {
    <<table>>
    PK INTEGER referral_id
    FK INTEGER patient_id
    FK INTEGER referring_professional_id
    FK INTEGER requested_professional_id
    FK INTEGER requested_specialty_id
    TEXT clinical_reason
    TEXT priority
    TEXT status
    TEXT referral_type
}

class professional_specialty {
    <<table>>
    PK FK INTEGER professional_id
    PK FK INTEGER specialty_id
}

class professional_clinic_location {
    <<table>>
    PK FK INTEGER professional_id
    PK FK INTEGER location_id
}

class staff_clinic_location {
    <<table>>
    PK FK INTEGER staff_id
    PK FK INTEGER location_id
}

class staff_waitlist_entry {
    <<table>>
    PK FK INTEGER staff_id
    PK FK INTEGER waitlist_entry_id
}

%% =========================
%% FOREIGN KEY MAPPING
%% =========================

healthcare_professional "1" -- "0..*" schedule : professional_id
clinic_location "1" -- "0..*" schedule : location_id

patient "1" -- "0..*" appointment_request : patient_id
administrative_staff "0..1" -- "0..*" appointment_request : staff_id
appointment_request "1" -- "0..1" appointment : request_id

patient "1" -- "0..*" appointment : patient_id
healthcare_professional "1" -- "0..*" appointment : professional_id
medical_service "1" -- "0..*" appointment : service_id
referral "0..1" -- "0..*" appointment : referral_id
appointment_offer "0..1" -- "0..1" appointment : offer_id

patient "1" -- "0..*" waitlist_entry : patient_id
healthcare_professional "0..1" -- "0..*" waitlist_entry : professional_id
specialty "0..1" -- "0..*" waitlist_entry : specialty_id
waitlist_entry "1" -- "0..*" appointment_offer : waitlist_entry_id
schedule "1" -- "0..*" appointment_offer : schedule_id
administrative_staff "1" -- "0..*" appointment_offer : staff_id

medical_service "1" -- "0..*" resource_requirement : service_id
resource "1" -- "0..*" resource_requirement : resource_id
appointment "1" -- "0..*" resource_allocation : appointment_id
resource "1" -- "0..*" resource_allocation : resource_id

appointment "1" -- "0..1" consultation : appointment_id
healthcare_professional "1" -- "0..*" consultation : professional_id
patient "1" -- "0..*" consultation : patient_id
consultation "1" -- "0..1" clinical_record : consultation_id

patient "1" -- "0..*" referral : patient_id
healthcare_professional "1" -- "0..*" referral : referring_professional_id
healthcare_professional "0..1" -- "0..*" referral : requested_professional_id
specialty "0..1" -- "0..*" referral : requested_specialty_id

%% =========================
%% ASSOCIATION TABLE MAPPING
%% =========================

healthcare_professional "1" -- "0..*" professional_specialty : professional_id
specialty "1" -- "0..*" professional_specialty : specialty_id

healthcare_professional "1" -- "0..*" professional_clinic_location : professional_id
clinic_location "1" -- "0..*" professional_clinic_location : location_id

administrative_staff "1" -- "0..*" staff_clinic_location : staff_id
clinic_location "1" -- "0..*" staff_clinic_location : location_id

administrative_staff "1" -- "0..*" staff_waitlist_entry : staff_id
waitlist_entry "1" -- "0..*" staff_waitlist_entry : waitlist_entry_id
```

## SQLite type mapping

| Class diagram type | SQLite storage class |
| --- | --- |
| ID | INTEGER |
| String | TEXT |
| Integer | INTEGER |
| Decimal | REAL |
| Date, DateTime | TEXT (ISO-8601) |

## Nullability and constraints

A foreign key is NOT NULL when the referenced side of the association has multiplicity `1`, and NULL is allowed when it has `0..1`. A foreign key in a one-to-zero-or-one association is also UNIQUE. Primary keys are NOT NULL and UNIQUE. Association table columns are NOT NULL because they form the primary key.

| Table | Column | Rule | Source |
| --- | --- | --- | --- |
| schedule | professional_id | NOT NULL | HealthcareProfessional `1` -- `0..*` Schedule |
| schedule | location_id | NOT NULL | ClinicLocation `1` -- `0..*` Schedule |
| appointment_request | patient_id | NOT NULL | Patient `1` -- `0..*` AppointmentRequest |
| appointment_request | staff_id | NULL allowed | AdministrativeStaff `0..1` -- `0..*` AppointmentRequest |
| appointment | request_id | NOT NULL, UNIQUE | AppointmentRequest `1` -- `0..1` Appointment |
| appointment | offer_id | NULL allowed, UNIQUE | AppointmentOffer `0..1` -- `0..1` Appointment |
| appointment | referral_id | NULL allowed | Referral `0..1` -- `0..*` Appointment |
| appointment | patient_id | NOT NULL | Patient `1` -- `0..*` Appointment |
| appointment | professional_id | NOT NULL | HealthcareProfessional `1` -- `0..*` Appointment |
| appointment | service_id | NOT NULL | MedicalService `1` -- `0..*` Appointment |
| waitlist_entry | patient_id | NOT NULL | Patient `1` -- `0..*` WaitlistEntry |
| waitlist_entry | professional_id | NULL allowed | HealthcareProfessional `0..1` -- `0..*` WaitlistEntry |
| waitlist_entry | specialty_id | NULL allowed | Specialty `0..1` -- `0..*` WaitlistEntry |
| appointment_offer | waitlist_entry_id | NOT NULL | WaitlistEntry `1` -- `0..*` AppointmentOffer |
| appointment_offer | schedule_id | NOT NULL | Schedule `1` -- `0..*` AppointmentOffer |
| appointment_offer | staff_id | NOT NULL | AdministrativeStaff `1` -- `0..*` AppointmentOffer |
| resource_requirement | service_id | NOT NULL | MedicalService `1` -- `0..*` ResourceRequirement |
| resource_requirement | resource_id | NOT NULL | Resource `1` -- `0..*` ResourceRequirement |
| resource_allocation | appointment_id | NOT NULL | Appointment `1` -- `0..*` ResourceAllocation |
| resource_allocation | resource_id | NOT NULL | Resource `1` -- `0..*` ResourceAllocation |
| consultation | appointment_id | NOT NULL, UNIQUE | Appointment `1` -- `0..1` Consultation |
| consultation | professional_id | NOT NULL | HealthcareProfessional `1` -- `0..*` Consultation |
| consultation | patient_id | NOT NULL | Patient `1` -- `0..*` Consultation |
| clinical_record | consultation_id | NOT NULL, UNIQUE | Consultation `1` -- `0..1` ClinicalRecord |
| referral | patient_id | NOT NULL | Patient `1` -- `0..*` Referral |
| referral | referring_professional_id | NOT NULL | HealthcareProfessional `1` -- `0..*` Referral (referring professional) |
| referral | requested_professional_id | NULL allowed | HealthcareProfessional `0..1` -- `0..*` Referral (requested professional) |
| referral | requested_specialty_id | NULL allowed | Specialty `0..1` -- `0..*` Referral (requested specialty) |
| appointment | (table) | CHECK (start_time < end_time) | "Every appointment must have a start time earlier than its end time." |
| referral | (table) | CHECK (referring_professional_id IS NOT NULL) | "Every referral must identify a referring professional." |
| referral | (table) | CHECK (requested_specialty_id IS NOT NULL OR requested_professional_id IS NOT NULL) | "Every referral must identify a requested specialty or professional." |

The remaining business rules (appointment within the professional's schedule availability, no double booking of a professional, and no double booking of a resource) span several rows, so they are not single-row CHECK constraints. They are specified in OCL and enforced by the domain layer.

The class diagram's lower bound of `1..*` on `HealthcareProfessional` -- `ClinicLocation` and `AdministrativeStaff` -- `ClinicLocation` (each professional and staff member works at one or more locations) cannot be expressed by the association tables alone. The domain layer enforces it when a professional or staff member is saved.

## Excluded from persistence

- `Prescription`, `Medication`, `Invoice`, and `Payment` are not persisted. Per the External Systems guideline: "the Board of Directors decided to exclude payments and prescription tracking from this implementation. This includes recording applicable fees for uninsured services, generating invoices, and implementing electronic data transfer to RAMQ, pharmacies, etc. Instead, the users are advised to use 'additional notes' (provided as a free text field) to record any additional details in textual format, when closing and finalizing the appointment." The free text is stored in `clinical_record.additional_notes`.
- `AppointmentExportCriteria`, `CalendarExportEvent`, and `CalendarFile` are value objects created during an export and are not stored.

## Referral type

`referral.referral_type` stores `Referral.referralType`. The export uses it to select appointments by referral type. Required by the Iteration III guidelines (iCal Integration): "An administrative staff may select either a professional, a patient, or a type of referral and export the matching appointments."
