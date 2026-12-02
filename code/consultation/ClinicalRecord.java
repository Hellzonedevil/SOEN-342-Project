package consultation;

import booking.Patient;

import java.util.ArrayList;
import java.util.List;

/** A patient's longitudinal collection of consultation records. */
public class ClinicalRecord {
    private final String recordId;
    private final Patient patient;
    private final List<Consultation> consultations = new ArrayList<>();

    public ClinicalRecord(String recordId, Patient patient) {
        this.recordId = recordId;
        this.patient = patient;
    }

    public String getRecordId() { return recordId; }
    public Patient getPatient() { return patient; }
    public List<Consultation> getConsultations() { return new ArrayList<>(consultations); }

    void addConsultation(Consultation consultation) {
        consultations.add(consultation);
    }
}
