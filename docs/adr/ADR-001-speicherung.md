# ADR-001: Speicherung als JSON-Dateien hinter Ports

**Status:** akzeptiert, in Teilen ersetzt durch [ADR-004](ADR-004-fotoverzeichnis.md) · **Datum:** 10.11.2026 · **geändert:** 28.11.2026

> Seit `v1.1.0` (CR-1) stehen die Fotos samt Texten und Tags in `photos.json`; Albumdateien und `trash.json` enthalten nur Foto-IDs. Die Angaben zu den Albumdateien unten beschreiben den Stand von `v1.0.0`.

## Kontext

Die Projektbeschreibung verlangt eine lokale Datenhaltung im Dateisystem mit dokumentiertem Format. Alben und Papierkorb müssen einen Neustart überstehen (NFA-02). Die Geschäftsregeln sollen sich ohne echte Dateizugriffe testen lassen (NFA-05). Doppelte Bilder werden am bytegleichen Inhalt erkannt (A-01).

## Entscheidung

- Die Anwendung legt die Ports `AlbumRepository`, `TrashRepository`, `PhotoStorage` und `ImageHasher` als Interfaces fest. Use Cases kennen nur diese Ports.
- Adapter in der Infrastruktur setzen sie um. JSON ist lesbar und bildet ein Album mit seinen Fotos ohne Umwege ab. Im Datenordner der App liegen:
  - `albums/<AlbumId>.json`: ein Album mit Name und Fotos samt Hash, Titel und Beschreibung,
  - `trash.json`: die Papierkorbeinträge mit Löschzeitpunkt und Ursprungsalbum (ID und Name),
  - `photos/<PhotoId>`: die App-Kopie jedes Bildes.

  Die genauen Felder legt die Umsetzung der Adapter fest, beschrieben in [ARCHITECTURE.md, Abschnitt 10](../../ARCHITECTURE.md#10-speicherformat). Ein neu angelegtes Album bekommt immer eine neue ID, auch wenn es ein gelöschtes Ursprungsalbum ersetzt (A-09). So überschreibt keine Albumdatei eine andere.
- `Sha256ImageHasher` berechnet beim Import einen SHA-256-Hash des Dateiinhalts. `Album` vergleicht nur noch Hashes und muss vorhandene Bilder nicht erneut lesen. Dass zwei verschiedene Dateien denselben SHA-256-Hash haben, ist praktisch ausgeschlossen.
- Nur `Main` erzeugt die Adapter. Tests setzen Varianten im Arbeitsspeicher ein.

Damit setzen wir zwei Entwurfsmuster ein:

- **Repository:** Use Cases sollen Alben laden und speichern, ohne Speicherort und Format zu kennen. `AlbumRepository` und `TrashRepository` bieten dafür Methoden in Fachsprache wie `save(album)`.
- **Adapter:** Dateisystem und Hashfunktion haben eine technische Schnittstelle, die nicht zu unseren Ports passt. Die Adapter übersetzen zwischen beiden.

## Verworfene Alternativen

- **Use Cases greifen direkt auf Dateien zu.** Dann ließen sich die Regeln nur mit echten Dateien testen, und ein anderes Format würde jeden Use Case ändern.
- **Datenbank wie SQLite.** Die Projektbeschreibung verlangt keine Datenbank. Sie wäre eine zusätzliche Abhängigkeit ohne fachlichen Nutzen für wenige lokale Alben.
- **Factory zum Erzeugen der Adapter.** Es gibt nur eine Konfiguration im Betrieb. `Main` reicht dafür aus.

## Konsequenzen

- Die Regeln lassen sich ohne Dateien testen, und Speicherung oder Format lassen sich austauschen, ohne Use Cases zu ändern.
- Jeder Port braucht ein Interface und einen Adapter. Zwischen Domänenobjekten und JSON ist Umwandlungscode nötig.
- Java bringt keinen JSON-Parser mit. Die Bibliothek dafür wird mit den Adaptern ausgewählt und in einem eigenen ADR begründet.
