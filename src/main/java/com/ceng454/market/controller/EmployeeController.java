package com.ceng454.market.controller;

import com.ceng454.market.service.EmployeeService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

@Controller
@RequestMapping("/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'employees', 'SELECT')")
    public String listEmployees(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String jobTitle,
                                Model model) {
        model.addAttribute("activePage", "employees");
        model.addAttribute("employees", employeeService.searchEmployees(keyword, jobTitle));
        model.addAttribute("jobTitles", employeeService.getDistinctJobTitles());
        model.addAttribute("allowedJobTitles", EmployeeService.ALLOWED_JOB_TITLES);
        model.addAttribute("keyword", keyword != null ? keyword : "");
        model.addAttribute("selectedJobTitle", jobTitle != null ? jobTitle : "");
        model.addAttribute("totalEmployees", employeeService.countAll());
        model.addAttribute("totalSalary", employeeService.getTotalSalary());
        model.addAttribute("averageSalary", employeeService.getAverageSalary());
        model.addAttribute("averageAge", employeeService.getAverageAge());
        return "employees/list";
    }

    @PostMapping("/create")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'employees', 'INSERT')")
    public String createEmployee(@RequestParam String firstName,
                                 @RequestParam String lastName,
                                 @RequestParam String jobTitle,
                                 @RequestParam int age,
                                 @RequestParam BigDecimal salary,
                                 RedirectAttributes redirectAttributes) {
        try {
            int id = employeeService.createEmployee(firstName, lastName, jobTitle, age, salary);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Employee #" + id + " (" + firstName.trim() + " " + lastName.trim() + ") added to employees table.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not add employee: " + e.getMessage());
        }
        return "redirect:/employees";
    }

    @PostMapping("/{id}/update")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'employees', 'UPDATE')")
    public String updateEmployee(@PathVariable int id,
                                 @RequestParam String firstName,
                                 @RequestParam String lastName,
                                 @RequestParam String jobTitle,
                                 @RequestParam int age,
                                 @RequestParam BigDecimal salary,
                                 RedirectAttributes redirectAttributes) {
        try {
            employeeService.updateEmployee(id, firstName, lastName, jobTitle, age, salary);
            redirectAttributes.addFlashAttribute("successMessage", "Employee #" + id + " updated.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not update employee: " + e.getMessage());
        }
        return "redirect:/employees";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("@perm.hasTablePrivilege(authentication, 'employees', 'DELETE')")
    public String deleteEmployee(@PathVariable int id, RedirectAttributes redirectAttributes) {
        try {
            employeeService.deleteEmployee(id);
            redirectAttributes.addFlashAttribute("successMessage", "Employee #" + id + " deleted.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Could not delete employee: " + e.getMessage());
        }
        return "redirect:/employees";
    }
}
