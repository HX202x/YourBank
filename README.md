# YourBank · Online-Banking und simulierte Zahlungsfreigabe

[English](README.en.md)

[![YourBank CI/CD](https://github.com/HX202x/yourbank/actions/workflows/ci.yml/badge.svg?branch=main&event=push)](https://github.com/HX202x/yourbank/actions/workflows/ci.yml)

**Live-Demo auf Render:** [Online-Banking](https://yourbank-demo.onrender.com/) · [Simulierte Zahlungsfreigabe](https://yourbank-demo.onrender.com/freigabe)

Ein deutschsprachiges Full-Stack-Portfolio für das Privatkundengeschäft. Das Projekt bildet Girokonto, Tagesgeld, SEPA-Demoaufträge und Freigabe auf einem separaten Zugang ab. Alle Buchungen laufen lokal mit fiktiven Daten.

## Lokal starten

Docker Desktop mit Linux-Containern starten und im Verzeichnis mit `compose.yaml` ausführen.

```sh
docker compose up -d --build
```

Unter Windows startet auch `Start-YourBank-Fullstack.cmd` den Stack. Beim ersten Start lädt Docker die Basisimages und die Maven- und npm-Abhängigkeiten.

| Zugang | Adresse | Benutzer | Passwort-Variable |
| --- | --- | --- | --- |
| Online-Banking | [127.0.0.1:8090](http://127.0.0.1:8090/) | `mara.klein` | `BANK_PASSWORD` |
| Freigabegerät | [127.0.0.1:8090/freigabe](http://127.0.0.1:8090/freigabe) | `freigabe` | `DEVICE_PASSWORD` |
| Swagger UI | [127.0.0.1:8090/swagger-ui/index.html](http://127.0.0.1:8090/swagger-ui/index.html) | | |

Für das Freigabegerät ein privates Browserfenster oder ein anderes Browserprofil verwenden. Die beiden Rollen haben unabhängige Sitzungen. Die lokalen Standardwerte stehen unter `BANK_PASSWORD` und `DEVICE_PASSWORD` in `compose.yaml`. Eigene Werte lassen sich über dieselben Umgebungsvariablen setzen.

## Online-Demo auf Render

Der Render Blueprint startet die Demo mit einem Webdienst, PostgreSQL und Redis-kompatiblem Key Value in Frankfurt. Spring Boot liefert die React-Oberfläche und die API unter derselben HTTPS-Adresse aus. Nach erfolgreicher CI auf `main` kann Render automatisch neu bereitstellen.

Für die Live-Demo gelten die Passwörter des Render-Dienstes. Der Betreiber stellt sie auf Anfrage bereit. Im Render-Dashboard stehen sie unter **yourbank-demo → Environment**.

| Online-Zugang | Benutzer | Passwort in Render |
| --- | --- | --- |
| [Online-Banking](https://yourbank-demo.onrender.com/) | `mara.klein` | Wert von `BANK_PASSWORD` |
| [Freigabegerät](https://yourbank-demo.onrender.com/freigabe) | `freigabe` | Wert von `DEVICE_PASSWORD` |

Für eine eigene Bereitstellung im Render-Dashboard **New → Blueprint** wählen und das YourBank-Repository auswählen. Render erzeugt für beide Zugänge eigene Demo-Passwörter.

Die kostenlose Online-Demo speichert Buchungen in PostgreSQL. Die Outbox bleibt sichtbar im Datenmodell, während der Kafka-Publisher im Render-Profil deaktiviert ist. Die vollständige Kafka-Kette lässt sich mit Docker Compose und im GitHub-Actions-Lauf nachvollziehen. Der kostenlose Webdienst kann bei Inaktivität pausieren. Die kostenlose PostgreSQL-Instanz läuft nach 30 Tagen ab.

## Vorführung

1. Im Online-Banking anmelden. Zwischen Girokonto und Tagesgeld wechseln, Umsätze filtern und als CSV exportieren.
2. Eine neue SEPA-Demoüberweisung an **Lina Becker** mit der Beispiel-IBAN **DE89 3704 0044 0532 0130 00**, dem Betrag **12,50 EUR** und dem Verwendungszweck **Rechnung 42** erfassen.
3. „Auftrag prüfen“ wählen. Mit „Lina Beker“ lässt sich alternativ der Hinweis auf eine geringe Abweichung vorführen. Die Prüfung verwendet ein fiktives Namensverzeichnis.
4. Den Auftrag zur Freigabe senden. Im separaten Freigabefenster erscheinen Empfänger, Betrag, IBAN und Verwendungszweck. Den Auftrag freigeben oder ablehnen. Offene Aufträge laufen nach drei Minuten ab.
5. Unter „Aufträge“ und „Konten“ den neuen Status und die Buchung prüfen. Eine Umbuchung zwischen Girokonto und Tagesgeld erscheint mit Gegenbuchungen in beiden Konten.

## Wie die Technologien zusammenspielen

Das Beispiel folgt einer Überweisung über 12,50 EUR. Der Auftrag bleibt bis zur Entscheidung im Freigabegerät offen. Erst die Freigabe führt zur Buchung.

1. **Einloggen.** React lädt über `GET /api/session` den CSRF-Token und sendet die Anmeldedaten an `POST /api/login`. Spring Security prüft das BCrypt-geschützte Demo-Passwort und unterscheidet die Rollen `CUSTOMER` und `DEVICE`. Spring Session speichert den Sitzungszustand in Redis. Der Browser erhält ein HttpOnly-Sitzungscookie.
2. **Überweisung erfassen.** React konvertiert `12,50` in 1.250 Cent. Die Spring-Boot-API prüft die IBAN und den Namen im fiktiven Empfängerverzeichnis. Beim Einreichen prüft die Java-Fachlogik außerdem Saldo und Tageslimit. Spring Data JPA speichert den Auftrag mit Status `PENDING` und einem eindeutigen Anforderungsschlüssel in PostgreSQL.
3. **Auf einem separaten Zugang freigeben.** Nach dem Speichern benachrichtigt Spring Boot die Freigabeansicht per Server-Sent Events. Die React-Ansicht lädt daraufhin die Auftragsdaten über ihre eigene, rollenbeschränkte API. Die Entscheidung gilt nur für die angezeigte Auftrags-ID. Aufträge laufen nach drei Minuten ab. Dies ist eine **Push-TAN-Simulation im Browser** für ein fiktives Kundenprofil. Externe Push-Dienste, Gerätebindung und Banknetze sind außerhalb des Demo-Umfangs.
4. **Buchen und Ereignis veröffentlichen.** Bei der Freigabe sperrt PostgreSQL den Auftrag und die betroffenen Konten. Der Dienst prüft Saldo und Tageslimit erneut. Kontostand, Umsatz, Auftragsstatus und Outbox-Eintrag werden gemeinsam in einer Datenbanktransaktion geschrieben. Eine wiederholte Freigabe bucht den Auftrag kein zweites Mal. Ein Hintergrundjob sendet das Ereignis an Kafka (`yourbank.payment.booked.v1`). Er markiert den Outbox-Eintrag erst nach Bestätigung durch Kafka als veröffentlicht. Bei einem Wiederholungsversuch kann Kafka dasselbe Ereignis erneut erhalten. Seine Ereignis-ID ermöglicht die Deduplizierung.

### Einstiegspunkte im Code

| Technologie | Aufgabe in YourBank | Einstiegspunkt |
| --- | --- | --- |
| **React und Vite** | Konten, Umsatzsuche, Auftragsformular und Freigabeansicht. Die Browser-App ruft die HTTP-API mit `fetch` auf. | [main.jsx](frontend/src/main.jsx) |
| **Java 21 und Spring Boot** | HTTP-Endpunkte, IBAN- und Betragsprüfung und transaktionale Zahlungslogik. Geldbeträge werden als ganze Cent verarbeitet. | [BankApi.java](src/main/java/de/yourbank/BankApi.java), [PaymentService.java](src/main/java/de/yourbank/PaymentService.java) |
| **Spring Security und Redis** | Anmeldungen, getrennte Rollen, CSRF-Schutz und Redis-gestützte HTTP-Sitzungen. | [SecurityConfig.java](src/main/java/de/yourbank/SecurityConfig.java), [application.yml](src/main/resources/application.yml) |
| **Spring Data JPA, PostgreSQL und Flyway** | Repositories lesen Aufträge und Umsätze. Zeilensperren schützen vor konkurrierenden Buchungen. Flyway legt das Schema und die Demodaten an. | [BankRepositories.java](src/main/java/de/yourbank/BankRepositories.java), [SQL-Migration](src/main/resources/db/migration/V1__banking.sql) |
| **Push-TAN-Simulation** | Server-Sent Events melden einen offenen Auftrag. Die separate Freigabeansicht lädt den Auftrag und sendet die Entscheidung. | [ApprovalNotifications.java](src/main/java/de/yourbank/ApprovalNotifications.java), [BankApi.java](src/main/java/de/yourbank/BankApi.java) |
| **Apache Kafka** | Der Outbox-Publisher überträgt bestätigte Buchungen asynchron. Ein Kafka-Ausfall verzögert die Veröffentlichung, während die Buchung in PostgreSQL erhalten bleibt. | [OutboxPublisher.java](src/main/java/de/yourbank/OutboxPublisher.java) |
| **JUnit, Mockito und Testcontainers** | JUnit prüft IBAN und Empfängerstatus. Mockito isoliert die Buchungsregeln von Repositories und Datenbankzugriffen. Testcontainers startet PostgreSQL und Redis. Der Integrationstest prüft zwei gleichzeitige Freigaben, zwei Gegenbuchungen und genau einen Outbox-Eintrag. | [PaymentRulesTest.java](src/test/java/de/yourbank/PaymentRulesTest.java), [PaymentServiceTest.java](src/test/java/de/yourbank/PaymentServiceTest.java), [BankingIntegrationTest.java](src/test/java/de/yourbank/BankingIntegrationTest.java) |
| **Docker und Docker Compose** | Dockerfiles bauen die Frontend- und Backend-Images. Compose startet die Anwendung mit PostgreSQL, Redis und Kafka. Nginx liefert React aus und leitet API-Aufrufe weiter. | [Backend-Dockerfile](Dockerfile), [Frontend-Dockerfile](frontend/Dockerfile), [Compose](compose.yaml) |
| **Swagger UI und OpenAPI** | Springdoc erzeugt die API-Beschreibung aus den Spring-MVC-Endpunkten. Nach dem Start zeigt Swagger UI die verfügbaren Routen und Datenstrukturen. Die Banking- und Freigabe-Endpunkte bleiben rollen- und CSRF-geschützt. | [Swagger UI](http://127.0.0.1:8090/swagger-ui/index.html), [OpenAPI-JSON](http://127.0.0.1:8090/v3/api-docs) |
| **GitHub Actions** | Prüft das Backend, baut React und führt einen HTTP-Smoke-Test samt Kafka-Nachweis im Compose-Stack aus. Nach erfolgreicher Prüfung veröffentlicht ein Push auf `main` beide Images in GHCR. | [CI/CD-Workflow](.github/workflows/ci.yml), [smoke.py](smoke.py) |

Der Java-Quellcode liegt unter `src/main/java`, da das Repository-Wurzelverzeichnis das Maven-Backend enthält. Das React-Projekt liegt unter `frontend/`. Der CSV-Export enthält bis zu 200 aktuelle Buchungen des gewählten Kontos.

## Tests

- `mvn -B verify` mit JDK 21, Maven und laufendem Docker. JUnit und Mockito prüfen IBAN und Buchungsregeln. Testcontainers startet PostgreSQL und Redis. Der Integrationstest prüft parallele Freigaben, Gegenbuchungen und den Outbox-Eintrag.
- `cd frontend`, dann `npm install` und `npm run build` mit Node 22.
- `python smoke.py` aus dem Projektverzeichnis nach dem Compose-Start. Der Test erzeugt eine Demo-Buchung und prüft Anmeldung, Rollentrennung, Freigabe und CSV über HTTP. In CI wird anschließend das Kafka-Ereignis abgefragt.
- `docker compose logs backend` zeigt den Serverstatus. `docker compose down` stoppt die Dienste und behält die PostgreSQL- und Kafka-Daten.

## CI/CD und veröffentlichte Images

GitHub Actions prüft Pushes und Pull Requests. Nach erfolgreichen Tests auf `main` veröffentlicht der Workflow Backend und Frontend in GitHub Container Registry. Beide Images tragen den vollständigen Git-Commit-Hash als Tag. Das erlaubt, dieselbe Version erneut zu starten oder auf einen früheren Commit zurückzugehen.

Das Beispiel startet die veröffentlichten Images. Den Image-Pfad und den Commit-Hash an das eigene Repository anpassen. Für private Pakete zuvor bei `ghcr.io` anmelden.

```powershell
$env:IMAGE_PREFIX = 'ghcr.io/mein-konto/yourbank'
$env:IMAGE_TAG = '<vollständiger Commit-Hash>'
docker compose -f compose.yaml -f compose.release.yaml up -d --no-build --pull always
```
