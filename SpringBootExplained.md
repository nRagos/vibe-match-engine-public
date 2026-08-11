# VibeMatch: Spring Boot Application Guide

This document explains the purpose, structure, and behaviour of the VibeMatch Spring Boot backend. It is written to understand how the application fits into the broader system, how it is organised internally, and what each layer is responsible for. Where work has not yet been implemented, this is labelled clearly as tentative.

---

## 1. What VibeMatch Is and What This Application Solves

VibeMatch is a platform that matches brand campaigns with content creators based on emotional alignment rather than surface-level metrics such as follower counts or engagement rates. The premise is that a brand campaign carries an intended emotional profile, and a content creator carries an observable emotional profile derived from their published content. The system computes a Vibe Match Score that expresses how closely a creator's emotional output aligns with a campaign's emotional intent.

The broader VibeMatch system involves several components: a React frontend, this Spring Boot backend, a FastAPI microservice that performs emotion extraction, a PostgreSQL database, Amazon S3 for content storage, and Elasticsearch for rapid scoring across large creator populations.

This Spring Boot application is the central orchestrator of that system. It is responsible for:

- Receiving requests from the React frontend and enforcing authentication
- Managing campaign and creator data through a structured persistence layer
- Coordinating with the FastAPI service to obtain emotional metadata about creator content
- Consolidating emotional data into creator profiles and computing Vibe Match Scores
- Serving results back to the frontend in a controlled and consistent format

The application does not perform emotion extraction itself. It does not interact with creator content directly for analysis purposes. Those responsibilities belong to FastAPI. The Spring Boot backend calls FastAPI, receives the results, and acts on them.

---

## 2. Project Structure and Package Responsibilities

The application follows a standard layered architecture. All application code lives under `src/main/java/com/vibematch/` and is organised into six packages.

### controller/

This package contains the REST controllers that serve as the entry point for all HTTP traffic from the React frontend. Every endpoint is versioned under `/api/v1/`. Controllers in this package are responsible only for receiving requests, delegating to the appropriate service, and returning responses. They contain no business logic. The controller layer is the boundary between the outside world and the application internals.

### service/

This package contains the core business logic of the application. It is the most significant layer in the codebase. Responsibilities that will live here include:

- Processing campaign metadata submitted by a Brand Manager
- Orchestrating calls to the FastAPI service to retrieve emotional data for creator content
- Consolidating multiple pieces of emotional data into a coherent creator emotional profile
- Running the Vibe Match scoring algorithm, which computes how closely a creator's emotional profile aligns with a campaign's target emotional profile
- Applying heuristics such as recency bias, where more recent content is weighted more heavily when building a creator's emotional profile

The scoring algorithm and the heuristics applied to emotional data before scoring are the intellectual core of the VibeMatch product. All of that logic lives in this package.

### repository/

This package contains Spring Data JPA repository interfaces. Each repository corresponds to a JPA entity in the model package and provides the methods used to read from and write to the PostgreSQL database. The service layer calls repositories; repositories do not call services. No SQL is written manually here unless a query cannot be expressed through standard Spring Data conventions, in which case JPQL or a named query may be used. This is to be confirmed during implementation.

### model/

This package contains the JPA entity classes that map directly to PostgreSQL tables. The key domain concepts that will be represented here include:

- Campaigns, carrying the emotional profile defined by a Brand Manager
- Campaign emotional profiles, expressing the target emotional signature for a campaign
- Creators, representing the content creators in the system
- Creator emotional profiles, consolidating the emotional data extracted from a creator's content
- Vibe Match results, recording the computed score for a given creator-campaign pairing

Lombok will be used in this package for reducing boilerplate. Specifically, `@Getter` and `@Setter` will be applied separately rather than using `@Data`. This is a deliberate choice: `@Data` generates `equals`, `hashCode`, and `toString` methods that can cause problems with lazy-loaded JPA collections, leading to unintended database queries or stack overflows during serialisation.

### dto/

This package contains Data Transfer Objects. These are plain classes used to carry data between the frontend and the backend without exposing JPA entity internals directly. Exposing entities directly over HTTP is a common source of problems, including accidental serialisation of lazy-loaded collections and tight coupling between the database schema and the API contract. DTOs decouple the two. The mapping between entities and DTOs will be handled in the service layer. The exact mapping strategy is to be confirmed.

