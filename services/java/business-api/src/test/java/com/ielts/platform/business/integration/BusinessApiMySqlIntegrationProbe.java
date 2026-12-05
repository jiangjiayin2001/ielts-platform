package com.ielts.platform.business.integration;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class BusinessApiMySqlIntegrationProbe {

    private static final String PROBE_TABLE = "__m0_4_4_probe";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void usesApplicationDataSourceAndEnforcesMinimumPermissions() {
        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        assertThat(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("ielts_platform");
        assertThat(jdbcTemplate.queryForObject("SELECT CURRENT_USER()", String.class)).startsWith("ielts_app@");
        assertThat(jdbcTemplate.queryForObject("SELECT @@session.time_zone", String.class)).isEqualTo("+00:00");

        jdbcTemplate.update("DELETE FROM " + PROBE_TABLE);
        assertThat(jdbcTemplate.update(
                "INSERT INTO " + PROBE_TABLE + " (id, value) VALUES (?, ?)",
                1,
                "inserted"
        )).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT value FROM " + PROBE_TABLE + " WHERE id = ?",
                String.class,
                1
        )).isEqualTo("inserted");

        assertThat(jdbcTemplate.update(
                "UPDATE " + PROBE_TABLE + " SET value = ? WHERE id = ?",
                "updated",
                1
        )).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT value FROM " + PROBE_TABLE + " WHERE id = ?",
                String.class,
                1
        )).isEqualTo("updated");

        assertThat(jdbcTemplate.update("DELETE FROM " + PROBE_TABLE + " WHERE id = ?", 1)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + PROBE_TABLE,
                Integer.class
        )).isZero();

        assertThatThrownBy(() -> jdbcTemplate.execute(
                "CREATE TABLE __m0_4_4_forbidden_create (id INT)"
        )).isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbcTemplate.execute(
                "ALTER TABLE " + PROBE_TABLE + " ADD COLUMN forbidden_column INT"
        )).isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbcTemplate.execute(
                "DROP TABLE " + PROBE_TABLE
        )).isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbcTemplate.execute(
                "CREATE USER 'm0_4_4_forbidden_user'@'%' IDENTIFIED BY RANDOM PASSWORD"
        )).isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbcTemplate.execute(
                "GRANT SELECT ON ielts_platform.* TO 'ielts_migrator'@'%'"
        )).isInstanceOf(DataAccessException.class);
    }
}