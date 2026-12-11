# CareManagement

_A concise description of what this Spring Boot microservice does._

## Getting Started

### Prerequisites

- **Java 25 or higher**
- **Maven**
- **MariaDB**(if applicable)
- **Git**
- **[Dependent Microservices](#dependencies)** (if applicable)

### Installation

1. **Clone the repository:**

   ```bash
   git clone https://github.com/Sundsvallskommun/YOUR-PROJECT-ID.git
   cd YOUR-PROJECT-ID
   ```
2. **Configure the application:**

   Before running the application, you need to set up configuration settings.
   See [Configuration](#Configuration)

   **Note:** Ensure all required configurations are set; otherwise, the application may fail to start.

3. **Ensure dependent services are running:**

   If this microservice depends on other services, make sure they are up and accessible.
   See [Dependencies](#dependencies) for more details.

4. **Build and run the application:**

   ```bash
   mvn spring-boot:run
   ```

## Dependencies

This microservice depends on the following services:

- **Service Name**
  - **Purpose:** Brief description of what the dependent service does.
  - **Repository:** [Link to the repository](https://github.com/Sundsvallskommun/service_name)
  - **Setup Instructions:** Refer to its documentation for installation and configuration steps.

Ensure that these services are running and properly configured before starting this microservice.

## API Documentation

Access the API documentation via Swagger UI:

- **Swagger UI:** [http://localhost:8080/api-docs](http://localhost:8080/api-docs)

Alternatively, refer to the `openapi.yml` file located in the project's root directory for the OpenAPI specification.

## Usage

### API Endpoints

Refer to the [API Documentation](#api-documentation) for detailed information on available endpoints.

### Example Request

```bash
curl -X GET http://localhost:8080/api/resource
```

## Configuration

`src/main/resources/application.yml` holds the configuration. Each property that is not obvious from its name has a
comment there saying what it does. The application does not start until the variables below are set.

### Required environment variables

|                                      Variable                                       |             Used for             |
|-------------------------------------------------------------------------------------|----------------------------------|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | The MariaDB database             |
| `INTEGRATION_<NAME>_URL`                                                            | The base URL of each integration |
| `INTEGRATION_<NAME>_CLIENT_ID`, `INTEGRATION_<NAME>_CLIENT_SECRET`                  | OAuth2 client credentials        |
| `INTEGRATION_<NAME>_TOKEN_URI`                                                      | The token endpoint               |

`<NAME>` is `PW_DRAKEL`, `LIFECARE_INTEGRATOR`, `FINANCIAL_AID`, `CITIZEN`, `MESSAGING` and `TEMPLATING`. Operaton
has none of these in `application.yml`. Its URL and credentials have to come from the environment through Spring's
relaxed binding (`INTEGRATION_OPERATON_URL` and the `operaton` registration under `SPRING_SECURITY_OAUTH2_CLIENT_*`).

### Optional environment variables

|                          Variable                          |                   Default                   |                           Used for                            |
|------------------------------------------------------------|---------------------------------------------|---------------------------------------------------------------|
| `INTEGRATION_LIFECARE_PROFESSIONALWEB_TEST_DECISION_MAKER` | unset                                       | Test environments: the decision maker on every decision       |
| `LIFECARE_ACTUALISATION_TYPE`                              | `Ek Återansökan Digital Ekonomiskt bistånd` | Actualisation type for a renewal or supplementary application |
| `LIFECARE_ACTUALISATION_NEW_APPLICATION_TYPE`              | `EK Nyansökan Digital Ekonomiskt bistånd`   | Actualisation type for a new application                      |
| `LIFECARE_ACTUALISATION_FROM_WHO`                          | `Den enskilde`                              | Who the actualisation came from                               |
| `LIFECARE_ACTUALISATION_REASON`                            | `Ekonomiskt bistånd`                        | Actualisation reason                                          |
| `LIFECARE_ACTUALISATION_ORGANISATION`                      | `Ekonomiskt bistånd`                        | Owning organisation                                           |
| `ARCHIVE_MESSAGE_LIFECARE_DOCUMENT_TYPE`                   | `1`                                         | Lifecare document type of the archived conversation           |
| `ARCHIVE_MESSAGE_LIFECARE_SENDER_TYPE`                     | `1`                                         | Lifecare sender type of the archived conversation             |
| `FINANCIAL_ASSISTANCE_LIFECARE_DECISION_SERVICE_IDS`       | `2`                                         | Lifecare service ids of financial assistance decisions        |
| `FINANCIAL_ASSISTANCE_LIFECARE_RECORD_AREAS`               | `EK`                                        | Lifecare areas whose journal notes and documents are shown    |
| `FINANCIAL_ASSISTANCE_RECOVERY_CLAIM_LOOKBACK_MONTHS`      | `36`                                        | How far back recovery claims are looked for                   |
| `FINANCIAL_ASSISTANCE_REQUIRE_OPEN_CASE`                   | `false`                                     | Eligibility counts only an open Lifecare case                 |
| `FINANCIAL_ASSISTANCE_RECENTLY_CLOSED_ENABLED`             | `false`                                     | Eligibility's recently-closed guard                           |
| `FINANCIAL_ASSISTANCE_RETURN_ALL_TYPES`                    | `false`                                     | Test only: offer all three application types, skip routing    |
| `FINANCIAL_ASSISTANCE_PROCESS_START_RETRY_ENABLED`         | `true`                                      | The retry of process starts the intake missed                 |
| `FINANCIAL_ASSISTANCE_PROCESS_START_RETRY_MIN_AGE`         | `PT10M`                                     | Youngest errand the retry takes                               |
| `FINANCIAL_ASSISTANCE_PROCESS_START_RETRY_MAX_AGE`         | `P7D`                                       | Oldest errand the retry takes                                 |
| `SCHEDULER_PROCESS_START_RETRY_CRON`                       | `0 */5 * * * *`                             | Schedule of the retry, `-` turns it off                       |

`FINANCIAL_ASSISTANCE_RETURN_ALL_TYPES=true` also skips the protected identity check. Never set it outside a test
environment.

### Database initialization

Flyway runs the migrations in `src/main/resources/db/migration/`, but it is off by default. Turn it on to create the
schema at startup:

```yaml
spring:
  flyway:
    enabled: true
```

## Contributing

Contributions are welcome! Please
see [CONTRIBUTING.md](https://github.com/Sundsvallskommun/.github/blob/main/.github/CONTRIBUTING.md) for guidelines.

## License

This project is licensed under the [MIT License](LICENSE).

## Code status

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-caremanagement&metric=alert_status)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-caremanagement)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-caremanagement&metric=reliability_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-caremanagement)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-caremanagement&metric=security_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-caremanagement)
[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-caremanagement&metric=sqale_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-caremanagement)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-caremanagement&metric=vulnerabilities)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-caremanagement)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-caremanagement&metric=bugs)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-caremanagement)

---

© 2024 Sundsvalls kommun
