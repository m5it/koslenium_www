# www — HTTP CLI tool

## Structure

- `src/main/java/com/example/www/www.java` — single-file CLI app
- `src/test/java/com/example/www/wwwTest.java` — JUnit 5 tests
- `pom.xml` — Java 11+, JUnit 5.9.2, shade plugin

## Build & run

```sh
mvn package && java -jar target/www-1.0-SNAPSHOT.jar [options] [url]
mvn test
```

## Flags

| Flag | Description |
|---|---|
| `--ua <str>` | User-Agent header |
| `-c <path>` | Config file path (default: ./config.json) |
| `--cookies` / `--no-cookies` | Cookie toggle |
| `--cookie-file <path>` | Cookie store file |
| `--clear-cookies` | Clear cookies (with URL: clear then fetch) |
| `--links` | Extract anchor links from HTML |
| `--text` | Strip HTML, show readable text |
| `--source` | Show raw HTML (bypasses captcha check) |
| `-o <file>` | Save output to file |
| `-h` / `--help` | Show help |
|
| Cookie file format is compatible with wwwjs — cookies saved by `wwwjs --browser --cookie-file` can be reused with www. |
