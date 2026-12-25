package com.hpcl.fs.training.config;

import com.hpcl.fs.training.domain.AssessmentAttempt;
import com.hpcl.fs.training.domain.Attendance;
import com.hpcl.fs.training.domain.AttendanceStatus;
import com.hpcl.fs.training.domain.Employee;
import com.hpcl.fs.training.domain.Feedback;
import com.hpcl.fs.training.domain.Question;
import com.hpcl.fs.training.domain.SessionTrainer;
import com.hpcl.fs.training.domain.TrainingSession;
import com.hpcl.fs.training.domain.TrainingType;
import com.hpcl.fs.training.repository.AssessmentAttemptRepository;
import com.hpcl.fs.training.repository.AttendanceRepository;
import com.hpcl.fs.training.repository.EmployeeRepository;
import com.hpcl.fs.training.repository.FeedbackRepository;
import com.hpcl.fs.training.repository.QuestionRepository;
import com.hpcl.fs.training.repository.TrainingSessionRepository;
import com.hpcl.fs.training.repository.TrainingTypeRepository;
import com.hpcl.fs.training.service.TrainingCatalog;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Creates fully synthetic demo data so the portal is immediately usable in the demo profile.
 * No real employee data is used: employee numbers start at 90000101 and e-mails end with @demo.hpcl.in.
 * Dates are relative to the day the database is first seeded. This class only runs when app.seed-demo=true
 * and the employee master is empty.
 */
@Component
public class DemoDataSeeder {

    private final EmployeeRepository employeeRepository;
    private final TrainingTypeRepository trainingTypeRepository;
    private final TrainingSessionRepository sessionRepository;
    private final AttendanceRepository attendanceRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final FeedbackRepository feedbackRepository;
    private final QuestionRepository questionRepository;

    public DemoDataSeeder(EmployeeRepository employeeRepository,
                          TrainingTypeRepository trainingTypeRepository,
                          TrainingSessionRepository sessionRepository,
                          AttendanceRepository attendanceRepository,
                          AssessmentAttemptRepository attemptRepository,
                          FeedbackRepository feedbackRepository,
                          QuestionRepository questionRepository) {
        this.employeeRepository = employeeRepository;
        this.trainingTypeRepository = trainingTypeRepository;
        this.sessionRepository = sessionRepository;
        this.attendanceRepository = attendanceRepository;
        this.attemptRepository = attemptRepository;
        this.feedbackRepository = feedbackRepository;
        this.questionRepository = questionRepository;
    }

    @Transactional
    public void seed() {
        new Seed().run();
    }

    // ------------------------------------------------------------------
    // Static synthetic data
    // ------------------------------------------------------------------

    private static final String[] MALE_FIRST = {"Arjun", "Rohan", "Vikram", "Suresh", "Amit", "Nikhil", "Rajesh", "Deepak",
            "Manish", "Pranav", "Sanjay", "Tarun", "Anil", "Harish", "Gaurav", "Naveen", "Kiran", "Manoj"};
    private static final String[] FEMALE_FIRST = {"Priya", "Ananya", "Kavya", "Sneha", "Meera", "Divya", "Ritu", "Shalini",
            "Pooja", "Neha", "Aarthi", "Swathi", "Lakshmi", "Vandana"};
    private static final String[] SURNAMES = {"Sharma", "Verma", "Nair", "Iyer", "Reddy", "Patel", "Kulkarni", "Menon",
            "Joshi", "Rao", "Gupta", "Pillai", "Desai", "Bhat", "Chaudhary", "Kapoor", "Mishra", "Shetty", "Banerjee", "Naidu"};

    private static final String[] REMARKS = {
            "Very useful session - the practical demonstration made the permit closure process clear.",
            "Trainer explained gas testing limits with live plant examples. Please share the slides.",
            "Good content; would prefer more hands-on practice on the fire tender.",
            "Session started slightly late, otherwise well organised.",
            "The mock drill at the muster point was excellent and realistic.",
            "Need a refresher on HAZOP worksheets for my section.",
            "Well structured and relevant to my day-to-day job.",
            "Please reduce classroom theory and add more case studies from the refinery.",
            "Training hall was a bit warm in the afternoon; content was very good.",
            "Trainer answered all questions patiently. Overall a very good programme.",
            "Useful for new joiners; the site walkthrough was the highlight.",
            "I will apply the LOTO and gas testing steps in my next shutdown job.",
            "Case studies from other refineries were very informative.",
            "The projector in the training hall needs an upgrade.",
            "Excellent coverage of ISO 45001 clauses with audit examples.",
            "Would like a short follow-up session after three months.",
            "The hands-on session on breathing apparatus was very helpful.",
            "Very informative session and well paced.",
            "Practical examples on permit revalidation were useful.",
            "Great training - the session on incident reporting was eye-opening.",
            "More time should be given for the question and answer session.",
            "Good balance of theory and field visit. Thanks to the F&S team."
    };

