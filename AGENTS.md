# wwwcli — AGENTS.md

## Structure

- `src/main/java/com/example/wwwcli/wwwcli.java` — single-file CLI app (`wwwcli` class), standard Maven layout
- `src/test/java/com/example/wwwcli/` — JUnit 5 tests
- `pom.xml` — Java 11, JUnit 5.9.2, Surefire 3.0.0-M7, exec-maven-plugin
- `.venv/` is an unrelated Python venv (gitignored)

## Build & run

```sh
mvn compile                        # compile
mvn test                           # run tests
mvn exec:java                      # run with default URL (https://www.google.com)
mvn exec:java -Dexec.args="<URL>"  # run with custom URL
mvn package && java -jar target/wwwcli-1.0-SNAPSHOT.jar <URL>
```

## Quirks

- No `.gitignore` at project root (only `.venv/.gitignore` exists).
- No CI, linters, or formatters — single-commit prototype.
