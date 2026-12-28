package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.Employee;
import com.hpcl.fs.training.dto.EmployeeDtos;
import com.hpcl.fs.training.repository.EmployeeRepository;
import com.hpcl.fs.training.web.ApiException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Employee master: search (used for auto-population) and CSV bulk import. */
@Service
public class EmployeeService {

    public static final String TEMPLATE_HEADER = "empNo,name,grade,designation,department,section,gender,email,roName,roEmail";
    public static final String TEMPLATE_SAMPLE_ROW =
            "90000999,Sample Employee (replace or delete this row),E2,Assistant Manager (Operations),Operations,Crude & Vacuum,Male,sample.employee@demo.hpcl.in,Head Name,head.name@demo.hpcl.in";

    private final EmployeeRepository employeeRepository;
    private final Validator validator;
    private final AuditService auditService;

    public EmployeeService(EmployeeRepository employeeRepository, Validator validator, AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.validator = validator;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public EmployeeDtos.EmployeePageDto search(String q, String department, int page, int size) {
        String query = normalizeQuery(q);
        String dept = department == null || department.isBlank() ? null : department.trim();
        int safeSize = Math.min(Math.max(size, 5), 100);
        int safePage = Math.max(page, 0);
        PageRequest pageable = PageRequest.of(safePage, safeSize);
        Page<Employee> result = query.isEmpty()
                ? employeeRepository.findActive(dept, pageable)
                : employeeRepository.search(query, dept, pageable);
        return new EmployeeDtos.EmployeePageDto(
                result.getContent().stream().map(this::toDto).toList(),
                result.getTotalElements(), result.getNumber(), result.getSize(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public List<EmployeeDtos.EmployeeDto> quickSearch(String q, int limit) {
        String query = normalizeQuery(q);
        int safeLimit = Math.min(Math.max(limit, 1), 20);
        List<Employee> found = query.isEmpty()
                ? employeeRepository.findActive(null, PageRequest.of(0, safeLimit)).getContent()
                : employeeRepository.quickSearch(query, PageRequest.of(0, safeLimit));
        return found.stream().map(this::toDto).toList();
    }

    /** All active employees of a department, sorted by employee number (for bulk attendance selection). */
    @Transactional(readOnly = true)
    public List<EmployeeDtos.EmployeeDto> activeByDepartment(String department) {
        String dept = clean(department);
        if (dept.isEmpty()) {
            return List.of();
        }
        return employeeRepository.findByActiveTrueAndDepartmentOrderByEmpNoAsc(dept).stream()
                .map(this::toDto).toList();
    }

    /** Employee-number searches are limited to 8 digits; text searches (by name) pass through unchanged. */
    static String normalizeQuery(String raw) {
        String query = raw == null ? "" : raw.trim();
        if (!query.isEmpty() && Character.isDigit(query.charAt(0))) {
            String digits = query.replaceAll("\\D", "");
            return digits.length() > 8 ? digits.substring(0, 8) : digits;
        }
        return query;
    }

    @Transactional(readOnly = true)
    public List<String> departments() {
        return employeeRepository.findDistinctDepartments();
    }

    @Transactional(readOnly = true)
    public EmployeeDtos.EmployeeDto getByEmpNo(String empNo) {
        return toDto(requireEmployee(empNo));
    }

    @Transactional(readOnly = true)
    public Employee requireEmployee(String empNo) {
        String no = clean(empNo);
        return employeeRepository.findByEmpNo(no)
                .orElseThrow(() -> ApiException.notFound("Employee number " + no + " was not found in the employee master."));
    }

    @Transactional(readOnly = true)
    public long countActive() {
        return employeeRepository.findByActiveTrueOrderByDepartmentAscEmpNoAsc().size();
    }

    @Transactional
    public EmployeeDtos.EmployeeDto create(EmployeeDtos.EmployeeRequest request) {
        String empNo = clean(request.empNo());
        if (employeeRepository.existsByEmpNo(empNo)) {
            throw ApiException.conflict("An employee with number " + empNo + " already exists.");
        }
        Employee employee = new Employee();
        apply(employee, request);
        Employee saved = employeeRepository.save(employee);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("empNo", saved.getEmpNo());
        details.put("name", saved.getName());
        details.put("department", saved.getDepartment());
        details.put("section", saved.getSection());
        details.put("designation", saved.getDesignation());
        details.put("email", saved.getEmail());
        auditService.record("EMPLOYEE_CREATED", AuditService.CATEGORY_EMPLOYEE, "Employee", saved.getId(),
                saved.getEmpNo() + " – " + saved.getName(),
                "Added employee " + saved.getEmpNo() + " – " + saved.getName() + " (" + saved.getDepartment() + ")",
                details, "EMPLOYEE_CREATE", auditService.snapshotEmployee(saved));
        return toDto(saved);
    }

    @Transactional
    public EmployeeDtos.ImportResult importCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a CSV file to upload.");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!filename.endsWith(".csv")) {
            throw ApiException.badRequest("Please upload a .csv file (in Excel use File > Save As > CSV).");
        }
        String content = readContent(file);
        if (content.isBlank()) {
            throw ApiException.badRequest("The uploaded file is empty.");
        }

        int imported = 0;
        int updated = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();
        List<String> createdIds = new ArrayList<>();
        List<AuditSnapshots.EmployeeSnapshot> updatedBefore = new ArrayList<>();
        Set<String> capturedUpdates = new HashSet<>();

        try (CSVParser parser = csvFormat().parse(new StringReader(content))) {
            if (!hasColumn(parser, "empNo") || !hasColumn(parser, "name")) {
                throw ApiException.badRequest("The header row must contain at least the columns: " + TEMPLATE_HEADER + ". Download the template and keep the header unchanged.");
            }
            for (CSVRecord record : parser) {
                if (isBlankRecord(record)) {
                    continue;
                }
                String empNo = value(record, "empNo");
                try {
                    EmployeeDtos.EmployeeRequest req = new EmployeeDtos.EmployeeRequest(
                            empNo,
                            value(record, "name"),
                            value(record, "grade"),
                            value(record, "designation"),
                            value(record, "department"),
                            value(record, "section"),
                            normalizeGender(value(record, "gender")),
                            value(record, "email").toLowerCase(Locale.ROOT),
                            emptyToNull(value(record, "roName")),
                            lowerOrNull(value(record, "roEmail")));
                    validate(req);
                    Employee employee = employeeRepository.findByEmpNo(empNo).orElse(null);
                    boolean isNew = employee == null;
                    if (isNew) {
                        employee = new Employee();
                    } else if (capturedUpdates.add(employee.getId())) {
                        updatedBefore.add(auditService.snapshotEmployee(employee));
                    }
                    apply(employee, req);
                    Employee saved = employeeRepository.save(employee);
                    if (isNew) {
                        imported++;
                        createdIds.add(saved.getId());
                    } else {
                        updated++;
                    }
                } catch (ApiException ex) {
                    skipped++;
                    if (errors.size() < 50) {
                        errors.add("Row " + record.getRecordNumber() + (empNo.isBlank() ? "" : " (" + empNo + ")") + ": " + ex.getMessage());
                    }
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw ApiException.badRequest("The CSV file could not be read. " + ex.getMessage());
        }
        if (imported > 0 || updated > 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("file", filename);
            details.put("imported", imported);
            details.put("updated", updated);
            details.put("skipped", skipped);
            auditService.record("EMPLOYEES_IMPORTED", AuditService.CATEGORY_EMPLOYEE, "Employee", null, filename,
                    "Imported employee CSV (" + imported + " added, " + updated + " updated, " + skipped + " skipped)",
                    details, "EMPLOYEE_IMPORT",
                    new AuditSnapshots.EmployeeImportUndo(createdIds, updatedBefore));
        }
        return new EmployeeDtos.ImportResult(imported, updated, skipped, errors);
    }

    public String templateCsv() {
        return TEMPLATE_HEADER + "\n" + TEMPLATE_SAMPLE_ROW + "\n";
    }

    private void apply(Employee employee, EmployeeDtos.EmployeeRequest req) {
        employee.setEmpNo(clean(req.empNo()));
        employee.setName(clean(req.name()));
        employee.setGrade(clean(req.grade()).toUpperCase(Locale.ROOT));
        employee.setDesignation(clean(req.designation()));
        employee.setDepartment(clean(req.department()));
        employee.setSection(clean(req.section()));
        employee.setGender(normalizeGender(req.gender()));
        employee.setEmail(clean(req.email()).toLowerCase(Locale.ROOT));
        employee.setRoName(emptyToNull(req.roName()));
        employee.setRoEmail(emptyToNull(req.roEmail()) == null ? null : clean(req.roEmail()).toLowerCase(Locale.ROOT));
        employee.setActive(true);
    }

    private void validate(EmployeeDtos.EmployeeRequest req) {
        Set<ConstraintViolation<EmployeeDtos.EmployeeRequest>> violations = validator.validate(req);
        if (!violations.isEmpty()) {
            ConstraintViolation<EmployeeDtos.EmployeeRequest> v = violations.iterator().next();
            throw ApiException.badRequest(v.getMessage());
        }
    }

    private EmployeeDtos.EmployeeDto toDto(Employee e) {
        return new EmployeeDtos.EmployeeDto(e.getId(), e.getEmpNo(), e.getName(), e.getGrade(), e.getDesignation(),
                e.getDepartment(), e.getSection(), e.getGender(), e.getEmail(), e.getRoName(), e.getRoEmail(), e.isActive());
    }

    private static CSVFormat csvFormat() {
        return CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .get();
    }

    private static boolean hasColumn(CSVParser parser, String name) {
        return parser.getHeaderMap().keySet().stream().anyMatch(k -> k != null && k.trim().equalsIgnoreCase(name));
    }

    private static String value(CSVRecord record, String column) {
        if (!record.isMapped(column)) {
            return "";
        }
        String v = record.get(column);
        return v == null ? "" : v.trim();
    }

    private static boolean isBlankRecord(CSVRecord record) {
        for (String v : record) {
            if (v != null && !v.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static String readContent(MultipartFile file) {
        try {
            String s = new String(file.getBytes(), StandardCharsets.UTF_8);
            return s.startsWith("\uFEFF") ? s.substring(1) : s;
        } catch (IOException ex) {
            throw ApiException.badRequest("The uploaded file could not be read.");
        }
    }

    private static String normalizeGender(String value) {
        String v = clean(value);
        if (v.equalsIgnoreCase("male") || v.equalsIgnoreCase("m")) {
            return "Male";
        }
        if (v.equalsIgnoreCase("female") || v.equalsIgnoreCase("f")) {
            return "Female";
        }
        if (v.equalsIgnoreCase("other")) {
            return "Other";
        }
        return v;
    }

    private static String emptyToNull(String value) {
        String v = clean(value);
        return v.isEmpty() ? null : v;
    }

    private static String lowerOrNull(String value) {
        String v = emptyToNull(value);
        return v == null ? null : v.toLowerCase(Locale.ROOT);
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
