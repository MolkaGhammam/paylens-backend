package com.paylens.api;

import com.paylens.company.Company;
import com.paylens.company.CompanyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HelloController {

    private final CompanyRepository companies;

    public HelloController(CompanyRepository companies) {
        this.companies = companies;
    }

    public record HelloResponse(
            String companyName, String currency, String defaultLanguage, String messageCode) {}

    @GetMapping("/hello")
    public HelloResponse hello() {
        Company company =
                companies
                        .findFirstByOrderByIdAsc()
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NO_COMPANY"));
        return new HelloResponse(
                company.getName(), company.getCurrency(), company.getDefaultLanguage(), "HELLO");
    }
}
