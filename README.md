# Conversation Hub

Conversation Hub is a Spring Boot web application for discovering service providers and institutions, viewing availability, and managing appointment requests through a structured approval workflow.

The system supports public service discovery, seeker self-registration, provider/institution administration, role-based access control, in-app notifications, reporting, and English/Swahili language support.

## Overview

Conversation Hub connects three main groups:

- **Seekers**: browse services/providers, register, request appointments (for themselves or someone else), track status, withdraw/cancel requests, and manage profile/contact preferences.
- **Providers / Institution staff**: manage availability and recurrence rules, review booking requests, approve/reject/reschedule/cancel bookings, and handle no-shows/completions.
- **Main Admin**: registers/approves institutions and providers, manages platform settings, reviews audit logs, and views platform reports.

The project includes:

- Server-rendered Thymeleaf pages for public browsing and dashboard workflows.
- JSON APIs under `/api/**` for public catalog, auth/identity, bookings, availability, notifications, admin, and reporting operations.
- MySQL-backed persistence with an idempotent SQL schema/migration script.
- H2-based test profile for automated tests.

## Core Features

### Public discovery (no login required)
- Browse service categories and services.
- Browse providers and institutions.
- View provider details and available slots.
- Search providers by service/category/mode/city.
- View privacy policy and terms pages.

### Account and identity
- Seeker self-registration.
- Login/logout with form-based authentication.
- Authenticated API access also supports HTTP Basic.
- Contact verification and password reset challenge flows (server-side token/code generation; no external SMS/email transport in release 1).
- Language preference (English / Swahili).

### Booking workflow
- Seekers can request bookings for available slots.
- Booking can be made for self or another attendee (attendee name + relationship captured).
- Booking statuses include pending, confirmed, rejected, withdrawn, cancelled, expired, completed, and no-show.
- Slot capacity is held at request submission (pessimistic locking) and released on reject/expire/withdraw/cancel.
- Approval checks slot validity/capacity.
- Pending bookings can expire automatically via scheduled job.
- Providers/staff can mark bookings completed or no-show.

### Availability management
- Providers create availability slots with capacity and service duration.
- Slot blocking/unblocking.
- Recurring slot rules (recurrence support).
- Lead-time and slot-time validation.

### Rescheduling and cancellation
- Reschedule request/decision flow.
- Seeker cancellation with provider cutoff rules.
- Staff cancellation with reason.
- Cancellation/no-show rules and temporary restriction window support.

### Institutions, providers, and RBAC
- Institution registration and status management.
- Independent and institutional provider registration/verification flows.
- One-institution staff membership, institution-defined roles, permission deactivation, and audited Primary Manager transfer.
- Staff temporary-password delivery and forced password change before using the workspace.
- Institution-level dashboard visibility and provider-scoped schedule/appointment operations.
- Provider-scope controls (all providers vs assigned providers).
- Main Admin has platform oversight/approval powers but not institution operational permissions.

### Notifications, audit, and reporting
- In-app notifications for booking and workflow transitions.
- Notification read/unread tracking.
- Audit logging for key actions.
- Audit retention cleanup job.
- Platform and institution reporting endpoints.
- CSV export endpoints for reports.

### Internationalization
- Message bundles: `messages.properties`, `messages_en.properties`, `messages_sw.properties`.
- Locale switch via `?lang=` and persistent user language preference.
- Localized labels/messages for UI and notifications.

## Technology Stack

- **Java:** 17
- **Framework:** Spring Boot 4.2.0
- **Web:** Spring MVC (`spring-boot-starter-webmvc`), Thymeleaf
- **Security:** Spring Security (form login + HTTP basic, role/permission checks)
- **Persistence:** Spring Data JPA / Hibernate
- **Database:** MySQL (runtime), H2 (tests)
- **Validation:** Jakarta Bean Validation
- **Build tool:** Maven (Maven Wrapper included)
- **Other:** Lombok, Spring Scheduling

## Project Structure

```text
conversationhub/
├── docs/
│   ├── BACKEND_DECISIONS.md        # Implementation decisions / SRS ambiguity resolutions
│   └── SRS_TRACEABILITY.md         # Requirement-to-code traceability matrix
├── src/
│   ├── main/
│   │   ├── java/com/example/conversationHub/
│   │   │   ├── config/             # Security, locale, bootstrap, scheduling, HTTPS filter
│   │   │   ├── domain/             # JPA entities and enums
│   │   │   ├── repository/         # Spring Data repositories
│   │   │   ├── security/           # Security-related helpers
│   │   │   ├── service/            # Business logic/services/jobs
│   │   │   └── web/
│   │   │       ├── controller/     # MVC + API controllers
│   │   │       ├── dto/            # Request/response DTOs
│   │   │       └── exception/      # Web/API exception handling
│   │   └── resources/
│   │       ├── templates/          # Thymeleaf templates (pages, auth, dashboard, admin)
│   │       ├── application.properties
│   │       ├── schema.sql          # Idempotent schema/migration script
│   │       ├── seed-data.sql       # Seed data
│   │       └── messages*.properties
│   └── test/
│       ├── java/com/example/conversationHub/  # Tests
│       └── resources/application-test.properties
├── pom.xml
├── mvnw / mvnw.cmd
└── Conversation_Hub_SRS.docx
```