    private static final int[] TRAINER_RATINGS = {5, 5, 4, 5, 4, 5, 4, 5, 3, 5, 4, 5};
    private static final int[] CONTENT_RATINGS = {4, 5, 5, 4, 5, 4, 5, 5, 3, 4, 5, 5};
    private static final int[] DURATION_RATINGS = {4, 4, 5, 3, 4, 5, 4, 4, 3, 5, 4, 5};
    private static final int[] FACILITY_RATINGS = {4, 5, 3, 4, 5, 4, 4, 5, 4, 4, 3, 4};

    private static final String VENUE_FS = "F&S Training Hall";
    private static final String VENUE_HR = "HR Training Hall";
    private static final String VENUE_MAINT = "Maintenance Training Hall";
    private static final String VENUE_OHC = "OHC Training Hall";
    private static final String VENUE_BLOCK_B = "Block B Training Hall";
    private static final String VENUE_ADMIN = "Admin Building 3rd Floor Conference Hall";

    // Department specifications: name, designations (head first), grades, sections.
    private record DeptSpec(String name, String[] designations, String[] grades, String[] sections) {
    }

    private static final List<DeptSpec> DEPARTMENTS = List.of(
            new DeptSpec("Fire & Safety",
                    new String[]{"Senior Manager (F&S)", "Manager (F&S) - Training", "Deputy Manager (F&S)", "Safety Officer",
                            "Fire Officer", "Assistant Manager (F&S)", "Safety Supervisor", "Fire Station Officer"},
                    new String[]{"E6", "E5", "E5", "E4", "E4", "E3", "E2", "E3"},
                    new String[]{"Fire Protection", "Training & Audit", "Safety Operations", "Safety Operations",
                            "Emergency Response", "Fire Protection", "Fire Protection", "Fire Station"}),
            new DeptSpec("Operations",
                    new String[]{"Senior Manager (Operations)", "Shift Manager", "Shift Manager", "Deputy Manager (Operations)",
                            "Process Engineer", "Process Engineer", "Senior Panel Operator", "Panel Operator",
                            "Field Operator", "Field Operator", "Senior Field Operator", "Operations Assistant"},
                    new String[]{"E6", "E5", "E5", "E5", "E4", "E4", "E3", "E3", "E2", "E2", "E3", "E1"},
                    new String[]{"CDU/VDU", "CDU/VDU", "FCCU", "Utilities & Offsites", "Tank Farm", "Dispatch", "FCCU",
                            "CDU/VDU", "Utilities & Offsites", "Tank Farm", "Dispatch", "Operations Support"}),
            new DeptSpec("Maintenance",
                    new String[]{"Senior Manager (Maintenance)", "Deputy Manager (Maintenance)", "Maintenance Engineer (Mechanical)",
                            "Maintenance Engineer (Electrical)", "Maintenance Engineer (Instrumentation)",
                            "Senior Mechanical Technician", "Mechanical Technician", "Electrical Technician",
                            "Instrument Technician", "Maintenance Planner"},
                    new String[]{"E6", "E5", "E4", "E4", "E4", "E3", "E2", "E2", "E2", "E3"},
                    new String[]{"Maintenance Planning", "Mechanical", "Rotating Equipment", "Electrical", "Instrumentation",
                            "Mechanical", "Mechanical", "Electrical", "Instrumentation", "Planning"}),
            new DeptSpec("Technical Services",
                    new String[]{"Manager (Technical Services)", "Deputy Manager (Inspection)", "Process Engineer",
                            "Inspection Engineer", "Corrosion Technologist", "Reliability Engineer", "Technical Assistant"},
                    new String[]{"E6", "E5", "E4", "E4", "E3", "E4", "E2"},
                    new String[]{"Process Engineering", "Inspection", "Process Engineering", "Inspection", "Corrosion Control",
                            "Reliability", "Documentation"}),
            new DeptSpec("HSE",
                    new String[]{"Manager (HSE)", "Deputy Manager (HSE)", "HSE Officer", "Environment Engineer",
                            "Safety Systems Auditor"},
                    new String[]{"E6", "E5", "E4", "E4", "E3"},
                    new String[]{"Safety Systems", "Occupational Health", "Safety Systems", "Environment", "Safety Systems"}),
            new DeptSpec("Projects & Engineering",
                    new String[]{"Senior Manager (Projects)", "Manager (Projects)", "Deputy Manager (Projects)", "Project Engineer",
                            "Design Engineer", "Site Engineer", "Planning Engineer", "Project Assistant"},
                    new String[]{"E6", "E5", "E5", "E4", "E4", "E3", "E3", "E2"},
                    new String[]{"Project Execution", "Project Execution", "Design & Engineering", "Project Execution",
                            "Design & Engineering", "Project Execution", "Planning & Contracts", "Project Support"}),
            new DeptSpec("Human Resources",
                    new String[]{"Manager (HR)", "Deputy Manager (HR)", "Assistant Manager (HR)", "Training Coordinator",
                            "HR Officer", "Admin Officer"},
                    new String[]{"E6", "E5", "E4", "E3", "E2", "E2"},
                    new String[]{"Talent Development", "Employee Relations", "Talent Development", "Training & Development",
                            "Employee Relations", "Administration"}),
            new DeptSpec("Finance & Accounts",
                    new String[]{"Manager (Finance & Accounts)", "Deputy Manager (Finance)", "Deputy Manager (Accounts)",
                            "Accounts Officer", "Internal Auditor", "Costing Officer", "Audit Assistant",
                            "Accounts Assistant"},
                    new String[]{"E6", "E5", "E5", "E3", "E3", "E3", "E2", "E1"},
                    new String[]{"Accounts", "Audit & Taxation", "Accounts", "Accounts", "Audit & Taxation", "Costing",
                            "Audit & Taxation", "Accounts"})
    );

