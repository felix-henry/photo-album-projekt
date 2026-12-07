# Risikoanalyse und Release-Entscheidung

**Bewertungsstand 07.12.2026.** Der [Release `v1.1.0`](https://github.com/felix-henry/photo-album-projekt/tree/v1.1.0) gehört zum Merge-Commit `5bbe136` aus [PR #46](https://github.com/felix-henry/photo-album-projekt/pull/46). Der Abgabestand enthält zusätzlich die Build-Updates, die Eingabeprüfung aus [#45](https://github.com/felix-henry/photo-album-projekt/issues/45), die Korrektur der Fristbereinigung und die Dokumentation aus Block 7.

## Risiken und Maßnahmen

Wahrscheinlichkeit (W) und Auswirkung (A) werden mit 1 (gering), 2 (mittel) oder 3 (hoch) bewertet. Der priorisierte Risikowert ist W × A. Die Bewertung berücksichtigt die bereits vorhandenen Schutzmaßnahmen.

| ID | Risiko | Wahrscheinlichkeit | Auswirkung | Wert | Strategie und Maßnahme | Zuständig |
| --- | --- | --- | --- | ---: | --- | --- |
| R-01 | Beim Wechsel von `v1.0.0` auf `v1.1.0` können ältere Alben oder Papierkorbeinträge beim Speichern unlesbar werden (Produkt). | 2 – Tests und Probelauf decken das alte Format ab. Reale Altbestände können weitere Kombinationen enthalten. | 3 – Bei einem Fehler können ganze Alben unzugänglich werden. | 6 | Mindern. Vor dem Versionswechsel vollständige Backups erstellen. Migration und Rückkehr zu `v1.0.0` wurden mit Testdaten erprobt. [ADR-004](docs/adr/ADR-004-fotoverzeichnis.md#entscheidung) | Alex |
| R-02 | Beim Löschen oder Fristablauf können fehlende Bildkopien oder Fotoverweise den Papierkorb beschädigen (Produkt). | 1 – Regressionstests mit echten Dateiadaptern prüfen gemeinsam genutzte Kopien und Schreibfehler bei der Fristbereinigung. | 3 – Ein fehlender Fotoverweis kann Wiederherstellung und weitere Papierkorbaktionen blockieren. | 3 | Mindern. Die CI führt die Regressionstests aus. Die Freigabe setzt eine grüne CI für den Merge-Commit voraus. [TESTING.md §4.4](TESTING.md#44-regressionstests-für-change-request-und-refactoring-block-6) | Pit |
| R-03 | Rein unsichtbare Altwerte und Unicode-Varianten können Albumübersicht und Tags unverständlich machen (Produkt). | 2 – Rein unsichtbare Eingaben können in Altdaten vorkommen. Unterschiedliche Unicode-Schreibweisen bleiben möglich. | 2 – Betroffene Werte sind schwer zu unterscheiden. Sie bleiben bearbeitbar. | 4 | Mindern. Der Abgabestand lehnt neue rein unsichtbare Namen und Tags ab (ÄK6). Für die Abgabe gilt weiter die bisherige Namensgleichheit (ÄK7), damit keine neuen Konflikte in Altbeständen entstehen. [Issue #45](https://github.com/felix-henry/photo-album-projekt/issues/45) | Alex |
| R-04 | Abschlussreview, Merge und Tags können sich bei der Abgabe verzögern (Projekt). | 2 – Die letzten Schritte hängen voneinander und von der Verfügbarkeit mehrerer Personen ab. | 3 – Ein fehlender oder falsch gesetzter `final`-Tag gefährdet die Abgabe des geprüften Stands. | 6 | Mindern. Abschlussreview im Block-7-PR durchführen und die Tag-Zuordnung auf GitHub nach dem Merge kontrollieren. [Roadmap](ROADMAP.md#abschlussreview-im-block-7-pr), [Issue #29](https://github.com/felix-henry/photo-album-projekt/issues/29) | Alle |

### Risikomatrix

| Wahrscheinlichkeit ↓ · Auswirkung → | 1 · gering | 2 · mittel | 3 · hoch |
| --- | --- | --- | --- |
| 3 · hoch | 3 | 6 | 9 |
| 2 · mittel | 2 | 4 · R-03 | 6 · R-01, R-04 |
| 1 · gering | 1 | 2 | 3 · R-02 |

Werte von 1–2 werden beobachtet, 3–4 brauchen eine Maßnahme oder eine begründete Akzeptanz und 6–9 brauchen einen Nachweis vor der Freigabe.

## Quality Gates

| Gate | Kriterium | Status | Nachweis |
| --- | --- | --- | --- |
| G1 | Wrapper-Build unter JDK 21 und CI sind grün. | Erfüllt | [CI für den Release-Commit](https://github.com/felix-henry/photo-album-projekt/actions/runs/47143511722) und [CI für `main` nach den Build-Updates](https://github.com/felix-henry/photo-album-projekt/actions/runs/47173271981) erfolgreich. Der [Block-7-PR](https://github.com/felix-henry/photo-album-projekt/pull/49/checks) prüft den Abgabestand. Nach der Korrektur der Fristbereinigung bestanden lokal 297 Tests mit JDK 21, Maven 3.10.2 und JUnit 5.14.5. |
| G2 | CR-1 ist durch System- und Regressionstests belegt, einschließlich Erhalt gemeinsam genutzter Dateien. | Erfüllt | [Manueller Systemtest S3](TESTING.md#51-manuelle-systemtests) und [Regressionstests mit echten Dateiadaptern](TESTING.md#44-regressionstests-für-change-request-und-refactoring-block-6). |
| G3 | Migration und Rückkehr zur alten Version sind mit einem von `v1.0.0` geschriebenen Testbestand geprobt. | Erfüllt | [Probelauf mit beiden JARs unter JDK 21](TESTING.md#migrations--und-rollback-probelauf-block-7). |
| G4 | Vier Teamfreigaben, grüne CI auf `main` und Release-Tag `v1.1.0` auf dem geprüften Merge-Commit liegen vor. | Erfüllt | [PR #46](https://github.com/felix-henry/photo-album-projekt/pull/46) wurde mit vier Freigaben gemergt. [CI](https://github.com/felix-henry/photo-album-projekt/actions/runs/47143511722) und [Tag `v1.1.0`](https://github.com/felix-henry/photo-album-projekt/tree/v1.1.0) gehören zum Commit `5bbe136`. |
| G5 | Die ausgelieferte App enthält keinen aktiven KI-Dienst. Für den Entwurf gelten dokumentierte Schutz- und Evaluationsregeln. | Erfüllt | [REQUIREMENTS.md §3.3](REQUIREMENTS.md#33-ki-und-sicherheit), [Evaluation Set](TESTING.md#9-evaluation-set-für-die-ki-funktion). |

## Rollout, Migration und Rollback

1. **Pilot.** Ein Teammitglied schließt `v1.0.0` und sichert den gesamten Ordner `.photo-album` einschließlich JSON-Dateien und App-Kopien. `v1.1.0` wird zunächst mit einer Arbeitskopie in einem getrennten Benutzerverzeichnis gestartet.
2. **Migration prüfen.** Ein vorhandenes Album und den Papierkorb öffnen, Fotos stichprobenartig prüfen, einen Fototitel oder ein Album speichern und neu starten. Alben, Fotos und Papierkorb müssen wieder lesbar sein. Im alten Format separat gespeicherte bytegleiche Fotos behalten ihre ID und ihre Texte. [ADR-004](docs/adr/ADR-004-fotoverzeichnis.md#entscheidung)
3. **Rollback erproben.** Bei einem Fehler die neue App beenden und den migrierten Ordner beiseitelegen. Die vollständige Sicherung an ihren ursprünglichen Ort kopieren und mit dem JAR von `v1.0.0` öffnen. Alben, Bilder und Papierkorb gegen den Ausgangsstand prüfen. Änderungen seit der Sicherung verbleiben im beiseitegelegten Ordner.
4. **Freigeben.** Nach bestandenem Pilot und G4 das geprüfte JAR bereitstellen. Vor dem ersten Start mit eigenen Daten eine vollständige Sicherung erstellen. Bei fehlenden Fotos oder unlesbaren Daten den Rollout stoppen und das Ergebnis im Issue festhalten.

### KI-Governance

KI wird für die Entwicklung eingesetzt und in [AI_USAGE.md](AI_USAGE.md) dokumentiert. Die Fotoalbum-App nutzt keinen KI-Dienst und überträgt keine Bilder. Eine spätere Titelfunktion braucht einen eigenen Freigabeentscheid. Der Entwurf beschränkt die Eingabe auf aufbereitete Bilddaten ohne Dateinamen oder Metadaten, erlaubt keine Werkzeugaufrufe und verlangt eine Prüfung der Ausgabe sowie die Bestätigung vor dem Speichern. Jeder Evaluationslauf muss die Schutzregeln erfüllen. [KI-01 bis KI-03](REQUIREMENTS.md#33-ki-und-sicherheit) · [Eval-Regeln](TESTING.md#9-evaluation-set-für-die-ki-funktion)

## Release-Entscheidung

**Ja, unter Bedingungen.** Die fünf [Quality Gates](#quality-gates) belegen die Freigabe von `v1.1.0`. In der [Risikomatrix](#risikomatrix) haben R-01 und R-04 mit jeweils 6 die höchsten Werte. Bei der Migration eigener Daten ist eine vollständige Sicherung Voraussetzung. Migration und Rollback sind mit Testdaten erprobt (R-01). Das [Abschlussreview](ROADMAP.md#abschlussreview-im-block-7-pr) und die grüne CI auf `main` sichern den Abgabestand. Die Tags `block-7` und `final` kennzeichnen diesen geprüften Merge-Commit (R-04).
