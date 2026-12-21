package com.paylens.support;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.util.Map;

/**
 * January 2027 as the Phase 3 story starts: the five inputs, Walid leaving, approved by Leila. The
 * test's one transaction is flushed so JDBC reads see the approval.
 */
public final class JanuaryStory {

    private JanuaryStory() {}

    public static void approve(Api api, EntityManager entities) throws Exception {
        String karim = api.bearer("karim@medina-co.tn");
        String leila = api.bearer("leila@medina-co.tn");
        api.put(
                karim,
                "/api/employees/0031",
                Map.of(
                        "fullName", "Sarra Mejri",
                        "hireDate", "2025-06-15",
                        "familySituation", "SINGLE",
                        "children", 0));
        api.put(karim, "/api/employees/0023/end-date", Map.of("endDate", "2027-01-15"));
        input(api, karim, "0008", "EXPENSE_REIMBURSEMENT", "120");
        input(api, karim, "0017", "OVERTIME", "10");
        input(api, karim, "0023", "SALARY_ADVANCE", "200");
        input(api, karim, "0031", "UNPAID_ABSENCE", "2");
        input(api, karim, "0042", "BONUS", "500");
        api.post(leila, "/api/runs", Map.of("period", "2027-01")).andExpect(status().isCreated());
        api.post(leila, "/api/runs/2027-01/calculate", null)
                .andExpect(jsonPath("$.totals.net").value("12760.198"));
        api.post(leila, "/api/runs/2027-01/approve", null).andExpect(status().isOk());
        entities.flush();
    }

    private static void input(Api api, String karim, String number, String item, String value)
            throws Exception {
        api.put(
                        karim,
                        "/api/periods/2027-01/inputs/%s/%s".formatted(number, item),
                        Map.of("value", value))
                .andExpect(status().isOk());
    }
}
