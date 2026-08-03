# Java 25 setup for local development

Follow these steps before running the project locally.

## 1. Install Java 25
- Install JDK 25 on your machine.
- Recommended source: Adoptium / Temurin.

## 2. Point VS Code to Java 25
- Open the Command Palette in VS Code.
- Run: `Java: Configure Java Runtime`.
- Select or add JDK 25 as the active runtime.

## 3. Refresh your terminal
- Close and reopen any terminal windows.
- If needed, reload VS Code so `JAVA_HOME` and `PATH` are updated.

## 4. Verify
Run:

```powershell
java -version
./mvnw -version
```

You should see Java 25 in the output.

## 5. Run the app
From the repo root:

```powershell
./mvnw test
```
