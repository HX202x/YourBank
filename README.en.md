# YourBank · Online banking with simulated transfers

[Deutsch](README.md)

[![YourBank CI/CD](https://github.com/HX202x/yourbank/actions/workflows/ci.yml/badge.svg?branch=main&event=push)](https://github.com/HX202x/yourbank/actions/workflows/ci.yml)

YourBank is a full-stack retail banking portfolio project with a German-language interface. It covers current and savings accounts, transaction history, CSV export, and simulated SEPA transfers confirmed within online banking. The demo uses fictional accounts and transactions.

## Live demo on Render

| Entry point | Username | Password setting in Render |
| --- | --- | --- |
| [Online banking](https://yourbank-demo.onrender.com/) | `mara.klein` | `BANK_PASSWORD` |

Choose **Demokonto erstellen** (create demo account) on the login page. Use at least 12 characters with uppercase and lowercase letters, a digit, and a special character. After signing in, choose a simulated bank card. Both accounts start at €0.00. To try a transfer with fictional funds, ask the owner for the password of the existing `mara.klein` demo account. The free web service may take a moment to wake up after inactivity.

### Try a transfer

1. Sign in with the `mara.klein` demo account. Switch between **Girokonto** (current account) and **Tagesgeld** (savings), filter transactions, or export them as CSV.
2. Select **Überweisung starten** and enter **Lina Becker**, the example IBAN `DE89 3704 0044 0532 0130 00`, an amount of `12,50` EUR, and a reference such as `Rechnung 42`.
3. Select **Auftrag prüfen** to check the payee. Try **Lina Beker** to see how the demo handles a close match.
4. Select **Überweisung bestätigen** (confirm transfer) to post the booking in online banking.
5. Check **Aufträge** (orders) for the status and **Konten** (accounts) for the booking and updated balance.

## Run locally

Start Docker Desktop with Linux containers, then run this command from the directory containing [compose.yaml](compose.yaml).

```sh
docker compose up -d --build
```

On Windows, [Start-YourBank-Fullstack.cmd](Start-YourBank-Fullstack.cmd) also starts the stack. The first run downloads the Docker images and Maven and npm dependencies.

| Entry point | Username | Local password setting |
| --- | --- | --- |
| [Online banking](http://127.0.0.1:8090/) | `mara.klein` | `BANK_PASSWORD` |

See [compose.yaml](compose.yaml) for local defaults. You can override them using the corresponding environment variables.

## How a payment works

1. React retrieves a CSRF token from `GET /api/session` and submits the login to `POST /api/login`. Spring Security authenticates the customer, and Spring Session stores session state in Redis.
2. React parses the amount into cents. The Spring Boot API validates the IBAN and checks the payee against a fictional directory.
3. On confirmation, PostgreSQL locks the affected accounts. The service checks the balance and daily limit, then writes the order, balances, bookings, and outbox entry in one transaction. Repeating a submission with the same request key cannot book the order twice.
4. In Docker Compose, a background publisher sends `yourbank.payment.booked.v1` to Kafka and marks the outbox entry as published after acknowledgment. The event ID supports deduplication if publication is retried.

| Component | Source |
| --- | --- |
| React and Vite frontend | [main.jsx](frontend/src/main.jsx) |
| Java 21 and Spring Boot API | [BankApi.java](src/main/java/de/yourbank/BankApi.java) |
| Transactional payment logic | [PaymentService.java](src/main/java/de/yourbank/PaymentService.java) |
| Spring Security and Redis sessions | [SecurityConfig.java](src/main/java/de/yourbank/SecurityConfig.java), [application.yml](src/main/resources/application.yml) |
| PostgreSQL persistence and Flyway migration | [BankRepositories.java](src/main/java/de/yourbank/BankRepositories.java), [initial SQL migration](src/main/resources/db/migration/V1__banking.sql) |
| Kafka outbox | [OutboxPublisher.java](src/main/java/de/yourbank/OutboxPublisher.java) |

## Tests and CI/CD

- Run `mvn -B verify` with JDK 21, Maven, and Docker. JUnit and Mockito cover payment rules, and Testcontainers runs the integration tests with PostgreSQL and Redis.
- Run `npm install` and `npm run build` from `frontend/` using Node 22.
- Run `python smoke.py` from the repository root with the Compose stack running. It creates a demo booking and checks registration, login, account isolation, booking, and CSV export over HTTP.
- [GitHub Actions](.github/workflows/ci.yml) runs the backend checks, builds the frontend, and verifies the Kafka event in the Compose stack. Successful builds on `main` publish frontend and backend images to GitHub Container Registry with the full commit hash as the tag. See [compose.release.yaml](compose.release.yaml) for running those images.

## Deploy your own Render demo

In Render, select **New → Blueprint** and choose the repository. The [Blueprint](render.yaml) creates a web service, PostgreSQL database, and Redis-compatible Key Value instance in Frankfurt. Spring Boot serves both the React frontend and API on the same HTTPS origin. Render generates the password for the existing demo login. The Render profile records outbox entries in PostgreSQL, and Docker Compose runs the Kafka publisher.
