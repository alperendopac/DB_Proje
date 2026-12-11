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

    private final EmployeeRepository employeeRepository;
    private final AuditService auditService;

    public EmployeeService(EmployeeRepository employeeRepository, AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
    }

    public List<Employee> searchEmployees(String keyword, String gorev) {
        return employeeRepository.search(keyword, gorev);
    }

    public List<String> getDistinctGorevler() {
        return employeeRepository.findDistinctGorevler();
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
    public int createEmployee(String isim, String soyisim, String gorev, int yas, BigDecimal maas) {
        validateEmployeeFields(isim, soyisim, gorev, yas, maas);
        Employee emp = new Employee();
        emp.setIsim(isim.trim());
        emp.setSoyisim(soyisim.trim());
        emp.setGorev(gorev.trim());
        emp.setYas(yas);
        emp.setMaas(maas);

        int id = employeeRepository.insert(emp);
        auditService.log("EMPLOYEE_CREATED", "CALISANLAR", String.valueOf(id),
                "Added employee " + emp.getIsim() + " " + emp.getSoyisim() + " (" + emp.getGorev() + ")");
        return id;
    }

    @Transactional
    public void updateEmployee(int id, String isim, String soyisim, String gorev, int yas, BigDecimal maas) {
        validateEmployeeFields(isim, soyisim, gorev, yas, maas);
        employeeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found: #" + id));

        Employee emp = new Employee();
        emp.setCalisanId(id);
        emp.setIsim(isim.trim());
        emp.setSoyisim(soyisim.trim());
        emp.setGorev(gorev.trim());
        emp.setYas(yas);
        emp.setMaas(maas);

        employeeRepository.update(emp);
        auditService.log("EMPLOYEE_UPDATED", "CALISANLAR", String.valueOf(id),
                "Updated employee #" + id + " (" + emp.getIsim() + " " + emp.getSoyisim() + ", " + emp.getGorev() + ")");
    }

    @Transactional
    public void deleteEmployee(int id) {
        Employee existing = employeeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found: #" + id));
        employeeRepository.deleteById(id);
        auditService.log("EMPLOYEE_DELETED", "CALISANLAR", String.valueOf(id),
                "Deleted employee " + existing.getIsim() + " " + existing.getSoyisim());
    }

    private void validateEmployeeFields(String isim, String soyisim, String gorev, int yas, BigDecimal maas) {
        if (isim == null || isim.isBlank() || soyisim == null || soyisim.isBlank() || gorev == null || gorev.isBlank()) {
            throw new IllegalArgumentException("First name (isim), last name (soyisim), and role/title (görev) are required.");
        }
        if (yas < 18 || yas > 100) {
            throw new IllegalArgumentException("Age (yaş) must be between 18 and 100.");
        }
        if (maas == null || maas.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Salary (maaş) must be zero or positive.");
        }
    }
}
