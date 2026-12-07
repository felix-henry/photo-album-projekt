# ADR-000: Maven mit Wrapper als Build-Werkzeug

**Status:** akzeptiert · **Datum:** 13.11.2026

## Kontext

Die Projektbeschreibung verlangt einen reproduzierbaren Build mit Maven oder Gradle und Wrapper (PB §6). Jedes Teammitglied und die CI sollen das Projekt mit einem Befehl bauen und testen können, ohne vorher selbst Maven zu installieren.

## Entscheidung

- Wir bauen mit Maven. Die deklarative `pom.xml` und die feste Verzeichnisstruktur reichen für unser kleines Projekt aus. Das Projektgerüst aus Block 3 nutzt bereits Maven.
- Der Maven-Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/`) legt Maven 3.10.2 fest und lädt diese Version beim ersten Aufruf herunter. Gebaut wird mit `./mvnw verify`, unter Windows mit `.\mvnw.cmd verify`.
- Die `pom.xml` legt die Versionen der Build-Plugins und von JUnit fest.
  - **Maven-Standard-Plugins:** Resources 3.5.0, Compiler 3.16.0 und JAR 3.5.1.
  - **JUnit 5.14.5** (nur im Test-Scope): das von der Projektbeschreibung vorgegebene Test-Framework (PB §6).
  - **Surefire 3.6.1:** führt die JUnit-Tests beim Build aus. Ein fehlgeschlagener Test bricht den Build ab.
  - **JaCoCo 0.8.16:** misst die Testabdeckung und erzeugt in der Phase `verify` den Bericht unter `target/site/jacoco/`, den Block 5 und 6 auswerten (PB §10).
  - **Shade-Plugin 3.6.2:** packt beim Bauen Gson mit in das JAR und trägt `Main` als Startklasse ein. Das Ergebnis ist ein ausführbares JAR. Der aktuelle Startbefehl steht in der [README](../../README.md#build-tests-und-start) (ADR-003).

## Verworfene Alternativen

- **Gradle:** flexibler und bei großen Projekten schneller. Der zusätzliche Gestaltungsspielraum bringt bei unserem kleinen Projekt aber keinen Nutzen und erhöht den Einarbeitungsaufwand.
- **Maven ohne Wrapper:** Jeder bräuchte eine selbst installierte, passende Maven-Version. Der Build wäre dann nicht auf jedem Rechner gleich.
- **JUnit 6:** der Nachfolger von JUnit 5. Die Projektbeschreibung verlangt JUnit 5, und unsere Tests brauchen keine Funktion, die nur Version 6 bietet.
- **JAR mit separatem `lib`-Ordner für Gson:** funktioniert ebenfalls, aber JAR und Ordner müssen immer zusammen weitergegeben werden.

## Konsequenzen

- Ein frischer Clone baut mit einem Befehl. Vorausgesetzt ist nur ein installiertes JDK 21 (PB §6), wie es auch die CI verwendet.
- Eine neue Maven-Version wird bewusst in `.mvn/wrapper/maven-wrapper.properties` geändert und per PR geprüft.
- Weitere Bibliotheken, etwa für JSON, kommen nur mit eigenem ADR hinzu. Versionsupdates werden bewusst per PR übernommen.
