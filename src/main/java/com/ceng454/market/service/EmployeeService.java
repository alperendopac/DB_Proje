package com.ceng454.market.service;

import com.ceng454.market.model.Employee;
import com.ceng454.market.repository.EmployeeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class EmployeeService {

    public static final List<String> ALLOWED_JOB_TITLES = List.of(
            "Store Manager",
            "Section Lead",
            "Inventory Control Clerk",
            "Cashier",
            "Warehouse Associate",
            "Deli Specialist",
            "Butcher",
            "Greengrocer"
    );

    private final EmployeeRepository employeeRepository;
    private final AuditService auditService;

    public EmployeeService(EmployeeRepository employeeRepository, AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
    }

    public List<Employee> searchEmployees(String keyword, String jobTitle) {
        return employeeRepository.search(keyword, jobTitle);
    }

    public List<String> getAllowedJobTitles() {
        return ALLOWED_JOB_TITLES;
    }

    public List<String> getDistinctJobTitles() {
        return employeeRepository.findDistinctJobTitles();
    }

    public Optional<Employee> getEmployeeById(int id) {
        return employeeRepository.findById(id);
    }

    public int countAll() {
        return employeeRepository.countAll();
    }

    public BigDecimal getTotalSalary() {
        return employeeRepository.calculateTotalSalary();
    }

    public BigDecimal getAverageSalary() {
        return employeeRepository.calculateAverageSalary();
    }

    public BigDecimal getAverageAge() {
        return employeeRepository.calculateAverageAge();
    }

    @Transactional
    public int createEmployee(String firstName, String lastName, String jobTitle, int age, BigDecimal salary) {
        validateEmployeeFields(firstName, lastName, jobTitle, age, salary);
        Employee emp = new Employee();
        emp.setFirstName(firstName.trim());
        emp.setLastName(lastName.trim());
        emp.setJobTitle(jobTitle.trim());
        emp.setAge(age);
        emp.setSalary(salary);

        int id = employeeRepository.insert(emp);
        auditService.log("EMPLOYEE_CREATED", "EMPLOYEES", String.valueOf(id),
                "Added employee " + emp.getFirstName() + " " + emp.getLastName() + " (" + emp.getJobTitle() + ")");
        return id;
    }

    @Transactional
    public void updateEmployee(int id, String firstName, String lastName, String jobTitle, int age, BigDecimal salary) {
        validateEmployeeFields(firstName, lastName, jobTitle, age, salary);
        employeeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found: #" + id));

        Employee emp = new Employee();
        emp.setEmployeeId(id);
        emp.setFirstName(firstName.trim());
        emp.setLastName(lastName.trim());
        emp.setJobTitle(jobTitle.trim());
        emp.setAge(age);
        emp.setSalary(salary);

        employeeRepository.update(emp);
        auditService.log("EMPLOYEE_UPDATED", "EMPLOYEES", String.valueOf(id),
                "Updated employee #" + id + " (" + emp.getFirstName() + " " + emp.getLastName() + ", " + emp.getJobTitle() + ")");
    }

    @Transactional
    public void deleteEmployee(int id) {
        Employee existing = employeeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found: #" + id));
        employeeRepository.deleteById(id);
        auditService.log("EMPLOYEE_DELETED", "EMPLOYEES", String.valueOf(id),
                "Deleted employee " + existing.getFirstName() + " " + existing.getLastName());
    }

    private void validateEmployeeFields(String firstName, String lastName, String jobTitle, int age, BigDecimal salary) {
        if (firstName == null || firstName.isBlank() || lastName == null || lastName.isBlank() || jobTitle == null || jobTitle.isBlank()) {
            throw new IllegalArgumentException("First name, last name, and job title are required.");
        }
        if (!ALLOWED_JOB_TITLES.contains(jobTitle.trim())) {
            throw new IllegalArgumentException("Invalid job title. Please select one of the predefined job titles.");
        }
        if (age < 18 || age > 100) {
            throw new IllegalArgumentException("Age must be between 18 and 100.");
        }
        if (salary == null || salary.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Salary must be zero or positive.");
        }
    }
}