    // External / guest faculty used across demo sessions.
    private static final String EXT_1 = "R. Menon (External Faculty - Fire Safety Academy)";
    private static final String EXT_2 = "Dr. S. Balachandran (Guest Faculty - Process Safety)";
    private static final String EXT_3 = "Capt. V. Rathore (Defensive Driving Trainer)";
    private static final String EXT_4 = "Lead Auditor M. Krishnan (ISO 45001)";

    private record Tr(String empNo, String name) {
    }

    private static Tr emp(String empNo) {
        return new Tr(empNo, null);
    }

    private static Tr ext(String name) {
        return new Tr(null, name);
    }

    // ------------------------------------------------------------------
    // Seeding logic
    // ------------------------------------------------------------------

    private class Seed {
        private final LocalDate today = LocalDate.now();
        private final List<Employee> employees = new ArrayList<>();
        private final Map<String, Employee> employeeByEmpNo = new HashMap<>();
        private final Map<String, TrainingType> typesByName = new HashMap<>();
        private final Map<String, List<Question>> banks = new LinkedHashMap<>();
        private final Map<Integer, Integer> codeSequence = new HashMap<>();
        private int feedbackCounter = 0;

        void run() {
            createEmployees();
            loadTypes();
            createQuestionBanks();
            createSessions();
        }

        // ------------------------- Employees -------------------------

        private void createEmployees() {
            Set<String> usedNames = new HashSet<>();
            Set<String> usedEmails = new HashSet<>();
            Map<String, Employee> headOfDepartment = new HashMap<>();
            int serial = 101;
            int maleIdx = 0;
            int femaleIdx = 0;
            int globalIndex = 0;

            for (DeptSpec dept : DEPARTMENTS) {
                for (int local = 0; local < dept.designations().length; local++) {
                    GlobalPerson person = nextPerson(globalIndex, usedNames, usedEmails);
                    Employee e = new Employee();
                    e.setEmpNo("90000" + serial++);
                    e.setName(person.name());
                    e.setGender(person.gender());
                    e.setEmail(person.email());
                    e.setDepartment(dept.name());
                    e.setDesignation(dept.designations()[local]);
                    e.setGrade(dept.grades()[local]);
                    e.setSection(dept.sections()[local]);
                    e.setActive(true);
                    e.setCreatedAt(LocalDateTime.now().minusDays(600 - globalIndex));
                    employees.add(e);
                    employeeByEmpNo.put(e.getEmpNo(), e);
                    if (local == 0) {
                        headOfDepartment.put(dept.name(), e);
                    }
                    globalIndex++;
                }
            }
            Employee hrHead = headOfDepartment.get("Human Resources");
            for (DeptSpec dept : DEPARTMENTS) {
                Employee head = headOfDepartment.get(dept.name());
                for (Employee e : employees) {
                    if (!e.getDepartment().equals(dept.name())) {
                        continue;
                    }
                    Employee ro = e == head ? hrHead : head;
                    e.setRoName(ro.getName());
                    e.setRoEmail(ro.getEmail());
                }
            }
            employeeRepository.saveAll(employees);
            employeeRepository.flush();
        }

