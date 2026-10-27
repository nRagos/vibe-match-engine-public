package com.vibematch.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in disposable database only: -Dtest.postgres.url=jdbc:postgresql://127.0.0.1:55432/emotion_tests */
@EnabledIfSystemProperty(named="test.postgres.url",matches="jdbc:postgresql://127\\.0\\.0\\.1:55432/emotion_tests")
class PostgresEmotionMigrationTest {
    @Test void mainAudienceMigrationUpgradesWithoutChangingItsChecksum() throws Exception {
        withDatabase(url -> {
            var main = Flyway.configure().dataSource(url,"postgres","local-test-only").target("11").load();
            main.migrate();
            int checksum;
            try(var connection=DriverManager.getConnection(url,"postgres","local-test-only");var sql=connection.createStatement();
                var rows=sql.executeQuery("SELECT checksum FROM flyway_schema_history WHERE version='11'")) {
                assertTrue(rows.next());checksum=rows.getInt(1);
            }
            var merged=Flyway.configure().dataSource(url,"postgres","local-test-only").load();
            merged.migrate();merged.validate();
            try(var connection=DriverManager.getConnection(url,"postgres","local-test-only");var sql=connection.createStatement();
                var rows=sql.executeQuery("SELECT checksum FROM flyway_schema_history WHERE version='11'")) {
                assertTrue(rows.next());assertEquals(checksum,rows.getInt(1));
            }
        });
    }

    @Test void appliedDevHistoryCanBeReconciledWithoutRerunningItsCutover(@org.junit.jupiter.api.io.TempDir java.nio.file.Path oldMigrations) throws Exception {
        var source=java.nio.file.Path.of("src/main/resources/db/migration");
        try(var files=java.nio.file.Files.list(source)) {
            for(var file:files.toList()) {
                String name=file.getFileName().toString();
                if(name.equals("V11__create_audience_emotion_profiles.sql") || name.startsWith("V15__")) continue;
                String oldName=name.equals("V14__canonical_eight_emotion_analysis.sql")
                        ? "V11__canonical_eight_emotion_analysis.sql" : name;
                java.nio.file.Files.copy(file,oldMigrations.resolve(oldName));
            }
        }
        withDatabase(url -> {
            Flyway.configure().dataSource(url,"postgres","local-test-only")
                    .locations("filesystem:"+oldMigrations.toString().replace('\\','/')).load().migrate();
            try(var connection=DriverManager.getConnection(url,"postgres","local-test-only");var sql=connection.createStatement()) {
                sql.execute(java.nio.file.Files.readString(java.nio.file.Path.of("scripts/reconcile-dev-migration-history.sql")));
            }
            Flyway.configure().dataSource(url,"postgres","local-test-only").outOfOrder(true).load().migrate();
            Flyway.configure().dataSource(url,"postgres","local-test-only").load().validate();
            try(var connection=DriverManager.getConnection(url,"postgres","local-test-only");var sql=connection.createStatement();
                var rows=sql.executeQuery("SELECT script,checksum FROM flyway_schema_history WHERE version='14'")) {
                assertTrue(rows.next());assertEquals("V14__canonical_eight_emotion_analysis.sql",rows.getString(1));
                assertEquals(-265454076,rows.getInt(2));
            }
        });
    }

    private interface DatabaseCheck { void run(String url) throws Exception; }
    @Test void videoFallbackMigrationAddsNullableTrackingWithoutChangingSavedResults() throws Exception {
        withDatabase(url -> {
            Flyway.configure().dataSource(url,"postgres","local-test-only").target("14").load().migrate();
            try(var connection=DriverManager.getConnection(url,"postgres","local-test-only"); var sql=connection.createStatement()) {
                sql.execute("INSERT INTO creators(id,name,uploaded_content_count) VALUES ('00000000-0000-0000-0000-000000000001','Preserved',1)");
                sql.execute("INSERT INTO social_media_accounts(id,creator_id,platform_type,platform,username,follower_count,engagement_rate,verified,api_managed) VALUES ('00000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000001','YOUTUBE','YOUTUBE','@preserved',100,0,false,false)");
                sql.execute("INSERT INTO youtube_short_candidates(id,version,youtube_video_id,youtube_account_id,title,published_at,duration_seconds,watch_url,confidence,classification_reason,fetched_at,analysis_state,analysed_at,source_snapshot) VALUES ('00000000-0000-0000-0000-000000000003',0,'preserved','00000000-0000-0000-0000-000000000002','Preserved',now(),19,'https://youtu.be/preserved','HIGH','Fixture',now(),'ANALYSED','2026-10-01T00:00:00Z','{\"contentScores\":{\"joy\":0.75}}'::jsonb)");
            }
            var migrated=Flyway.configure().dataSource(url,"postgres","local-test-only").load();migrated.migrate();migrated.validate();
            try(var connection=DriverManager.getConnection(url,"postgres","local-test-only"); var sql=connection.createStatement();
                var rows=sql.executeQuery("SELECT count(*) FROM information_schema.columns WHERE table_name='youtube_short_candidates' AND column_name IN ('imentiv_video_job_id','imentiv_video_job_metadata','previous_analysed_at') AND is_nullable='YES'")) {
                assertTrue(rows.next());assertEquals(3,rows.getInt(1));
            }
            try(var connection=DriverManager.getConnection(url,"postgres","local-test-only"); var sql=connection.createStatement();
                var rows=sql.executeQuery("SELECT source_snapshot->'contentScores'->>'joy',analysed_at,imentiv_video_job_id FROM youtube_short_candidates WHERE youtube_video_id='preserved'")) {
                assertTrue(rows.next());assertEquals("0.75",rows.getString(1));
                assertEquals(java.time.Instant.parse("2026-10-01T00:00:00Z"),rows.getTimestamp(2).toInstant());assertNull(rows.getString(3));
            }
        });
    }
    private void withDatabase(DatabaseCheck check) throws Exception {
        String base=System.getProperty("test.postgres.url");
        String name="merged_history_"+java.util.UUID.randomUUID().toString().replace("-","");
        try(var connection=DriverManager.getConnection(base,"postgres","local-test-only");var sql=connection.createStatement()) {
            sql.execute("CREATE DATABASE "+name);
        }
        try { check.run(base.substring(0,base.lastIndexOf('/')+1)+name); }
        finally {
            try(var connection=DriverManager.getConnection(base,"postgres","local-test-only");var sql=connection.createStatement()) {
                sql.execute("DROP DATABASE "+name+" WITH (FORCE)");
            }
        }
    }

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
        var cutover=Flyway.configure().dataSource(url,"postgres","local-test-only").target("14").load();cutover.migrate();
        try(var connection=DriverManager.getConnection(url,"postgres","local-test-only");var sql=connection.createStatement();
            var result=sql.executeQuery("SELECT checksum FROM flyway_schema_history WHERE version='14'")) {
            assertTrue(result.next());assertEquals(-265454076,result.getInt(1),"The renamed canonical cutover must retain its applied checksum");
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
