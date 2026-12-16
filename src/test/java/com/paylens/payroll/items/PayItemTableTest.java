package com.paylens.payroll.items;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylens.payroll.engine.PayItem;
import com.paylens.support.PostgresTestConfig;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(PostgresTestConfig.class)
class PayItemTableTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void theTableMatchesTheEngineCatalogue() {
        List<String> rows =
                jdbc.query(
                        "SELECT * FROM pay_item ORDER BY sort_order",
                        (rs, i) ->
                                String.join(
                                        " ",
                                        rs.getString("code"),
                                        rs.getString("section"),
                                        rs.getString("unit"),
                                        "" + rs.getBoolean("cnss_subject"),
                                        "" + rs.getBoolean("tax_subject"),
                                        "" + rs.getBoolean("one_off")));
        List<String> engine =
                Arrays.stream(PayItem.values())
                        .map(
                                p ->
                                        String.join(
                                                " ",
                                                p.name(),
                                                p.section().name(),
                                                p.unit().name(),
                                                "" + p.changesGross(),
                                                "" + p.changesGross(),
                                                "" + p.oneOff()))
                        .toList();
        assertThat(rows).isEqualTo(engine);
    }
}
