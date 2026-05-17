# vibe-match-engine
An advanced AI-driven engine designed to optimise partnerships by measuring qualitative emotional resonance and brand-partner alignment, ensuring authentic and high-performing relationships.

## Team Setup Guide

Follow these steps after cloning the repository to get your local environment running.

### 1. Prerequisites

Verify the following tools are installed by running each command in your terminal. Each should return a version number.

```bash
java -version   # requires Java 21+
mvn -version
git -version
docker -version
```

If any are missing, install from:

- **JDK 21:** https://adoptium.net
- **Maven:** https://maven.apache.org
- **Docker Desktop:** https://docker.com

### 2. Clone the Repository

HTTPS:

```bash
git clone https://github.com/Karabo-Motsileng/vibe-match-engine.git
```

SSH:

I do not have public SSH keys guys, let me know if you need one.

### 3. Configure Git Identity (repo-level only)

Run these commands inside the project folder. Do not use `--global`.

```bash
git config user.name "Your Full Name"
git config user.email "yourname@example.com"
```

### 4. Set Up Environment Variables

Copy the example file and fill in your local values:

```bash
cp .env.example .env
```

> **Important:** never commit the `.env` file. It is already listed in `.gitignore`.

### 5. Start the Database

Use Docker Compose to spin up PostgreSQL locally:

```bash
docker compose up -d
```

To stop the container:

```bash
docker compose down
```

To stop and wipe all data:

```bash
docker compose down -v
```

#### Inspecting the Database

To open a `psql` shell inside the running container:

```bash
docker exec -it vibe-match-engine-db-1 psql -U postgres -d vibematch
```

Once inside, use these commands:

| Command | Description |
|---|---|
| `\dt` | List all tables |
| `\d table_name` | Show a table's structure |
| `\q` | Quit |

### 6. Run the Application

Use the Maven wrapper:

```bash
./mvnw spring-boot:run
```

On Windows:

```cmd
mvnw.cmd spring-boot:run
```

### 7. Verify It Works

Visit the health endpoint in a browser or run:

```bash
curl http://localhost:8080/actuator/health
```

Expected response: `{"status":"UP"}`

If this does not appear, check that the Docker container is running and that your `.env` values are correct.

### 8. Branching

Never push directly to `main`. Always branch off `develop`:

```bash
git checkout develop
git pull origin develop
git checkout -b feature/your-feature-name
```

Open a Pull Request into `develop` when done. At least one team member must approve before merging.

### 9. Commit Message Format

Follow Conventional Commits and always include the Azure Boards task ID:

```
feat: add campaign controller AB#<TaskID>
fix: null check in VibeMatchService AB#<TaskID>
chore: update dependencies AB#<TaskID>
```

### 10. Mapping Commits to Azure Boards Tasks

Every commit must reference its Azure Boards task ID so that the commit appears automatically on the board. Use `AB#` followed by the task ID in every commit message:

```bash
git commit -m "feat: add campaign controller AB#<TaskID>"
```

To also close the task when you commit, use a keyword before the ID:

```bash
git commit -m "feat: add campaign controller fixes AB#<TaskID>"
git commit -m "feat: add campaign controller resolves AB#<TaskID>"
```

To link without closing the task:

```bash
git commit -m "feat: add campaign controller mentions AB#<TaskID>"
```

After pushing, verify the link worked by opening the task on Azure Boards and checking that the commit appears in the Development section on the right side of the task.

Multiple task IDs can be referenced in one commit by including them all in the message:

```bash
git commit -m "feat: add campaign controller AB#86 AB#87"
```

Never commit without a task ID. If no task exists for the work being done, create one on the board first.

### 11. Running Tests

Run the full test suite with:

```bash
./mvnw test
```

Maintain a minimum of 70% test coverage across service classes.