### config/

This package contains application configuration classes. The primary concern here is Spring Security, which will be configured to enforce JWT-based authentication across protected endpoints. Any application-level beans that do not belong naturally in another package will also be declared here.

---

## 3. How a Request Flows Through the System

To make the layered architecture concrete, consider the example of a Brand Manager creating a new campaign.

1. **Frontend to controller:** The React frontend sends an HTTP POST request to an endpoint under `/api/v1/`. The request includes the campaign details and the target emotional profile the Brand Manager has defined. The controller receives the request, validates the incoming data using the DTO for campaign creation, and passes it to the relevant service.

2. **Controller to service:** The service receives the campaign data. It applies any business rules relevant to campaign creation, such as validating that the emotional profile is complete and within acceptable parameters. It then prepares the data for persistence.

3. **Service to repository:** The service calls the campaign repository to persist the new campaign and its associated emotional profile as JPA entities. The repository translates this into an INSERT operation against the PostgreSQL database.

4. **Database confirmation:** PostgreSQL stores the campaign. The repository returns the persisted entity to the service.

5. **Service to controller:** The service maps the persisted entity to a response DTO and returns it to the controller.

6. **Controller to frontend:** The controller wraps the DTO in an HTTP response with the appropriate status code and returns it to the React frontend.

At no point in this flow does any layer reach across to another layer other than its immediate neighbour. Controllers call services, services call repositories, repositories talk to the database. This separation is what makes the codebase testable and maintainable.

---

## 4. Communication with FastAPI

The VibeMatch system includes a separate FastAPI microservice that is responsible for extracting emotions from creator content. This is not part of this Spring Boot project. Spring Boot communicates with FastAPI over HTTP.

### What Spring Boot sends

When the system needs to build or update a creator's emotional profile, the Spring Boot service layer makes an outbound HTTP call to FastAPI. It sends a reference to the creator content to be analysed, which may include video, audio, or caption data retrieved from Amazon S3. The exact request format is to be confirmed.

### What Spring Boot expects back

FastAPI returns structured emotional metadata describing the emotions detected in the content. This may include emotion labels, confidence scores, and audience-level emotional signals derived from comment analysis via OpenAI. The Spring Boot service receives this response and processes it to update the creator's emotional profile in PostgreSQL.

### Why emotion extraction lives outside Spring Boot

The decision to place emotion extraction in a dedicated FastAPI service rather than inside Spring Boot reflects the nature of the work involved. Emotion extraction from video, audio, and text is a machine-learning-heavy task. Python has a significantly richer ecosystem for machine learning than Java, and FastAPI is well suited to serving ML model inference. Keeping this responsibility separate also means that the two services can be scaled, deployed, and updated independently.

The Spring Boot application must not attempt to perform emotion extraction itself. Its role in this interaction is to orchestrate the call, receive the result, and act on it.

### OpenAI and comment analysis

OpenAI is used within the FastAPI layer to analyse creator engagement data, specifically audience comments, and extract the emotions that a creator's content evokes in their audience. This is distinct from direct analysis of the content itself. Spring Boot receives the consolidated output of this analysis as part of the emotional metadata returned by FastAPI. Spring Boot does not call OpenAI directly.

---

## 5. Imentiv Audio Integration

This section describes an integration that is already implemented, unlike most of section 4 above, which describes the tentative FastAPI pipeline. For the specific case of analysing a YouTube Short, the Spring Boot application calls two external providers directly from the service layer, Gemini and Imentiv, rather than routing through FastAPI. This is a deliberate exception to the general "Spring Boot does not perform emotion extraction itself" rule stated in section 4: for this one content type, the emotion extraction call is simple enough (a single HTTP request per provider, given a public video URL) that a dedicated FastAPI round trip was not judged necessary.

### What Imentiv Audio does