        private record GlobalPerson(String name, String gender, String email) {
        }

        private GlobalPerson nextPerson(int index, Set<String> usedNames, Set<String> usedEmails) {
            boolean female = index % 3 == 1;
            String gender = female ? "Female" : "Male";
            String first = female ? FEMALE_FIRST[(index / 3) % FEMALE_FIRST.length]
                    : MALE_FIRST[(index - index / 4) % MALE_FIRST.length];
            String name = null;
            String email = null;
            for (int attempt = 0; attempt < SURNAMES.length * 2; attempt++) {
                String surname = SURNAMES[(index * 7 + attempt * 3 + 3) % SURNAMES.length];
                String candidate = first + " " + surname;
                String mail = (first + "." + surname).toLowerCase(Locale.ROOT).replaceAll("[^a-z.]", "") + "@demo.hpcl.in";
                if (usedNames.contains(candidate) || usedEmails.contains(mail)) {
                    continue;
                }
                name = candidate;
                email = mail;
                break;
            }
            if (name == null) {
                name = first + " " + SURNAMES[index % SURNAMES.length] + " " + (index + 1);
                email = "emp" + (index + 1) + "@demo.hpcl.in";
            }
            usedNames.add(name);
            usedEmails.add(email);
            return new GlobalPerson(name, gender, email);
        }

        // ------------------------- Reference data -------------------------

        private void loadTypes() {
            for (TrainingType t : trainingTypeRepository.findAllByOrderBySortOrderAscCreatedAtAsc()) {
                typesByName.put(t.getName(), t);
            }
        }

        private void createQuestionBanks() {
            LocalDateTime base = LocalDateTime.now().minusDays(20);
            int n = 0;
            for (Map.Entry<String, String[][]> entry : DemoQuestionBanks.BY_TRAINING.entrySet()) {
                TrainingType type = requireType(entry.getKey());
                List<Question> list = new ArrayList<>();
                for (String[] row : entry.getValue()) {
                    Question q = new Question();
                    q.setTrainingType(type);
                    q.setQuestionText(row[0]);
                    q.setOptionA(row[1]);
                    q.setOptionB(row[2]);
                    q.setOptionC(row[3]);
                    q.setOptionD(row[4]);
                    q.setCorrectOption(row[5]);
                    q.setActive(true);
                    q.setCreatedAt(base.plusSeconds(n++));
                    questionRepository.save(q);
                    list.add(q);
                }
                banks.put(type.getName(), list);
            }
        }

        private TrainingType requireType(String name) {
            TrainingType t = typesByName.get(name);
            if (t == null) {
                throw new IllegalStateException("Standard training type missing from database: " + name);
            }
            return t;
        }

        // ------------------------- Sessions -------------------------

