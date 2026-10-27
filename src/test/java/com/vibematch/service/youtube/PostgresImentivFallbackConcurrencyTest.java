package com.vibematch.service.youtube;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

/**
 * Repeats request-cache, job-reuse and attempt-lock contracts against disposable PostgreSQL.
 *
 * @author Gabriel Chetty
 */
@EnabledIfSystemProperty(named="test.postgres.url",matches="jdbc:postgresql://127\\.0\\.0\\.1:55432/emotion_tests")
@DataJpaTest(properties={"spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/emotion_tests",
        "spring.datasource.username=postgres", "spring.datasource.password=local-test-only",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate", "spring.jpa.show-sql=false"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
class PostgresImentivFallbackConcurrencyTest extends YoutubeAnalysisPersistenceConcurrencyTest {}
