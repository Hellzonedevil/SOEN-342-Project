package app;

import booking.AppointmentRepository;
import booking.AvailabilityRepository;
import booking.AvailabilityService;
import booking.BookingAuditLog;
import booking.BookingService;
import booking.Patient;
import booking.PatientRepository;
import booking.ProfessionalRepository;
import calendar.CalendarExportService;
import calendar.IcsCalendarGateway;
import calendar.ReferralTypeLookup;
import csv.AvailabilityCsvExporter;
import csv.AvailabilityCsvImporter;
import consultation.ClinicalRecordRepository;
import consultation.ConsultationService;
import persistence.SqliteDatabase;
import referral.Referral;
import referral.ReferralRepository;
import referral.ReferralService;
import resource.Equipment;
import resource.HumanResourceRole;
import resource.Resource;
import resource.ResourceAllocationRepository;
import resource.ResourceAllocationService;
import resource.ResourceRepository;
import resource.Room;
import waitlist.CancellationService;
import waitlist.WaitlistRepository;
import waitlist.WaitlistService;

import java.nio.file.Path;
import java.sql.Connection;
import java.time.Clock;
import java.time.LocalDate;

/** this creates and wires the application objects for either in-memory or SQLite-backed use. */
public class AppContext implements AutoCloseable {
    private final SqliteDatabase database;
    private final PatientRepository patients;
    private final ProfessionalRepository professionals;
    private final ServiceCatalog services;
    private final AvailabilityRepository slots;
    private final AppointmentRepository appointments;
    private final InMemoryBookingCatalog catalog;
    private final AvailabilityService availabilityService;
    private final BookingService bookingService;
    private final AvailabilityCsvImporter importer;
    private final AvailabilityCsvExporter exporter;
    private final ResourceRepository resources;
    private final ResourceAllocationRepository allocations;
    private final ResourceAllocationService resourceService;
    private final CalendarExportService calendarExport;
    private final ClinicalRecordRepository clinicalRecords;
    private final ConsultationService consultationService;
    private final ReferralRepository referrals;
    private final ReferralService referralService;
    private final WaitlistRepository waitlist;
    private final WaitlistService waitlistService;
    private final CancellationService cancellationService;

    /** we wanna keep the in-memory setup used by the existing focused examples and tests */
    public AppContext() {
        this((SqliteDatabase) null);
    }

    /** Creates a persistent application context backed by the selected SQLite file. */
    public AppContext(Path databaseFile) {
        this(new SqliteDatabase(databaseFile));
    }

    private AppContext(SqliteDatabase database) {
        this.database = database;
        Connection connection = database == null ? null : database.getConnection();
        patients = new PatientRepository(connection);
        professionals = new ProfessionalRepository(connection);
        services = new ServiceCatalog(connection);
        slots = new AvailabilityRepository(connection);
        appointments = new AppointmentRepository(connection, patients);
        referrals = new ReferralRepository(connection, patients, professionals, services);
        catalog = new InMemoryBookingCatalog(professionals, services, referrals);
        availabilityService = new AvailabilityService(professionals, slots, catalog);
        resources = new ResourceRepository(connection);
        allocations = new ResourceAllocationRepository(connection, appointments, resources);
        resourceService = new ResourceAllocationService(resources, allocations);
        bookingService = new BookingService(patients, appointments, availabilityService, catalog, new BookingAuditLog(),
                resourceService);
        clinicalRecords = new ClinicalRecordRepository(connection, patients);
        consultationService = new ConsultationService(appointments, professionals, clinicalRecords, connection,
                Clock.systemDefaultZone());
        referralService = new ReferralService(patients, professionals, services, referrals);
        waitlist = new WaitlistRepository(connection, patients, professionals, services, appointments);
        waitlistService = new WaitlistService(waitlist, appointments, patients, professionals, services, referrals);
        cancellationService = new CancellationService(bookingService, waitlistService);
        importer = new AvailabilityCsvImporter(availabilityService, professionals, services);
        exporter = new AvailabilityCsvExporter(slots, professionals);
        ReferralTypeLookup referralTypes = referralId -> {
            Referral referral = referrals.findById(referralId);
            return referral == null || referral.getRequestedSpecialty() == null
                    ? null : referral.getRequestedSpecialty().getName();
        };
        calendarExport = new CalendarExportService(appointments, patients, professionals, catalog, referralTypes,
                new IcsCalendarGateway(), Clock.systemDefaultZone());
    }

