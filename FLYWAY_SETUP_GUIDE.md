# Flyway Has Been Added; Please Do the Following Before Your Next Coding Session

## 1. Pull and resolve dependencies

Pull the latest from **dev** banch (not ~~main~~) and run `./mvnw.cmd dependency:resolve` to download the two new Flyway dependencies.

## 2. Drop and recreate your local database

Drop and recreate your local database so Flyway can start clean. With Docker running:

```powershell
docker compose down -v
docker compose up -d
```

The `-v` flag deletes the old database volume. This is necessary because your old schema was created by Hibernate's `ddl-auto: update`, and Flyway needs to apply the migrations from scratch on a clean database.

## 3. Run the app

Run the app with `./mvnw.cmd spring-boot:run`. You should see Flyway log lines like:
```

Migrating schema "public" to version "1 - initial baseline"

Migrating schema "public" to version "2 - add notes to creator"

Migrating schema "public" to version "3 - remove notes from creator"

Schema "public" is up to date. No migration necessary.

```
If you see all of those, Flyway is working correctly on your machine.

To verify that the migrations were recorded in PostgreSQL, run:

```powershell
docker compose exec -T db psql -U postgres -d vibematch -c "SELECT installed_rank, version, description, type, success FROM flyway_schema_history;"
```

You should see output like:

```
installed_rank | version |        description        |   type   | success 
----------------+---------+---------------------------+----------+-------
              1 | 1       | << Flyway Baseline >>     | BASELINE | t
              2 | 2       | add notes to creator      | SQL      | t
              3 | 3       | remove notes from creator | SQL      | t
(3 rows)
```

## 4. Do not change ddl-auto back to update

It is now set to `validate`. Hibernate will only check the schema. It will never create or alter tables. If you add or change an entity and the app fails to start with a schema mismatch, that means you need to write a migration file.

## 5. How to write a migration going forward

Create a new file in `src/main/resources/db/migration/` named `V<next number>__<description>.sql` (two underscores). Write the SQL directly: `ALTER TABLE`, `CREATE TABLE`, `CREATE INDEX`, etc. Commit it in the same PR as your entity change. Check the current highest version number in that folder before choosing yours.

## 6. Never edit a migration file that has already been applied

If you made a mistake in V4, write V5 to fix it. Flyway stores checksums and will refuse to start if a previously applied file has been modified.

## 7. Your .env file does not need any changes

The database connection still points to your local Docker Postgres for now. A separate change to move the database to a hosted service will come later.

If the app does not start or Flyway throws errors, reach out so we can troubleshoot.