## Main Application Modules

- `config/`
  - `SecurityConfig`: route access rules, form login, logout, HTTP basic, CSRF policy for `/api/**`.
  - `HttpsEnforcementFilter`: optional HTTP-to-HTTPS redirect (`app.security.require-https`).
  - `LocaleConfig` / `PersistentLocaleResolver` / `PersistentLocaleChangeInterceptor`: language resolution and persistence.
  - Bootstrap/config classes: admin/role/institution RBAC bootstrap, scheduling.
- `service/`
  - Booking and availability: `BookingService`, `AvailabilityService`, `SlotRecurrenceService`, `BookingExpiryJob`.
  - Identity/accounts: `IdentityService`, `AccountService`, `SeekerRegistrationService`, `CurrentUserService`.
  - Institution/provider management: `InstitutionService`, `ProviderManagementService`, `ProviderProfileService`, `StaffService`, `InstitutionRoleService`.
  - Catalog/reporting/audit: `PublicCatalogService`, `CatalogSeedService`, `ReportingService`, `AuditService`, `AuditRetentionService`.
- `web/controller/`
  - Public/UI pages: `PageController`
  - Public API: `PublicController`
  - Booking/availability APIs: `BookingController`, `AvailabilityController`, `RecurrenceController`, `RescheduleController`
  - User/profile APIs: `MeController`, `NotificationController`, `RegistrationController`
  - Admin/institution APIs: `AdminController`, `InstitutionController`, `UserAdminController`, `ProviderProfileController`, `CatalogAdminController`, `SettingsAdminController`, `ReportController`, `ServiceController`

## Web Pages (UI)

Key page routes (Thymeleaf):

- `/` - home
- `/services` - services catalog
- `/providers` - providers listing
- `/category/{category}/institutions` - institutions by category
- `/institutions/{institutionId}` - institution profile
- `/provider/{providerId}` - provider profile
- `/appointment/request/{providerId}` - appointment request page
- `/search` - provider search
- `/register`, `/login` - auth pages
- `/dashboard` - authenticated dashboard
- `/book/{providerId}` and dashboard booking actions - booking UI flow
- `/privacy-policy`, `/terms-of-service`

## API Endpoints (Summary)

### Public
- `GET /api/public/services`
- `GET /api/public/institutions`
- `GET /api/public/providers`
- `GET /api/public/providers/{providerId}`
- `GET /api/public/providers/{providerId}/slots`

### Auth / registration
- `/api/auth/**` (public; includes registration endpoints)
- `/register/seeker` (web form POST)

### Bookings (authenticated)
- `POST /api/bookings`
- `GET /api/bookings/mine`
- `GET /api/bookings/provider`
- `GET /api/bookings/institution`
- `GET /api/bookings/{bookingId}`
- `POST /api/bookings/{bookingId}/approve`
- `POST /api/bookings/{bookingId}/reject`
- `POST /api/bookings/{bookingId}/withdraw`
- `POST /api/bookings/{bookingId}/cancel`
- `POST /api/bookings/{bookingId}/cancel-by-staff`
- `POST /api/bookings/{bookingId}/complete`
- `POST /api/bookings/{bookingId}/no-show`

