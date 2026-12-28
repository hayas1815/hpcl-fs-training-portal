package com.hpcl.fs.training.web;

import com.hpcl.fs.training.dto.EmployeeDtos;
import com.hpcl.fs.training.service.EmployeeService;
import jakarta.validation.Valid;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    public EmployeeDtos.EmployeePageDto search(@RequestParam(required = false) String q,
                                               @RequestParam(required = false) String department,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "10") int size) {
        return employeeService.search(q, department, page, size);
    }

    @GetMapping("/search")
    public List<EmployeeDtos.EmployeeDto> quickSearch(@RequestParam(required = false) String q,
                                                      @RequestParam(defaultValue = "8") int limit) {
        return employeeService.quickSearch(q, limit);
    }

    @GetMapping("/departments")
    public List<String> departments() {
        return employeeService.departments();
    }

    @GetMapping("/by-department")
    public List<EmployeeDtos.EmployeeDto> byDepartment(@RequestParam String department) {
        return employeeService.activeByDepartment(department);
    }

    @GetMapping("/import-template")
    public ResponseEntity<ByteArrayResource> importTemplate() {
        byte[] bytes = employeeService.templateCsv().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("employee_import_template.csv").build().toString())
                .body(new ByteArrayResource(bytes));
    }

    @GetMapping("/{empNo}")
    public EmployeeDtos.EmployeeDto byEmpNo(@PathVariable String empNo) {
        return employeeService.getByEmpNo(empNo);
    }

    @PostMapping
    public EmployeeDtos.EmployeeDto create(@Valid @RequestBody EmployeeDtos.EmployeeRequest request) {
        return employeeService.create(request);
    }

    @PostMapping("/import")
    public EmployeeDtos.ImportResult importCsv(@RequestParam("file") MultipartFile file) {
        return employeeService.importCsv(file);
    }
}