        private void createSessions() {
            String tInduction = TrainingCatalog.STANDARD_TYPES.get(0).name();
            String tSafety = TrainingCatalog.STANDARD_TYPES.get(1).name();
            String tWpi = TrainingCatalog.STANDARD_TYPES.get(2).name();
            String tWpr = TrainingCatalog.STANDARD_TYPES.get(3).name();
            String tIso = TrainingCatalog.STANDARD_TYPES.get(14).name();
            String tRefresher = TrainingCatalog.STANDARD_TYPES.get(15).name();

            // ---- Safety & Emergency Preparedness (validity 3 years, all departments) ----
            TrainingSession se1 = newSession(tSafety, null, today.minusDays(1180), "1 day", VENUE_FS, null,
                    List.of(emp("90000102"), ext(EXT_2)));
            attendBank(se1, range(50, 59), scores(10, 0, 1), 1);            // later overdue group (HR + Finance)
            TrainingSession se2 = newSession(tSafety, null, today.minusDays(300), "2 days", VENUE_FS, null,
                    List.of(emp("90000102"), emp("90000104")));
            attendBank(se2, range(0, 25), scores(26, 2, 2), 2);             // 24 present, 2 absent (90000125, 90000126)
            TrainingSession se3 = newSession(tSafety, null, today.minusDays(40), "1 day", VENUE_FS, null,
                    List.of(emp("90000103"), ext(EXT_1)));
            attendBank(se3, range(26, 49), scores(24, 0, 3), 3);            // 24 present

            // ---- Work Permit Refresher (validity 2 years; Operations, Maintenance, Technical Services, Projects) ----
            TrainingSession wpr1 = newSession(tWpr, null, today.minusDays(900), "1 day", VENUE_MAINT, null,
                    List.of(emp("90000103"), emp("90000122")));
            attendBank(wpr1, range(8, 17), scores(10, 0, 4), 4);            // overdue group: 90000109..90000118
            TrainingSession wpr2 = newSession(tWpr, null, today.minusDays(500), "1 day", VENUE_MAINT, null,
                    List.of(emp("90000103"), ext(EXT_2)));
            attendBank(wpr2, concat(range(42, 49), range(30, 33)), scores(12, 0, 5), 5);
            TrainingSession wpr3 = newSession(tWpr, null, today.minusDays(200), "2 days", VENUE_FS, null,
                    List.of(emp("90000102"), emp("90000122")));
            attendBank(wpr3, concat(range(18, 19), range(20, 27)), scores(10, 2, 6), 6);   // 8 present, 90000119 & 90000120 absent
            TrainingSession live = newSession(tWpr, null, today.minusDays(1), "1 day", VENUE_FS, "wpr-live-demo",
                    List.of(emp("90000102"), ext(EXT_2)));
            awaiting(live, range(8, 17));                                    // 10 pending employees: 90000109..90000118

            // ---- F&S Induction (5 days) ----
            TrainingSession fi1 = newSession(tInduction, null, today.minusDays(420), "5 days", VENUE_BLOCK_B, null,
                    List.of(emp("90000102"), emp("90000103"), ext(EXT_1)));
            attendBank(fi1, arr(26, 27, 37, 38, 42, 43), scores(6, 0, 7), 7);
            TrainingSession fi2 = newSession(tInduction, null, today.minusDays(150), "5 days", VENUE_BLOCK_B, null,
                    List.of(emp("90000102"), emp("90000104"), ext(EXT_1)));
            attendBank(fi2, arr(28, 29, 39, 40, 44, 45, 50), scores(7, 0, 8), 8);
            TrainingSession fi3 = newSession(tInduction, null, today.minusDays(60), "5 days", VENUE_BLOCK_B, null,
                    List.of(emp("90000103"), emp("90000105"), ext(EXT_4)));
            attendBank(fi3, arr(30, 31, 46, 47, 51, 52, 56), scores(7, 1, 9), 9);   // 90000157 absent

            // ---- Work Permit Induction ----
            TrainingSession wpi1 = newSession(tWpi, null, today.minusDays(95), "1 day", VENUE_FS, null,
                    List.of(emp("90000103"), emp("90000123")));
            attendBank(wpi1, range(0, 14), scores(15, 1, 10), 10);          // 90000115 absent
            TrainingSession wpi2 = newSession(tWpi, null, today.minusDays(25), "2 days", VENUE_MAINT, null,
                    List.of(emp("90000103"), emp("90000124")));
            attendBank(wpi2, range(18, 29), scores(12, 0, 11), 11);

            // ---- ISO 45001 Internal Auditor (validity 3 years; Fire & Safety, HSE, Technical Services) ----
            TrainingSession ia1 = newSession(tIso, null, today.minusDays(800), "3 days", VENUE_ADMIN, null,
                    List.of(ext(EXT_4), emp("90000101")));
            attendBank(ia1, arr(0, 1, 2, 3, 37, 38, 30, 31), scores(8, 0, 12), 12);
            TrainingSession ia2 = newSession(tIso, null, today.minusDays(100), "3 days", VENUE_ADMIN, null,
                    List.of(ext(EXT_4), emp("90000104")));
            attendBank(ia2, arr(4, 5, 6, 39, 40, 41, 32), scores(7, 0, 13), 13);

            // ---- Refresher Training for F&S Employees (validity 2 years; Fire & Safety) ----
            TrainingSession rf1 = newSession(tRefresher, null, today.minusDays(810), "1 day", VENUE_FS, null,
                    List.of(emp("90000102"), ext(EXT_1)));
            attendBank(rf1, arr(6, 7), scores(2, 0, 14), 14);               // overdue
            TrainingSession rf2 = newSession(tRefresher, null, today.minusDays(700), "2 days", VENUE_FS, null,
                    List.of(emp("90000102"), emp("90000103")));
            attendBank(rf2, arr(5), scores(1, 0, 15), 15);                  // compliant, due soon
            TrainingSession rf3 = newSession(tRefresher, null, today.minusDays(45), "1 day", VENUE_FS, null,
                    List.of(emp("90000102"), ext(EXT_1)));
            attendBank(rf3, arr(0, 1, 2, 3), scores(4, 0, 16), 16);         // 90000105 never trained

            // ---- Legacy programmes (no online question bank; attendance recorded as Present manually) ----
            TrainingSession ch = newSession(TrainingCatalog.STANDARD_TYPES.get(4).name(), null, today.minusDays(70), "1 day",
                    VENUE_FS, null, List.of(emp("90000103"), ext(EXT_2)));
            attendLegacy(ch, concat(range(0, 7), range(37, 41)), 17);

            TrainingSession sc = newSession(TrainingCatalog.STANDARD_TYPES.get(5).name(), null, today.minusDays(110), "2 days",
                    "Plant Area - Pipe Rack near Unit 2", null, List.of(emp("90000122"), ext(EXT_1)));
            attendLegacy(sc, concat(range(20, 29), arr(42, 43)), 18);

            TrainingSession ex = newSession(TrainingCatalog.STANDARD_TYPES.get(6).name(), null, today.minusDays(130), "1 day",
                    VENUE_OHC, null, List.of(emp("90000144"), emp("90000123")));
            attendLegacy(ex, arr(44, 45, 46, 47, 30, 31), 19);

            TrainingSession dd = newSession(TrainingCatalog.STANDARD_TYPES.get(7).name(), null, today.minusDays(180), "1 day",
                    VENUE_HR, null, List.of(ext(EXT_3), emp("90000110")));
            attendLegacy(dd, concat(range(50, 55), range(56, 63)), 20);

            TrainingSession cs = newSession(TrainingCatalog.STANDARD_TYPES.get(8).name(), null, today.minusDays(220), "2 days",
                    "Plant Area - Effluent Treatment Plant", null, List.of(emp("90000103"), emp("90000124")));
            attendLegacy(cs, concat(range(8, 13), range(20, 23)), 21);

            TrainingSession hw = newSession(TrainingCatalog.STANDARD_TYPES.get(9).name(), null, today.minusDays(250), "1 day",
                    "Plant Area - Maintenance Workshop", null, List.of(emp("90000122"), emp("90000104")));
            attendLegacy(hw, range(20, 31), 22);

            TrainingSession mh = newSession(TrainingCatalog.STANDARD_TYPES.get(10).name(), null, today.minusDays(330), "1 day",
                    VENUE_MAINT, null, List.of(emp("90000123"), ext(EXT_1)));
            attendLegacy(mh, concat(range(42, 49), arr(8, 9)), 23);

            TrainingSession bs = newSession(TrainingCatalog.STANDARD_TYPES.get(11).name(), null, today.minusDays(360), "1 day",
                    VENUE_HR, null, List.of(ext(EXT_3), emp("90000152")));
            attendLegacy(bs, concat(range(0, 3), concat(range(37, 41), range(50, 55))), 24);

            TrainingSession cul = newSession(TrainingCatalog.STANDARD_TYPES.get(12).name(), null, today.minusDays(420), "1 day",
                    VENUE_ADMIN, null, List.of(emp("90000101"), ext(EXT_2)));
            attendLegacy(cul, range(8, 19), 25);

            TrainingSession intro = newSession(TrainingCatalog.STANDARD_TYPES.get(13).name(), null, today.minusDays(520), "1 day",
                    VENUE_ADMIN, null, List.of(ext(EXT_4), emp("90000140")));
            attendLegacy(intro, concat(range(0, 7), range(37, 41)), 26);

            TrainingSession eq = newSession(TrainingCatalog.STANDARD_TYPES.get(16).name(), null, today.minusDays(12), "1 day",
                    VENUE_FS, null, List.of(emp("90000102"), emp("90000106")));
            attendLegacy(eq, range(0, 7), 27);

            TrainingSession drill = newSession(TrainingCatalog.STANDARD_TYPES.get(17).name(),
                    "Emergency Response Drill - Mock Exercise", today.minusDays(20), "4 hrs",
                    "Plant Area - Central Muster Point", null, List.of(emp("90000101"), emp("90000102"), emp("90000140")));
            attendLegacy(drill, arr(0, 8, 9, 10, 20, 21, 22, 37, 38, 42, 43, 50, 51, 56, 57), 28);

            // ---- Upcoming (planned) sessions: attendance awaiting assessment ----
            TrainingSession up1 = newSession(tWpr, null, today.plusDays(8), "1 day", VENUE_FS, null,
                    List.of(emp("90000102"), emp("90000122")));
            awaiting(up1, arr(18, 19, 28, 29, 34, 35, 36, 40, 41, 54));

            TrainingSession up2 = newSession(TrainingCatalog.STANDARD_TYPES.get(8).name(), null, today.plusDays(14), "2 days",
                    VENUE_FS, null, List.of(emp("90000103"), emp("90000124")));
            awaiting(up2, arr(8, 9, 10, 11, 20, 21, 22, 23));

            TrainingSession up3 = newSession(TrainingCatalog.STANDARD_TYPES.get(7).name(), null, today.plusDays(21), "1 day",
                    VENUE_HR, null, List.of(ext(EXT_3), emp("90000110")));
            awaiting(up3, arr(50, 51, 52, 53, 56, 57, 58, 59));
        }

