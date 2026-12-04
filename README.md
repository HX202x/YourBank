# YourBank · Online-Banking mit simulierten Überweisungen

[English](README.en.md)

[![YourBank CI/CD](https://github.com/HX202x/yourbank/actions/workflows/ci.yml/badge.svg?branch=main&event=push)](https://github.com/HX202x/yourbank/actions/workflows/ci.yml)

**Live-Demo auf Render:** [Online-Banking](https://yourbank-demo.onrender.com/)

Ein deutschsprachiges Full-Stack-Portfolio für das Privatkundengeschäft. Das Projekt bildet Girokonto, Tagesgeld, SEPA-Demoaufträge mit Bestätigung im Online-Banking ab. Alle Buchungen verwenden fiktive Daten.

## Lokal starten

Docker Desktop mit Linux-Containern starten und im Verzeichnis mit `compose.yaml` ausführen.

```sh
docker compose up -d --build
```

Unter Windows startet auch `Start-YourBank-Fullstack.cmd` den Stack. Beim ersten Start lädt Docker die Basisimages und die Maven- und npm-Abhängigkeiten.

| Zugang | Adresse | Benutzer | Passwort-Variable |
| --- | --- | --- | --- |
| Online-Banking | [127.0.0.1:8090](http://127.0.0.1:8090/) | `mara.klein` | `BANK_PASSWORD` |
| Swagger UI | [127.0.0.1:8090/swagger-ui/index.html](http://127.0.0.1:8090/swagger-ui/index.html) | | |

Der lokale Standardwert für `BANK_PASSWORD` steht in `compose.yaml`. Eigene Werte lassen sich über dieselbe Umgebungsvariable setzen.

## Online-Demo auf Render

Der [Render Blueprint](render.yaml) startet die Demo mit einem Webdienst, PostgreSQL und Redis-kompatiblem Key Value in Frankfurt. Spring Boot liefert die React-Oberfläche und die API unter derselben HTTPS-Adresse aus. Nach erfolgreicher CI auf `main` kann Render automatisch neu bereitstellen.

Besucher wählen auf der Loginseite **Demokonto erstellen**, um ein eigenes Konto mit fiktivem Guthaben anzulegen. Für das bestehende Testkonto `mara.klein` stellt der Betreiber das Passwort auf Anfrage bereit. Es steht in Render unter **yourbank-demo → Environment → BANK_PASSWORD**.

Für eine eigene Bereitstellung im Render-Dashboard **New → Blueprint** wählen und das YourBank-Repository auswählen.

Die kostenlose Online-Demo speichert Buchungen in PostgreSQL. Die Outbox bleibt sichtbar im Datenmodell, während der Kafka-Publisher im Render-Profil deaktiviert ist. Die vollständige Kafka-Kette lässt sich mit Docker Compose und im GitHub-Actions-Lauf nachvollziehen. Der kostenlose Webdienst kann bei Inaktivität pausieren. Die kostenlose PostgreSQL-Instanz läuft nach 30 Tagen ab.

## Vorführung

1. Im Online-Banking anmelden. Zwischen Girokonto und Tagesgeld wechseln, Umsätze filtern und als CSV exportieren.
2. Eine neue SEPA-Demoüberweisung an **Lina Becker** mit der Beispiel-IBAN **DE89 3704 0044 0532 0130 00**, dem Betrag **12,50 EUR** und dem Verwendungszweck **Rechnung 42** erfassen.
3. „Auftrag prüfen“ wählen. Mit „Lina Beker“ lässt sich alternativ der Hinweis auf eine geringe Abweichung vorführen. Die Prüfung verwendet ein fiktives Namensverzeichnis.
4. Den geprüften Auftrag mit **Überweisung bestätigen** direkt im Online-Banking buchen.
5. Unter „Aufträge“ und „Konten“ den neuen Status und die Buchung prüfen. Eine Umbuchung zwischen Girokonto und Tagesgeld erscheint mit Gegenbuchungen in beiden Konten.

## Wie die Technologien zusammenspielen

Das Beispiel folgt einer Überweisung über 12,50 EUR. Nach der Prüfung bestätigt der Kunde den Auftrag im Online-Banking.

1. **Einloggen.** React lädt über `GET /api/session` den CSRF-Token und sendet die Anmeldedaten an `POST /api/login`. Spring Security prüft das BCrypt-geschützte Demo-Passwort. Spring Session speichert den Sitzungszustand in Redis. Der Browser erhält ein HttpOnly-Sitzungscookie.
2. **Überweisung erfassen.** React konvertiert `12,50` in 1.250 Cent. Die Spring-Boot-API prüft die IBAN und den Namen im fiktiven Empfängerverzeichnis. Beim Bestätigen sperrt der Dienst die Konten, prüft Saldo und Tageslimit und speichert Auftrag, Kontostand, Umsatz und Outbox-Eintrag in einer Datenbanktransaktion. Eine Wiederholung mit demselben Anforderungsschlüssel bucht den Auftrag kein zweites Mal. Ein Hintergrundjob sendet das Ereignis an Kafka (`yourbank.payment.booked.v1`). Er markiert den Outbox-Eintrag erst nach Bestätigung durch Kafka als veröffentlicht. Bei einem Wiederholungsversuch kann Kafka dasselbe Ereignis erneut erhalten. Seine Ereignis-ID ermöglicht die Deduplizierung.

### Einstiegspunkte im Code

| Technologie | Aufgabe in YourBank | Einstiegspunkt |
| --- | --- | --- |
| **React und Vite** | Konten, Umsatzsuche, Auftragsformular und Buchungsbestätigung. Die Browser-App ruft die HTTP-API mit `fetch` auf. | [main.jsx](frontend/src/main.jsx) |
| **Java 21 und Spring Boot** | HTTP-Endpunkte, IBAN- und Betragsprüfung und transaktionale Zahlungslogik. Geldbeträge werden als ganze Cent verarbeitet. | [BankApi.java](src/main/java/de/yourbank/BankApi.java), [PaymentService.java](src/main/java/de/yourbank/PaymentService.java) |
| **Spring Security und Redis** | Anmeldungen, CSRF-Schutz und Redis-gestützte HTTP-Sitzungen. | [SecurityConfig.java](src/main/java/de/yourbank/SecurityConfig.java), [application.yml](src/main/resources/application.yml) |
| **Spring Data JPA, PostgreSQL und Flyway** | Repositories lesen Aufträge und Umsätze. Zeilensperren schützen vor konkurrierenden Buchungen. Flyway legt das Schema und die Demodaten an. | [BankRepositories.java](src/main/java/de/yourbank/BankRepositories.java), [SQL-Migration](src/main/resources/db/migration/V1__banking.sql) |
| **Apache Kafka** | Der Outbox-Publisher überträgt bestätigte Buchungen asynchron. Ein Kafka-Ausfall verzögert die Veröffentlichung, während die Buchung in PostgreSQL erhalten bleibt. | [OutboxPublisher.java](src/main/java/de/yourbank/OutboxPublisher.java) |
| **JUnit, Mockito und Testcontainers** | JUnit prüft IBAN und Empfängerstatus. Mockito isoliert die Buchungsregeln von Repositories und Datenbankzugriffen. Testcontainers startet PostgreSQL und Redis. Der Integrationstest prüft zwei gleichzeitige Bestätigungen, zwei Gegenbuchungen und genau einen Outbox-Eintrag. | [PaymentRulesTest.java](src/test/java/de/yourbank/PaymentRulesTest.java), [PaymentServiceTest.java](src/test/java/de/yourbank/PaymentServiceTest.java), [BankingIntegrationTest.java](src/test/java/de/yourbank/BankingIntegrationTest.java) |
| **Docker und Docker Compose** | Dockerfiles bauen die Frontend- und Backend-Images. Compose startet die Anwendung mit PostgreSQL, Redis und Kafka. Nginx liefert React aus und leitet API-Aufrufe weiter. | [Backend-Dockerfile](Dockerfile), [Frontend-Dockerfile](frontend/Dockerfile), [Compose](compose.yaml) |
| **Swagger UI und OpenAPI** | Springdoc erzeugt die API-Beschreibung aus den Spring-MVC-Endpunkten. Nach dem Start zeigt Swagger UI die verfügbaren Routen und Datenstrukturen. Die Banking-Endpunkte bleiben durch Anmeldung und CSRF geschützt. | [Swagger UI](http://127.0.0.1:8090/swagger-ui/index.html), [OpenAPI-JSON](http://127.0.0.1:8090/v3/api-docs) |
| **GitHub Actions** | Prüft das Backend, baut React und führt einen HTTP-Smoke-Test samt Kafka-Nachweis im Compose-Stack aus. Nach erfolgreicher Prüfung veröffentlicht ein Push auf `main` beide Images in GHCR. | [CI/CD-Workflow](.github/workflows/ci.yml), [smoke.py](smoke.py) |

Der Java-Quellcode liegt unter `src/main/java`, da das Repository-Wurzelverzeichnis das Maven-Backend enthält. Das React-Projekt liegt unter `frontend/`. Der CSV-Export enthält bis zu 200 aktuelle Buchungen des gewählten Kontos.

## Tests

- `mvn -B verify` mit JDK 21, Maven und laufendem Docker. JUnit und Mockito prüfen IBAN und Buchungsregeln. Testcontainers startet PostgreSQL und Redis. Der Integrationstest prüft parallele Bestätigungen, Gegenbuchungen und den Outbox-Eintrag.
- `cd frontend`, dann `npm install` und `npm run build` mit Node 22.
- `python smoke.py` aus dem Projektverzeichnis nach dem Compose-Start. Der Test erzeugt eine Demo-Buchung und prüft Registrierung, Anmeldung, Kontentrennung, Buchung und CSV über HTTP. In CI wird anschließend das Kafka-Ereignis abgefragt.
- `docker compose logs backend` zeigt den Serverstatus. `docker compose down` stoppt die Dienste und behält die PostgreSQL- und Kafka-Daten.

## CI/CD und veröffentlichte Images

GitHub Actions prüft Pushes und Pull Requests. Nach erfolgreichen Tests auf `main` veröffentlicht der Workflow Backend und Frontend in GitHub Container Registry. Beide Images tragen den vollständigen Git-Commit-Hash als Tag. Das erlaubt, dieselbe Version erneut zu starten oder auf einen früheren Commit zurückzugehen.

Das Beispiel startet die veröffentlichten Images. Den Image-Pfad und den Commit-Hash an das eigene Repository anpassen. Für private Pakete zuvor bei `ghcr.io` anmelden.

```powershell
$env:IMAGE_PREFIX = 'ghcr.io/mein-konto/yourbank'
$env:IMAGE_TAG = '<vollständiger Commit-Hash>'
docker compose -f compose.yaml -f compose.release.yaml up -d --no-build --pull always
```