Imentiv is a speech emotion recognition provider. Given a public video URL, it analyses the vocal track alone: pitch, tone, rhythm, and vocal energy, and returns eight emotion scores plus a valence and arousal reading. `ImentivAudioEmotionService` (`src/main/java/com/vibematch/service/ImentivAudioEmotionService.java`) submits the same YouTube watch URL that Gemini receives to `POST {imentiv.base-url}/v2/audios`, then polls `GET {imentiv.base-url}/v2/audios/{audioId}` at a configurable interval until the analysis reaches a terminal state or a timeout is reached. All four of these settings, the API key, base URL, poll interval, and poll timeout, are configured under the `imentiv` prefix in `application.yml` and can be overridden per environment.

Imentiv is optional. If `imentiv.api-key` is blank, the service logs a warning at startup rather than failing to start, and reports itself as disabled via `isEnabled()`. Callers check this flag before attempting an Imentiv call, and a failed or disabled Imentiv call never fails the overall analysis, Gemini's result alone remains a valid outcome. This matters because not every developer or environment will have an Imentiv key configured.

### Emotion mapping

Imentiv's eight emotions do not line up one to one with the Plutchik model used everywhere else in this codebase, so `ImentivAudioEmotionMapper` (`src/main/java/com/vibematch/service/mapper/ImentivAudioEmotionMapper.java`) translates between the two. Six of Imentiv's emotions map directly onto a Plutchik axis: happiness to Joy, anger to Anger, sadness to Sadness, fear to Fear, surprise to Surprise, and disgust to Disgust. The remaining two require judgement calls:

- **Boredom becomes Anticipation, inverted.** Plutchik's model has no axis for boredom, but boredom is reasonably understood as the functional opposite of anticipation: a bored listener is one who expects nothing interesting to happen. Rather than discard this signal, the mapper inverts it: `anticipation = 1.0 - boredom`. A highly bored reading therefore produces a low anticipation score, and vice versa.
- **Neutral is discarded entirely.** Neutral represents the absence of emotional signal in the audio, not a positive reading on any particular axis. Mapping it anywhere, even as a small contribution spread across all axes, would manufacture a signal that was never actually present. It is simply dropped.
- **Trust has no audio correlate and is always set to 0.0.** Trust is a relational emotion, it describes a stance toward someone or something, and prosody alone cannot reliably measure it. The Trust dimension of a creator's profile is instead carried entirely by Gemini's visual analysis signal, which can observe facial expression, framing, and content context that audio alone cannot.

### Aggregating two signal types

Once both Gemini's visual analysis and Imentiv's audio analysis have completed for the same content item, `EmotionalProfileHandler.handleMultimodalYoutubeVideoAnalysis()` (`src/main/java/com/vibematch/service/EmotionalProfileHandler.java`) packages both results as separate `ContentEmotionOutput` objects sharing the same content identifier, one tagged `VISUAL_ANALYSIS`, the other `AUDIO_ANALYSIS`. `CreatorEmotionalProfileBuilder` groups outputs by content identifier and combines same-item signals into one `EmotionVector`, using each `ContentSignalType`'s base weight to compute a per-axis weighted average rather than a simple sum.

The base weights, defined in `ContentSignalType` (`src/main/java/com/vibematch/model/enums/ContentSignalType.java`), currently are `VISUAL_ANALYSIS = 0.60` and `AUDIO_ANALYSIS = 0.40` (`CAPTION_TEXT` and `TRANSCRIPT_TEXT`, not yet active, are both `0.20`). Visual analysis carries the larger share because Gemini analyses the full video holistically, covering visual content, facial expressions, body language, scene composition, and audible delivery together, giving it the broadest view of the content. Audio analysis carries a real but smaller share: it is a narrower signal, limited to the vocal dimension, but a more scientifically grounded one, coming from a model dedicated specifically to speech emotion recognition rather than a general-purpose multimodal model. These are initial calibration values and are expected to be revised once there is enough real creator content to test them against.

If Imentiv did not run for a given content item, whether because it is disabled, not configured, or the call failed, the pipeline falls back to `handleGeminiYoutubeVideoAnalysis()`, which builds the creator's profile from Gemini's visual signal alone, exactly as it did before Imentiv was introduced.

---

## 6. Amazon S3 and Elasticsearch

### Amazon S3