        private TrainingSession newSession(String typeName, String customName, LocalDate from, String duration,
                                            String venue, String token, List<Tr> trainers) {
            TrainingType type = requireType(typeName);
            TrainingSession s = new TrainingSession();
            int year = from.getYear();
            int seq = codeSequence.merge(year, 1, Integer::sum);
            s.setSessionCode("FST-" + year + "-" + String.format("%03d", seq));
            String accessToken = token != null ? token : UUID.randomUUID().toString().replace("-", "");
            s.setAccessToken(accessToken);
            s.setTrainingType(type);
            s.setCustomTrainingName(customName);
            s.setDateFrom(from);
            int days = Integer.parseInt(duration.trim().split("\\s+")[0]);
            s.setDateTo(from.plusDays(Math.max(0, days - 1)));
            s.setDuration(duration);
            s.setTrainingHours(TrainingCatalog.DURATION_HOURS.get(duration));
            s.setVenue(venue);
            s.setAssessmentOpen(true);
            s.setCreatedBy("fs.officer");
            s.setCreatedAt(from.minusDays(12).atTime(10, 30));
            int order = 0;
            for (Tr tr : trainers) {
                String trainerName = tr.empNo() != null ? employeeByEmpNo.get(tr.empNo()).getName() : tr.name();
                s.getTrainers().add(SessionTrainer.of(s, trainerName, tr.empNo(), order++));
            }
            return sessionRepository.save(s);
        }