### Other API areas
- Availability and recurrence endpoints (`AvailabilityController`, `RecurrenceController`)
- Reschedule endpoints (`RescheduleController`)
- Profile/contact/language endpoints (`MeController`)
- Notifications (`NotificationController`)
- Provider profile/institution management (`ProviderProfileController`, `InstitutionController`, `Staff/role related services)
- Admin endpoints under `/api/admin/**` (Main Admin only)
- Reporting/export endpoints (`ReportController`)

> For exact request/response payloads, inspect DTOs under `src/main/java/com/example/conversationHub/web/dto` and controller mappings under `src/main/java/com/example/conversationHub/web/controller`.

## Configuration

Default configuration is in `src/main/resources/application.properties`.

### Key properties

```properties
spring.application.name=conversationHub
spring.datasource.url=${DATABASE_URL:jdbc:mysql://localhost:3306/conversation_hub}
spring.datasource.username=${DB_USERNAME:}
spring.datasource.password=${DB_PASSWORD:}
spring.jpa.hibernate.ddl-auto=validate

spring.messages.basename=messages
spring.messages.encoding=UTF-8

booking.expiry.scan-ms=60000

# Optional admin bootstrap: APP_ADMIN_BOOTSTRAP_ENABLED, APP_ADMIN_NAME,
# APP_ADMIN_PHONE, APP_ADMIN_EMAIL, APP_ADMIN_PASSWORD
```

### Important notes
- The app expects a MySQL database named `conversation_hub` by default.
- `spring.jpa.hibernate.ddl-auto=validate` means schema must match entities.
- `schema.sql` is an idempotent schema/migration script (creates missing tables/columns and adjusts definitions where needed).
- Apply the updated `schema.sql` to existing MySQL installations before deploying Admin lifecycle changes; it adds provider attribution/lifecycle metadata and provider decision reasons with legacy-safe defaults.
- For existing installations, apply `src/main/resources/db/migration/V1__institution_operations_security.sql` once after backing up the database. First run the duplicate-membership query at the top of that migration; resolve any results deliberately before the global unique index is added. The migration never deletes memberships.
- For existing installations, apply `src/main/resources/db/migration/V2__independent_provider_phase4.sql`, then `src/main/resources/db/migration/V3__promote_admin_user_to_main_admin.sql`. V3 promotes only `admin@conversationhub.local` when its current name, account type, and assigned role match the expected `Admin User`/`SEEKER` state; inspect its preflight and postflight query results when applying it. It does not change any other account.
- For existing installations, apply `src/main/resources/db/migration/V4__direct_institution_registration.sql` after V3. It adds active institution state, registering administrator attribution, and institution service categories without changing existing institution statuses or historical audit rows.
- For existing installations, apply `src/main/resources/db/migration/V5__institution_registration_location.sql` after V4. It adds nullable country and region fields for new institution registrations without altering historical institution records.
- For existing installations, apply `src/main/resources/db/migration/V6__activate_pending_institutions_and_providers.sql`, then `src/main/resources/db/migration/V7__disable_legacy_institutional_provider_accounts.sql`. V7 only sets legacy institutional-provider login accounts inactive; it preserves all user, provider, membership, booking, schedule and audit rows and their references. It is safe to reapply. Re-enabling these accounts is not supported by the application.
- Newly registered institution staff receive a system-generated temporary password only through the configured phone notification adapter. Their first authenticated request is restricted to changing that password. Staff registration returns no password; without a configured phone delivery provider, creation fails with HTTP 503.
- Production must activate the `prod` profile for HTTPS enforcement and Secure session cookies.
- See [docs/SECURITY_CONFIGURATION.md](docs/SECURITY_CONFIGURATION.md) for trusted proxy, admin bootstrap, identity notification provider, and rate-limit configuration.
- Do not commit real credentials. Use environment variables or a secrets manager for passwords/secrets.

## Prerequisites

- JDK 17+
- MySQL 8+ (or compatible MySQL server)
- Maven is **not required** globally (project includes Maven Wrapper)

## Getting Started (Local Development)

1. **Clone/open the project**
   ```bash
   cd conversationhub
   ```

2. **Create the MySQL database**
   ```sql
   CREATE DATABASE conversation_hub CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```

3. **Configure database credentials**
   - Update `src/main/resources/application.properties` for local development, or use environment-specific overrides.
   - Make sure the configured MySQL user has access to the `conversation_hub` database.

4. **Run the application**
   - Linux/macOS/WSL:
     ```bash
     ./mvnw spring-boot:run
     ```
   - Windows:
     ```bat
     mvnw.cmd spring-boot:run
     ```

5. **Open the app**
   - `http://localhost:8080/`

## Running Tests

The test suite uses an H2 in-memory test profile (`src/test/resources/application-test.properties`), so a local MySQL instance is not required for tests.

```bash
./mvnw test
```

(As noted in project docs, the original command used in this repository context is `./mvnw -o test` when dependencies are already cached.)

## Build

Create a runnable JAR:

```bash
./mvnw clean package
```

The packaged artifact will be generated under `target/`.

## Security and Access Control

- Public endpoints are limited to catalog/discovery/auth registration/login/static resources.
- `/api/admin/**` and `/dashboard/admin/**` require `MAIN_ADMIN`.
- Booking and institution operations are protected by role/membership/permission checks in services.
- CSRF is ignored for `/api/**` (API clients should use appropriate auth strategy).
- Passwords are hashed with BCrypt.
- HTTPS enforcement can be enabled with `app.security.require-https=true`.

## Data and Operational Notes

- Booking records are retained (no hard-delete workflow for bookings).
- Audit actions are recorded for key domain operations.
- Audit retention is configurable (`app.audit.retention-days`, default behavior documented in `docs/BACKEND_DECISIONS.md`).
- Pending booking expiry is handled by a scheduled job (`booking.expiry.scan-ms`).
- Deployment responsibilities include backups/restore drills, availability monitoring, TLS termination/certificates, and jurisdiction-specific data protection compliance.

## Documentation

- `docs/BACKEND_DECISIONS.md` - backend decisions and ambiguity resolutions.
- `docs/SRS_TRACEABILITY.md` - SRS-to-implementation traceability matrix.
- `Conversation_Hub_SRS.docx` - software requirements specification (source document).

## Development Notes

- Main application class: `com.example.conversationHub.ConversationHubApplication`
- Default locale/messages base: `messages`
- Supported localizations included: English (`en`) and Swahili (`sw`)
- Templates are under `src/main/resources/templates` (including dashboard/admin/auth/pages fragments)
