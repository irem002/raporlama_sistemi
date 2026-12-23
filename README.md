# Weekly Activity & Reporting System (`raporlama_sistemi`)

A full-stack enterprise web application for tracking weekly engineering activities, managing multi-role approval workflows, and generating formatted Microsoft Word (`.docx`) reports automatically.

## Key Features

- **Role-Based Access Control & JWT Security:** Stateless authentication and authorization using Spring Security and JWT (`JwtTokenProvider`, `JwtAuthenticationFilter`) with dedicated interfaces for **Engineer** and **Chief** roles.
- **Weekly Activity & Approval Workflow:** Engineers log and submit weekly project activities; Chiefs review, approve, or reject submissions with rejection notes and browse historical archives.
- **Automated Word (`.docx`) Report Generation:** Uses **Apache POI** (`WordReportGenerator`) to dynamically compile structured weekly activity reports into downloadable Word documents.
- **Dynamic Scheduling & Email Notifications:** Configurable report submission deadlines (`SystemSetting`) backed by `DynamicSchedulerConfig`, `ReportScheduler`, and `EmailService`.
- **Dynamic Filtering & Audit Trail:** Supports flexible query filtering via Spring Data JPA `Specification` (`ReportSpecification`, `WeeklyActivitySpecification`) and tracks key system actions with `AuditLogService`.

## Tech Stack

- **Backend:** Java, Spring Boot 4, Spring Security (JWT), Spring Data JPA, Spring Mail
- **Database:** PostgreSQL
- **Document Generation:** Apache POI (`poi-ooxml`)
- **Frontend:** HTML5, CSS3, Vanilla JavaScript
- **Build Tool:** Maven (`mvnw`)

## Project Structure

```text
src/main/java/com/example/demo/
├── config/          # SecurityConfig, DynamicSchedulerConfig, DataInitializer
├── controller/      # REST controllers (Auth, Project, Report, Task, WeeklyActivity, SystemSetting)
├── dto/             # Request/response DTOs
├── entity/          # JPA entities (User, Role, Project, WeeklyActivity, Report, AuditLog, SystemSetting)
├── repository/      # Spring Data JPA repositories
├── security/        # JWT provider, authentication filter, custom UserDetailsService
├── service/         # Business logic, WordReportGenerator, EmailService, ReportScheduler, AuditLogService
└── specification/   # JPA Specifications for dynamic filtering

src/main/resources/static/
├── login.html
├── index.html
├── chief.html
├── chief-archive.html
├── engineer-archive.html
├── css/style.css
└── js/app.js
```

## Getting Started

### Prerequisites

- Java 21+ (or the JDK version configured in `pom.xml`)
- PostgreSQL running locally with a database named `raporlama_db`

### Configuration

Set the following environment variables (or update `src/main/resources/application.properties` for local development):

```bash
export DB_URL=jdbc:postgresql://localhost:5432/raporlama_db
export DB_USERNAME=postgres
export DB_PASSWORD=your_password
export MAIL_USERNAME=your-email@example.com
export MAIL_PASSWORD=your-app-password
```

### Run Locally

```bash
./mvnw spring-boot:run
```

On Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

The application starts at `http://localhost:8080`. On first startup, `DataInitializer` seeds sample projects, default deadline settings, and demo accounts for testing the Engineer and Chief workflows.