        /** Records attendance for a programme that has a question bank: each attendee gets an evaluated attempt. */
        private void attendBank(TrainingSession session, int[] employeeIndexes, int[] scoreList, int seed) {
            TrainingType type = session.getTrainingType();
            List<Question> bank = banks.get(type.getName());
            if (bank == null || bank.size() < TrainingCatalog.QUESTIONS_PER_TEST) {
                throw new IllegalStateException("No demo question bank for " + type.getName());
            }
            List<Attendance> rows = new ArrayList<>();
            List<AssessmentAttempt> attempts = new ArrayList<>();
            int offset = (seed * 5) % bank.size();

            for (int k = 0; k < employeeIndexes.length; k++) {
                Employee employee = employees.get(employeeIndexes[k]);
                int score = scoreList[k];
                boolean passed = score >= TrainingCatalog.PASS_MARK;
                LocalDateTime started = session.getDateFrom().atTime(15, 0).plusMinutes((seed * 7L + k * 3L) % 90);
                LocalDateTime submitted = started.plusMinutes(22 + (k % 6));

                Attendance a = new Attendance();
                a.setSession(session);
                a.setEmployee(employee);
                a.setStatus(passed ? AttendanceStatus.PRESENT : AttendanceStatus.ABSENT);
                a.setScore(score);
                a.setTotalQuestions(TrainingCatalog.QUESTIONS_PER_TEST);
                a.setAttemptedAt(submitted);
                rows.add(a);
                attendanceRepository.save(a);

                List<String> questionIds = new ArrayList<>();
                List<String> answers = new ArrayList<>();
                for (int j = 0; j < TrainingCatalog.QUESTIONS_PER_TEST; j++) {
                    Question q = bank.get((offset + j + k) % bank.size());
                    questionIds.add(q.getId());
                    char correct = q.getCorrectOption().charAt(0);
                    char answer;
                    if (j < score) {
                        answer = correct;
                    } else {
                        int correctIdx = correct - 'A';
                        answer = (char) ('A' + (correctIdx + 1 + (j % 3)) % 4);
                    }
                    answers.add(String.valueOf(answer));
                }
                AssessmentAttempt attempt = new AssessmentAttempt();
                attempt.setAttendance(a);
                attempt.setQuestionIds(String.join(",", questionIds));
                attempt.setSelectedAnswers(String.join(",", answers));
                attempt.setScore(score);
                attempt.setPassed(passed);
                attempt.setStartedAt(started);
                attempt.setSubmittedAt(submitted);
                attempts.add(attempt);

                if (passed) {
                    submitFeedbackIfSelected(a, submitted.plusMinutes(15 + (k * 4L) % 40), k + seed);
                }
            }
            attemptRepository.saveAll(attempts);
        }

