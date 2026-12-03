-- SQLite schema implementing docs/UML_Data_Model/System_Data_Model.md.
-- Tables are ordered so that referenced tables are created first.

CREATE TABLE IF NOT EXISTS patient (
    patient_id INTEGER PRIMARY KEY,
    first_name TEXT,
    last_name TEXT,
    date_of_birth TEXT,
    phone_number TEXT,
    insurance_number TEXT
);

CREATE TABLE IF NOT EXISTS healthcare_professional (
    professional_id INTEGER PRIMARY KEY,
    first_name TEXT,
    last_name TEXT,
    professional_information TEXT
);

CREATE TABLE IF NOT EXISTS administrative_staff (
    staff_id INTEGER PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS specialty (
    specialty_id INTEGER PRIMARY KEY,
    name TEXT
);

CREATE TABLE IF NOT EXISTS clinic_location (
    location_id INTEGER PRIMARY KEY,
    name TEXT,
    address TEXT
);

CREATE TABLE IF NOT EXISTS schedule (
    schedule_id INTEGER PRIMARY KEY,
    professional_id INTEGER NOT NULL REFERENCES healthcare_professional(professional_id),
    location_id INTEGER NOT NULL REFERENCES clinic_location(location_id),
    start_time TEXT,
    end_time TEXT
);

CREATE TABLE IF NOT EXISTS appointment_request (
    request_id INTEGER PRIMARY KEY,
    patient_id INTEGER NOT NULL REFERENCES patient(patient_id),
    staff_id INTEGER REFERENCES administrative_staff(staff_id),
    requested_at TEXT,
    status TEXT
);

CREATE TABLE IF NOT EXISTS medical_service (
    service_id INTEGER PRIMARY KEY,
    name TEXT,
    description TEXT
);

CREATE TABLE IF NOT EXISTS waitlist_entry (
    waitlist_entry_id INTEGER PRIMARY KEY,
    patient_id INTEGER NOT NULL REFERENCES patient(patient_id),
    professional_id INTEGER REFERENCES healthcare_professional(professional_id),
    specialty_id INTEGER REFERENCES specialty(specialty_id),
    requested_at TEXT,
    preferred_start_date TEXT,
    preferred_end_date TEXT,
    priority INTEGER,
    status TEXT,
    removed_at TEXT
);

CREATE TABLE IF NOT EXISTS appointment_offer (
    offer_id INTEGER PRIMARY KEY,
    waitlist_entry_id INTEGER NOT NULL REFERENCES waitlist_entry(waitlist_entry_id),
    schedule_id INTEGER NOT NULL REFERENCES schedule(schedule_id),
    staff_id INTEGER NOT NULL REFERENCES administrative_staff(staff_id),
    offered_at TEXT,
    channel TEXT,
    outcome TEXT,
    responded_at TEXT
);

CREATE TABLE IF NOT EXISTS referral (
    referral_id INTEGER PRIMARY KEY,
    patient_id INTEGER NOT NULL REFERENCES patient(patient_id),
    referring_professional_id INTEGER NOT NULL REFERENCES healthcare_professional(professional_id),
    requested_professional_id INTEGER REFERENCES healthcare_professional(professional_id),
    requested_specialty_id INTEGER REFERENCES specialty(specialty_id),
    clinical_reason TEXT,
    priority TEXT,
    status TEXT,
    referral_type TEXT,
    CHECK (referring_professional_id IS NOT NULL),
    CHECK (requested_specialty_id IS NOT NULL OR requested_professional_id IS NOT NULL)
);

CREATE TABLE IF NOT EXISTS appointment (
    appointment_id INTEGER PRIMARY KEY,
    request_id INTEGER NOT NULL UNIQUE REFERENCES appointment_request(request_id),
    offer_id INTEGER UNIQUE REFERENCES appointment_offer(offer_id),
    referral_id INTEGER REFERENCES referral(referral_id),
    patient_id INTEGER NOT NULL REFERENCES patient(patient_id),
    professional_id INTEGER NOT NULL REFERENCES healthcare_professional(professional_id),
    service_id INTEGER NOT NULL REFERENCES medical_service(service_id),
    start_time TEXT,
    end_time TEXT,
    status TEXT,
    CHECK (start_time < end_time)
);

CREATE TABLE IF NOT EXISTS resource (
    resource_id INTEGER PRIMARY KEY,
    name TEXT,
    resource_type TEXT,
    status TEXT
);

CREATE TABLE IF NOT EXISTS resource_requirement (
    requirement_id INTEGER PRIMARY KEY,
    service_id INTEGER NOT NULL REFERENCES medical_service(service_id),
    resource_id INTEGER NOT NULL REFERENCES resource(resource_id),
    quantity INTEGER
);

CREATE TABLE IF NOT EXISTS resource_allocation (
    allocation_id INTEGER PRIMARY KEY,
    appointment_id INTEGER NOT NULL REFERENCES appointment(appointment_id),
    resource_id INTEGER NOT NULL REFERENCES resource(resource_id),
    allocated_at TEXT,
    status TEXT
);

CREATE TABLE IF NOT EXISTS consultation (
    consultation_id INTEGER PRIMARY KEY,
    appointment_id INTEGER NOT NULL UNIQUE REFERENCES appointment(appointment_id),
    professional_id INTEGER NOT NULL REFERENCES healthcare_professional(professional_id),
    patient_id INTEGER NOT NULL REFERENCES patient(patient_id),
    consultation_date TEXT
);

CREATE TABLE IF NOT EXISTS clinical_record (
    clinical_record_id INTEGER PRIMARY KEY,
    consultation_id INTEGER NOT NULL UNIQUE REFERENCES consultation(consultation_id),
    observations TEXT,
    diagnosis TEXT,
    treatment_recommendations TEXT,
    follow_up_requirements TEXT,
    additional_notes TEXT
);

CREATE TABLE IF NOT EXISTS professional_specialty (
    professional_id INTEGER NOT NULL REFERENCES healthcare_professional(professional_id),
    specialty_id INTEGER NOT NULL REFERENCES specialty(specialty_id),
    PRIMARY KEY (professional_id, specialty_id)
);

CREATE TABLE IF NOT EXISTS professional_clinic_location (
    professional_id INTEGER NOT NULL REFERENCES healthcare_professional(professional_id),
    location_id INTEGER NOT NULL REFERENCES clinic_location(location_id),
    PRIMARY KEY (professional_id, location_id)
);

CREATE TABLE IF NOT EXISTS staff_clinic_location (
    staff_id INTEGER NOT NULL REFERENCES administrative_staff(staff_id),
    location_id INTEGER NOT NULL REFERENCES clinic_location(location_id),
    PRIMARY KEY (staff_id, location_id)
);

CREATE TABLE IF NOT EXISTS staff_waitlist_entry (
    staff_id INTEGER NOT NULL REFERENCES administrative_staff(staff_id),
    waitlist_entry_id INTEGER NOT NULL REFERENCES waitlist_entry(waitlist_entry_id),
    PRIMARY KEY (staff_id, waitlist_entry_id)
);
