package com.vibematch.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in disposable database only: -Dtest.postgres.url=jdbc:postgresql://127.0.0.1:55432/emotion_tests */
@EnabledIfSystemProperty(named="test.postgres.url",matches="jdbc:postgresql://127\\.0\\.0\\.1:55432/emotion_tests")
class PostgresEmotionMigrationTest {
    @Test void forwardMigrationPreservesVectorsAndArchivesLegacyCreatorProfile() throws Exception {
        String baseUrl=System.getProperty("test.postgres.url");
        String database="emotion_migration_"+java.util.UUID.randomUUID().toString().replace("-", "");
        try(var admin=DriverManager.getConnection(baseUrl,"postgres","local-test-only");var sql=admin.createStatement()) { sql.execute("CREATE DATABASE "+database); }
        String url=baseUrl.substring(0,baseUrl.lastIndexOf('/')+1)+database;
        try {
        var old=Flyway.configure().dataSource(url,"postgres","local-test-only").target("10").load();old.migrate();
        try(var connection=DriverManager.getConnection(url,"postgres","local-test-only");var sql=connection.createStatement()) {
            sql.execute("INSERT INTO brands(id,name,industry) VALUES ('00000000-0000-0000-0000-000000000001','Test','Test') ON CONFLICT DO NOTHING");
            sql.execute("INSERT INTO emotion_vectors(id) VALUES ('00000000-0000-0000-0000-000000000002') ON CONFLICT DO NOTHING");
            sql.execute("INSERT INTO emotion_vector_weights(emotion_vector_id,emotion,weight) VALUES ('00000000-0000-0000-0000-000000000002','JOY',0.123),('00000000-0000-0000-0000-000000000002','TRUST',0.812) ON CONFLICT DO NOTHING");
            sql.execute("INSERT INTO emotional_profiles(id,emotional_model,emotion_vector_id) VALUES ('00000000-0000-0000-0000-000000000003','OLD','00000000-0000-0000-0000-000000000002') ON CONFLICT DO NOTHING");
            sql.execute("INSERT INTO creators(id,name,uploaded_content_count,emotional_profile_id) VALUES ('00000000-0000-0000-0000-000000000004','Legacy',7,'00000000-0000-0000-0000-000000000003') ON CONFLICT DO NOTHING");
            sql.execute("INSERT INTO campaigns(id,name,objective,proposition,status,verification_badge_required,vibe_match_threshold,brand_id,emotional_profile_id) VALUES ('00000000-0000-0000-0000-000000000005','Legacy','Objective','Proposition','APPROVED',false,0.5,'00000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000003') ON CONFLICT DO NOTHING");
        }
        var cutover=Flyway.configure().dataSource(url,"postgres","local-test-only").target("11").load();cutover.migrate();
        try(var connection=DriverManager.getConnection(url,"postgres","local-test-only");var sql=connection.createStatement();
            var result=sql.executeQuery("SELECT checksum FROM flyway_schema_history WHERE version='11'")) {
            assertTrue(result.next());assertEquals(-265454076,result.getInt(1),"V11 must retain its originally applied checksum");
        }
        var current=Flyway.configure().dataSource(url,"postgres","local-test-only").load();current.migrate();current.validate();
        try(var connection=DriverManager.getConnection(url,"postgres","local-test-only");var sql=connection.createStatement()) {
            try(var result=sql.executeQuery("SELECT emotion_review_required FROM campaigns")) { assertTrue(result.next());assertTrue(result.getBoolean(1)); }
            try(var result=sql.executeQuery("SELECT (previous_emotion_profile->>'joy')::float8, previous_analysed_content_count FROM creators")) { assertTrue(result.next());assertEquals(.123,result.getDouble(1));assertEquals(7,result.getInt(2)); }
            try(var result=sql.executeQuery("SELECT weight FROM emotion_vector_weights WHERE emotion='TRUST'")) { assertTrue(result.next());assertEquals(.812,result.getDouble(1)); }
            try(var result=sql.executeQuery("SELECT COUNT(*) FROM information_schema.columns WHERE table_name='campaigns' AND column_name LIKE 'target_%'")) { result.next();assertEquals(0,result.getInt(1)); }
            try(var result=sql.executeQuery("SELECT imentiv_audio_job_id FROM youtube_short_candidates LIMIT 0")) { assertFalse(result.next()); }
            try(var result=sql.executeQuery("SELECT version FROM flyway_schema_history WHERE version='12' AND success")) { assertTrue(result.next()); }
            try(var result=sql.executeQuery("SELECT campaign_suggestion FROM campaigns")) { assertTrue(result.next());assertNull(result.getString(1)); }
            try(var result=sql.executeQuery("SELECT evidence_coverage FROM emotional_profiles")) { assertTrue(result.next());assertNull(result.getString(1)); }
            try(var result=sql.executeQuery("SELECT explanation_snapshot FROM vibe_match_scores LIMIT 0")) { assertFalse(result.next()); }
            try(var result=sql.executeQuery("SELECT version FROM flyway_schema_history WHERE version='13' AND success")) { assertTrue(result.next()); }
        }
        } finally {
            try(var admin=DriverManager.getConnection(baseUrl,"postgres","local-test-only");var sql=admin.createStatement()) { sql.execute("DROP DATABASE "+database+" WITH (FORCE)"); }
        }
    }
}