        /** Legacy record: no online assessment was conducted, the employee attended and is marked Present. */
        private void attendLegacy(TrainingSession session, int[] employeeIndexes, int seed) {
            List<Attendance> rows = new ArrayList<>();
            for (int k = 0; k < employeeIndexes.length; k++) {
                Attendance a = new Attendance();
                a.setSession(session);
                a.setEmployee(employees.get(employeeIndexes[k]));
                a.setStatus(AttendanceStatus.PRESENT);
                a.setAttemptedAt(session.getDateFrom().atTime(17, 0).plusMinutes((seed + k * 5L) % 30));
                rows.add(a);
            }
            attendanceRepository.saveAll(rows);
            for (int k = 0; k < rows.size(); k++) {
                submitFeedbackIfSelected(rows.get(k), session.getDateFrom().atTime(17, 20).plusMinutes((seed * 3L + k * 4L) % 60), k + seed);
            }
        }

        private void awaiting(TrainingSession session, int[] employeeIndexes) {
            List<Attendance> rows = new ArrayList<>();
            for (int idx : employeeIndexes) {
                Attendance a = new Attendance();
                a.setSession(session);
                a.setEmployee(employees.get(idx));
                a.setStatus(AttendanceStatus.AWAITING_ASSESSMENT);
                rows.add(a);
            }
            attendanceRepository.saveAll(rows);
        }

        /** About 70% of Present attendees submit feedback; ratings and remarks are deterministic pseudo-random. */
        private void submitFeedbackIfSelected(Attendance a, LocalDateTime when, int key) {
            feedbackCounter++;
            int c = feedbackCounter + key * 3;
            if (c % 10 >= 7) {
                return;
            }
            int r = (c * 5 + key) % 12;
            Feedback f = new Feedback();
            f.setAttendance(a);
            f.setTrainerRating(TRAINER_RATINGS[r]);
            f.setContentRating(CONTENT_RATINGS[(r + 3) % 12]);
            f.setDurationRating(DURATION_RATINGS[(r + 6) % 12]);
            f.setFacilityRating(FACILITY_RATINGS[(r + 9) % 12]);
            if (c % 9 != 0) {
                f.setRemarks(REMARKS[(c * 5 + 3) % REMARKS.length]);
            }
            f.setSubmittedAt(when);
            feedbackRepository.save(f);
        }

        // ------------------------- Index helpers -------------------------

        private int[] range(int from, int to) {
            int[] r = new int[to - from + 1];
            for (int i = 0; i < r.length; i++) {
                r[i] = from + i;
            }
            return r;
        }

        private int[] arr(int... values) {
            return values;
        }

        private int[] concat(int[] a, int[] b) {
            int[] r = new int[a.length + b.length];
            System.arraycopy(a, 0, r, 0, a.length);
            System.arraycopy(b, 0, r, a.length, b.length);
            return r;
        }

        /**
         * Builds the score list for n attendees. The last {@code failures} attendees score below 7
         * (alternating 6 and 5); everybody else scores between 7 and 10.
         */
        private int[] scores(int n, int failures, int seed) {
            int[] result = new int[n];
            int[] passPattern = {10, 9, 8, 9, 10, 7, 9, 10, 8, 9};
            for (int i = 0; i < n; i++) {
                result[i] = passPattern[(i + seed) % passPattern.length];
            }
            for (int i = 0; i < failures && i < n; i++) {
                result[n - 1 - i] = i % 2 == 0 ? 6 : 5;
            }
            return result;
        }
    }
}
