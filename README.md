# Virtual Scroll Access System (VSAS)

A Java-based command-line document management application that enables users to upload, manage, discover, preview and download digital scrolls through a role-based access system. Developed as a collaborative software engineering project for SOFT2412 at the University of Sydney, with an emphasis on modular application design, relational data management, automated testing and Agile development practices.

## Key Features

- **Account Management:** User registration, authentication, profile updates and password changes, with username uniqueness and input validation.
- **Role-Based Access Control:** Separate functionality for guests, registered users and administrators. Administrators can list, create and delete user accounts, subject to database integrity constraints.
- **Scroll Management:** Upload, edit and remove owned scrolls using unique active identifiers and names. Soft deletion preserves historical database records.
- **Search and Discovery:** Browse active scrolls and filter by uploader ID, scroll ID, name or upload date. Preview UTF-8 text directly in the terminal, with previews limited to 2,000 characters.
- **Favourites and Downloads:** Registered users can add or remove favourites and download scrolls to local files or directories. Successful downloads are recorded in the database.
- **Security and Data Integrity:** Salted PBKDF2-HMAC-SHA256 password hashing (600,000 iterations), password complexity validation, prepared SQL statements, foreign-key constraints and ownership checks.
- **Automated Testing and CI:** JUnit 5 tests, JaCoCo coverage reporting, Gradle build automation and Jenkins integration for compiling, running tests and publishing reports.

## Technology Stack

| Technology | Purpose |
| --- | --- |
| Java 21 | Application logic and object-oriented design |
| SQLite / Xerial JDBC | Persistent relational storage |
| JLine | Interactive terminal input and password masking when a console is available |
| Gradle | Dependency management, builds and task automation |
| JUnit Jupiter | Automated testing |
| JaCoCo | Code coverage measurement and verification |
| Jenkins | Continuous integration and report publishing |
| Git | Version control and collaborative development |

## System Architecture

The application separates terminal interaction, business logic, domain models, database access and security utilities.

```text
Terminal interface (App / Register)
                 |
                 v
Service layer (Account / Scroll / Favourite / Download)
                 |
                 v
DatabaseManager (JDBC) -----> SQLite database
                 |
          Local file storage (used by scroll/download services)
```

- **Presentation:** Menu-driven workflows for registration, login, browsing and administration.
- **Service layer:** Account operations, authorization, scroll lifecycle management, favourites and downloads.
- **Domain models:** User, Role and Scroll represent application data.
- **Persistence:** SQLite stores account information, scroll metadata, favourites and download history; uploaded file contents are stored on the local filesystem.
- **Security utilities:** Password hashing, verification, validation and terminal input handling.

## Project Structure

```text
.
├── app/
│   ├── build.gradle
│   └── src/
│       ├── main/
│       │   ├── java/org/example/
│       │   │   ├── App.java
│       │   │   ├── Register.java
│       │   │   ├── database/      # Database initialization and connections
│       │   │   ├── model/         # User, Role and Scroll
│       │   │   ├── service/       # Application business logic
│       │   │   └── util/          # Password and terminal utilities
│       │   └── resources/db/schema.sql
│       └── test/java/org/example/ # Application and service tests
├── gradle/                       # Gradle wrapper and version catalog
├── test-scrolls/                  # Sample scroll files
├── Jenkinsfile
├── gradlew
├── gradlew.bat
└── settings.gradle
```

## Getting Started

### Prerequisites

- JDK 21
- A terminal (PowerShell, Command Prompt, Bash or equivalent)
- Internet access on the first build to retrieve Gradle and dependencies

The Gradle wrapper is included, so a separate Gradle installation is not required.

### Run the Application

From the repository root:

**Windows (PowerShell)**

```powershell
.\gradlew.bat :app:run
```

**macOS / Linux**

```bash
./gradlew :app:run
```

If necessary, grant the wrapper execution permission with `chmod +x gradlew` on macOS/Linux.

On startup, select Register, Login or Browse as guest. Register a user account to access upload, favourites and download functionality. No administrator account is automatically seeded; administrator-only workflows require an existing administrator account. Sample files are available in `test-scrolls/` (use their absolute paths when uploading, or paths relative to the application's working directory).

## User Roles

| Functionality | Guest | Registered user | Admin |
| --- | :---: | :---: | :---: |
| Browse, search and preview | Yes | Yes | Yes |
| Update own profile and password | No | Yes | Yes |
| Upload, edit and remove own scrolls | No | Yes | Yes |
| Manage favourites and download | No | Yes | Yes |
| List, create and delete users | No | No | Yes |

## Database Setup and Design

VSAS uses SQLite through the Xerial JDBC driver with Java 21. Startup creates `data/vsas.db` relative to the process working directory and initializes missing tables from the bundled `/db/schema.sql`. Gradle's run task uses the app directory, so its database is `app/data/vsas.db`. Existing records are preserved; no accounts are seeded.

| Table | Purpose |
| --- | --- |
| `users` | Account details, password hashes and roles |
| `scrolls` | Scroll identifiers, names, file paths, uploader references and deletion status |
| `downloads` | Registered users' successful download events |
| `favourites` | Many-to-many association between users and scrolls |

`DatabaseManager(Path)` accepts a configurable database file path. Each connection enforces foreign keys and uses a five-second busy timeout. Initialization executes the schema in a transaction. Its simple semicolon splitter supports the bundled schema; SQL literals or comments containing semicolons and trigger bodies would require a different parser.

The users table uses an immutable internal ID for relationships and a unique, changeable username for login and the public user ID. Partial unique indexes enforce uniqueness for active scroll keys and case-insensitive names. Foreign keys restrict deletion of referenced records, preserving scroll and download history. Users with dependent records may not be deletable without explicit handling of those dependencies.

SQLite database, journal, WAL, shared-memory files and runtime `data/` directories are gitignored.

## Testing and Build Automation

The test suite covers application menus, registration, database initialization, account operations, scroll management, downloads, favourites and password utilities. Database tests use temporary directories rather than the runtime database.

```bash
# Run all tests
./gradlew clean test

# Run isolated database tests
./gradlew :app:test --tests org.example.database.DatabaseManagerTest

# Build and run verification checks
./gradlew build

# Generate coverage reports
./gradlew :app:jacocoTestReport

# Verify the configured coverage threshold
./gradlew :app:jacocoTestCoverageVerification
```

On Windows, replace `./gradlew` with `.\gradlew.bat`.

The Gradle configuration enforces a minimum **76% line coverage** threshold during the `check` lifecycle. HTML coverage reports are generated at `app/build/reports/jacoco/test/html/index.html` and JUnit results are stored under `app/build/test-results/test/`.

## Continuous Integration

The Jenkins pipeline defines two stages:

1. **Build:** Compiles application classes using Gradle.
2. **Test and Coverage:** Runs automated tests and generates JaCoCo reports.

Jenkins publishes JUnit results and JaCoCo coverage results and archives coverage reports as downloadable build artifacts. The Gradle coverage verification task is configured separately from the current Jenkins stages.

## Development Focus

This project applies object-oriented programming, separation of concerns, relational database design, access control, automated testing, continuous integration and collaborative Agile software development to a functional document management system.

Developed as a team project for **SOFT2412 — Agile Software Development Practices**, University of Sydney.