Amazon S3 is used to temporarily store scraped creator content, including videos and captions, before that content is processed for emotion extraction. Spring Boot's role in relation to S3 is to manage references to content stored there and to coordinate the handoff of content references to FastAPI when emotion extraction is needed. Spring Boot does not store content directly into S3 itself during the initial scraping phase. The exact scraping pipeline and upload mechanism are to be confirmed.

### Elasticsearch

Elasticsearch is used to support rapid computation of Vibe Match Scores across a large population of creators. Once emotional profiles and scores have been computed and stored, querying PostgreSQL for ranked results across thousands of creators would be slow. Elasticsearch provides the indexing and retrieval performance needed to make that ranking fast at scale.

Spring Boot's role is to index relevant data into Elasticsearch when creator profiles or scores are updated, and to query Elasticsearch when the frontend requests a ranked list of creators for a campaign. The internal logic for constructing and running those queries will live in the service layer. The configuration for the Elasticsearch client will live in the config package.

---

## 7. Database Management

The database is PostgreSQL 16, running locally via Docker Compose on port 5432. The database name is `vibematch`. Connection details, including the URL, username, and password, are loaded from environment variables defined in a `.env` file at the project root. The `.env` file must never be committed to version control. The `.env.example` file in the repository provides a template showing which variables are required.

### Why ddl-auto is set to validate

The `spring.jpa.hibernate.ddl-auto` property in `application.yml` is set to `validate`. This means that when the application starts, Hibernate checks that the database schema matches the entity definitions. If there is a mismatch, the application will fail to start.

This is the correct setting for a collaborative team environment. Settings such as `create-drop` or `update` allow Hibernate to modify the schema automatically, which is convenient during solo development but dangerous on a shared database. A developer on one machine could unintentionally alter the schema for the entire team.

### What this means for the team

Flyway is now the agreed migration tool for the project. It is the single source of truth for every schema change. Hibernate is no longer responsible for altering the schema; it only validates that the database matches the entity model. This means that whenever a JPA entity changes, the corresponding SQL migration must be added in the same pull request so that the database stays consistent across local development, integration tests, and the hosted database.

### Flyway migration rules

- Flyway is the single source of truth for all schema changes. The `spring.jpa.hibernate.ddl-auto` setting is `validate`, so Hibernate checks the schema but never modifies it.
- All migration SQL files live in `src/main/resources/db/migration/` and follow the naming convention `V<number>__<description>.sql`. Example: `V4__add_index_to_creator_email.sql`.
- Version numbers must be strictly increasing integers. If two developers both create a migration with the same version, the one who merges second must renumber their migration after rebasing.
- A migration file must never be edited after it has been applied. Flyway stores a checksum for each applied migration, and any change to an old file will cause the application to fail startup. If a mistake is found, the fix must be recorded in a new migration.
- Every schema change must be committed in the same pull request as the entity change that requires it. The migration file is the SQL itself, such as `CREATE TABLE`, `ALTER TABLE`, or `CREATE INDEX`; JPA is not the mechanism for writing the schema.
- `spring.jpa.hibernate.ddl-auto=update`, `create`, or `create-drop` must never be used against a shared or production database. Only `validate` is permitted outside of the H2 test profile.
- Flyway is disabled in the integration-test profile (`application-integration.yml`) because those tests run against H2 with `ddl-auto: create-drop`.
- The baseline version is set to 1. This means Flyway treats the existing schema as already applied and will only run migrations from V2 onward against the current database. On a fresh empty database, such as the Neon hosted database, Flyway will run V1 and all later migrations automatically.
- The `flyway_schema_history` table in PostgreSQL records which migrations have been applied. It should not be edited or cleared manually.

---

## 8. Running the Application

This project uses the Maven Wrapper, which means you do not need Maven installed globally. All Maven commands are run through `.\mvnw.cmd` in PowerShell instead of `mvn`.

| Instead of | Use |
|---|---|
| `mvn spring-boot:run` | `.\mvnw.cmd spring-boot:run` |
| `mvn clean install` | `.\mvnw.cmd clean install` |
| `mvn test` | `.\mvnw.cmd test` |
| `mvn dependency:resolve` | `.\mvnw.cmd dependency:resolve` |

