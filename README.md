# YourBank · Online-Banking und simulierte Zahlungsfreigabe

Ein deutschsprachiges Full-Stack-Portfolio für das Privatkundengeschäft. Das Projekt bildet Girokonto, Tagesgeld, SEPA-Demoaufträge und Freigabe auf einem separaten Zugang ab. Alle Buchungen laufen lokal mit fiktiven Daten.

## Start

Docker Desktop mit Linux-Containern starten und im Verzeichnis mit `compose.yaml` ausführen.

```sh
docker compose up -d --build
```

Unter Windows startet auch `Start-YourBank-Fullstack.cmd` den Stack. Beim ersten Start lädt Docker die Basisimages und die Maven- und npm-Abhängigkeiten.

| Zugang | Adresse | Benutzer | Demo-Passwort |
| --- | --- | --- | --- |
| Online-Banking | [127.0.0.1:8090](http://127.0.0.1:8090/) | `mara.klein` | `demo-banking-2026` |
| Freigabegerät | [127.0.0.1:8090/freigabe](http://127.0.0.1:8090/freigabe) | `freigabe` | `demo-device-2026` |
| Swagger UI | [127.0.0.1:8090/swagger-ui/index.html](http://127.0.0.1:8090/swagger-ui/index.html) | | |

Für das Freigabegerät ein privates Browserfenster oder ein anderes Browserprofil verwenden. Die beiden Rollen haben unabhängige Sitzungen. Bei Änderungen der Demo-Passwörter die Umgebungsvariablen `BANK_PASSWORD` und `DEVICE_PASSWORD` setzen.

## Vorführung

1. Im Online-Banking anmelden. Zwischen Girokonto und Tagesgeld wechseln, Umsätze filtern und als CSV exportieren.
2. Eine neue SEPA-Demoüberweisung an **Lina Becker** mit der Beispiel-IBAN **DE89 3704 0044 0532 0130 00**, dem Betrag **12,50 EUR** und dem Verwendungszweck **Rechnung 42** erfassen.
3. „Auftrag prüfen“ wählen. Mit „Lina Beker“ lässt sich alternativ der Hinweis auf eine geringe Abweichung vorführen. Die Prüfung verwendet ein fiktives Namensverzeichnis.
4. Den Auftrag zur Freigabe senden. Im separaten Freigabefenster erscheinen Empfänger, Betrag, IBAN und Verwendungszweck. Den Auftrag freigeben oder ablehnen. Offene Aufträge laufen nach drei Minuten ab.
5. Unter „Aufträge“ und „Konten“ den neuen Status und die Buchung prüfen. Eine Umbuchung zwischen Girokonto und Tagesgeld erscheint mit Gegenbuchungen in beiden Konten.

## Architektur

| Bereich | Umsetzung |
| --- | --- |
| Web | React, Vite, Nginx. Responsive Kontenübersicht, Umsatzsuche, CSV-Export, Auftragsliste und Freigabeansicht. |
| Zugriff | Spring Security mit Rollen für Kunden und Freigabegerät, CSRF-Schutz und BCrypt. Spring Session hält den Sitzungszustand in Redis. |
| Zahlungslogik | Java 21 und Spring Boot. Cent-Beträge, deutsche IBAN-Prüfsumme, simulierte Empfängerüberprüfung, Tageslimit und Saldenprüfung bei Buchung. |
| Datenbank | PostgreSQL, Spring Data JPA und Flyway. Zeilensperren schützen vor konkurrierenden Buchungen. Auftrags-ID, Gegenbuchungen und Outbox-Eintrag gehören zur selben Datenbanktransaktion. |
| Freigabe | Server-Sent Events benachrichtigen die separate Freigabeansicht. Die Ansicht lädt den gespeicherten Auftrag erneut. Die Freigabe bindet sich an genau diesen Auftrag. |
| Ereignisse | Die transaktionale Outbox veröffentlicht bestätigte Buchungen auf `yourbank.payment.booked.v1`. Kafka-Zustellung erfolgt mindestens einmal. Nachgelagerte Systeme können anhand der Ereignis-ID deduplizieren. |
| Betrieb | Docker Compose startet fünf dauerhaft laufende Dienste und initialisiert das Kafka-Volume einmalig pro Stack-Start. GitHub Actions enthält Backend-Tests, Frontend-Build und einen Container-Smoke-Test. |

Die Freigabe ist ein browserbasierter Simulator für den Push-TAN-Ablauf. Der Stack führt lokal Demo-Buchungen aus und bindet keine Banken, Zahlungsnetze, echten Push-Dienste oder Gerätebindungen an. Die Anlage ist für ein fiktives Privatkundenprofil eingerichtet. Der CSV-Export enthält die letzten bis zu 200 Buchungen des gewählten Kontos.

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

## Bezug zum deutschen Zahlungsverkehr

Die öffentlich dokumentierte Empfängerüberprüfung sowie die separate Auftragsfreigabe per pushTAN dienen als fachliche Orientierung. Das Portfolio verwendet eine eigene Oberfläche und unabhängige Implementierung. Finanz Informatik beschreibt die Echtzeitüberweisung als Teil des Zahlungsverkehrs im OSPlus-Umfeld.

- [Sparkasse · Empfängerüberprüfung bei Überweisungen](https://www.sparkasse.de/pk/produkte/konten-und-karten/banking/ueberweisung/echtzeit-ueberweisung/gesetzliche-aenderungen-ueberweisungen.html)
- [Sparkasse · TAN-Verfahren](https://www.sparkasse.de/fk/produkte/konto-und-zahlungsverkehr/electronic-banking/tan-verfahren.html)
- [Finanz Informatik · Echtzeitüberweisung in OSPlus](https://www.f-i.de/content/download/26106/345520/file/30_ITM_0118_gesamt.pdf#page=23)