    /** we're addingh the small demo patient and service set if it is not already stored. */
    public void seedDemoData() {
        addServiceIfMissing(new Service("SRV-1", "General consultation", 30, false));
        addServiceIfMissing(new Service("SRV-2", "Cardiology consultation", 60, false));
        addServiceIfMissing(new Service("SRV-3", "Orthopedic assessment", 45, false));
        addServiceIfMissing(new Service("SRV-4", "Specialist consultation (referral required)", 30, true));
        addServiceIfMissing(new Service("SRV-5", "Minor procedure", 45, false));
        addPatientIfMissing(new Patient("PAT-1", "Émilie", "Lavoie", "514-555-0101", "LAVE99010101", LocalDate.of(1999, 1, 1)));
        addPatientIfMissing(new Patient("PAT-2", "Olivier", "Côté", "514-555-0102", "COTO85061502", LocalDate.of(1985, 6, 15)));
        addPatientIfMissing(new Patient("PAT-3", "Fatima", "Benali", "438-555-0103", null, null));
        seedResources();
    }

    /** The predefined resources (Iteration II requirement) and what each service needs. */
    private void seedResources() {
        addResourceIfMissing(new Room("RES-1", "Examination room 1", "101"));
        addResourceIfMissing(new Room("RES-2", "Procedure room", "105"));
        addResourceIfMissing(new Equipment("RES-3", "ECG machine", "ECG", 1));
        addResourceIfMissing(new Equipment("RES-4", "Portable X-ray unit", "X-ray", 1));
        addResourceIfMissing(new HumanResourceRole("RES-5", "Nurse", 2));
        if (resources.findRequirements("SRV-2").isEmpty()) {
            resources.addRequirement("SRV-2", "RES-3", 1);
            resources.addRequirement("SRV-2", "RES-5", 1);
        }
        if (resources.findRequirements("SRV-3").isEmpty()) {
            resources.addRequirement("SRV-3", "RES-4", 1);
        }
        if (resources.findRequirements("SRV-5").isEmpty()) {
            resources.addRequirement("SRV-5", "RES-2", 1);
            resources.addRequirement("SRV-5", "RES-5", 2);
        }
    }

    private void addResourceIfMissing(Resource resource) {
        if (resources.findById(resource.getResourceId()) == null) {
            resources.add(resource);
        }
    }

    private void addServiceIfMissing(Service service) {
        if (services.findService(service.getServiceId()) == null) {
            services.addService(service);
        }
    }

    private void addPatientIfMissing(Patient patient) {
        if (patients.findById(patient.getPatientId()) == null) {
            patients.add(patient);
        }
    }

    public BookingService getBookingService() { return bookingService; }
    public AvailabilityService getAvailabilityService() { return availabilityService; }
    public AvailabilityCsvImporter getImporter() { return importer; }
    public AvailabilityCsvExporter getExporter() { return exporter; }
    public PatientRepository getPatients() { return patients; }
    public ProfessionalRepository getProfessionals() { return professionals; }
    public ServiceCatalog getServices() { return services; }
    public AvailabilityRepository getSlots() { return slots; }
    public AppointmentRepository getAppointments() { return appointments; }
    public InMemoryBookingCatalog getCatalog() { return catalog; }
    public ResourceAllocationService getResourceService() { return resourceService; }
    public CalendarExportService getCalendarExport() { return calendarExport; }
    public ClinicalRecordRepository getClinicalRecords() { return clinicalRecords; }
    public ConsultationService getConsultationService() { return consultationService; }
    public ReferralRepository getReferrals() { return referrals; }
    public ReferralService getReferralService() { return referralService; }
    public WaitlistRepository getWaitlist() { return waitlist; }
    public WaitlistService getWaitlistService() { return waitlistService; }
    public CancellationService getCancellationService() { return cancellationService; }

    @Override
    public void close() {
        if (database != null) {
            database.close();
        }
    }
}