Before running the application, ensure that your `.env` file exists at the project root with the required variables (see `.env.example` for the template), and that the PostgreSQL database is running via Docker Compose (`docker compose up -d`).

---

## 9. Security

Spring Security is included in the project and will be configured to enforce JWT-based authentication. All configuration for this will live in the `config/` package.

The intent is that protected endpoints under `/api/v1/` will require a valid JWT to be present in the request. The JWT will be validated on each request by a filter that sits in the Spring Security filter chain. Unauthenticated requests to protected resources will be rejected.

The specific endpoints that will be protected, the token issuance flow, and the roles or authorities model are all tentative and to be confirmed during implementation.

The `/actuator/health` endpoint is not a business endpoint. It exists to confirm that the application is running correctly and returns `{"status":"UP"}` when the application and its dependencies are healthy. This endpoint may be left unauthenticated for operational convenience, but that decision is to be confirmed.

---

## 10. Testing

The test code lives under `src/test/java/com/vibematch/` and is organised into two directories mirroring the main source structure.

### Unit tests (service/)

Unit tests for service classes live in `src/test/java/com/vibematch/service/`. These tests use `@ExtendWith(MockitoExtension.class)` to run with Mockito, which means the Spring application context is not loaded. Dependencies of the service under test are provided as mocks. This makes unit tests fast and focused. Each test exercises a specific piece of business logic in isolation, without hitting the database or making real HTTP calls.

The minimum required test coverage across service classes is 70%. This threshold applies to the service layer specifically because that is where the business logic, including the Vibe Match scoring algorithm, lives.

### Integration tests (integration/)

Integration tests live in `src/test/java/com/vibematch/integration/`. These tests use `@SpringBootTest`, which loads the full Spring application context. Integration tests verify that components wire together correctly and that the application behaves as expected end to end. These tests are slower than unit tests and are intended to catch issues that only appear when the full context is running.

### Repository tests

Repository tests use `@DataJpaTest`, which loads only the JPA slice of the application context. These tests run against an in-memory H2 database, which is included in the `pom.xml` at test scope only. This means H2 is never present in the production build. Repository tests verify that queries behave correctly and that entity mappings are valid, without requiring a running PostgreSQL instance.

---

## 11. Tentative First Areas of Work

The following describes, at a conceptual level, the areas the team will need to address first. None of this has been implemented yet. Class names, method signatures, and endpoint paths will be determined during implementation.

### Database schema and migration setup (tentative)

Before any entity can be persisted, the PostgreSQL schema must be defined and a migration approach agreed upon. The first task will be to define the tables for the core domain concepts: campaigns, campaign emotional profiles, creators, creator emotional profiles, and Vibe Match results. These tables must be created in the local Docker-based PostgreSQL instance and must match the JPA entity definitions that the team writes.

### Core JPA entities (tentative)

Once the schema is in place, the corresponding JPA entity classes need to be written in the `model/` package. Lombok annotations must be applied correctly, using `@Getter` and `@Setter` separately rather than `@Data`.

### Campaign management (tentative)

The first end-to-end feature will likely be campaign creation and retrieval. This involves writing a DTO for the campaign request and response, a service method to validate and persist campaign data, a repository interface for campaign access, and a controller to expose the relevant endpoints under `/api/v1/`.

### Creator emotional profile pipeline (tentative)

The pipeline for building creator emotional profiles is the most complex area of the application. It involves calling FastAPI with content references, receiving emotional metadata, and consolidating that data into a persistent creator profile. This will require coordination between the service layer, the repository layer, and the outbound HTTP client used to call FastAPI.

### Vibe Match scoring (tentative)

Once campaigns and creator emotional profiles exist, the scoring algorithm can be implemented in the service layer. This will compute a score for each creator-campaign pairing and store the result. The integration with Elasticsearch for fast retrieval of ranked results will follow once the core scoring logic is validated.

### Security configuration (tentative)

JWT authentication needs to be configured in the `config/` package. This includes defining which endpoints require authentication, writing the JWT validation filter, and wiring it into the Spring Security filter chain.
