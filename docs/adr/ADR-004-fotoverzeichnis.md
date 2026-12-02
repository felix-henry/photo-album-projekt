# ADR-004: Zentrales Fotoverzeichnis mit Verweisen aus Alben und Papierkorb

**Status:** akzeptiert · **Datum:** 28.11.2026 · **geändert:** 02.12.2026 · ersetzt Teile von [ADR-001](ADR-001-speicherung.md)

## Kontext

Der Change Request CR-1 verlangt, dass ein Foto gleichzeitig in mehreren Alben liegen kann, die Datei nur einmal gespeichert wird und Titel und Beschreibung zum Foto gehören (CR-1.1). Dazu kommen Tags je Foto (CR-1.3). Bisher enthält jede Albumdatei ihre Fotos samt Texten, und jeder Import legt eine eigene App-Kopie an (ADR-001, A-05). Das Team hat am 22.11.2026 entschieden: Dateiinhaltsgleiche Bilder haben ein zentral gespeichertes Original, die Alben enthalten nur Verweise darauf, und es gibt keinen eigenen Knopf zum Teilen (F-2 in [CHANGE_REQUEST.md](../../CHANGE_REQUEST.md#9-entscheidungen-zu-den-offenen-fragen)). Der Datenordner von `v1.0.0` muss ohne Verlust weiter nutzbar sein (NFA-02).

## Entscheidung

- Neue Datei `photos.json` im Datenordner: das Fotoverzeichnis mit ID, Inhaltshash, Titel, Beschreibung und Tags jedes Fotos. Die App-Kopie bleibt `photos/<PhotoId>`.
- `albums/<AlbumId>.json` speichert statt der Fotos nur noch `photoIds` in der Reihenfolge des Hinzufügens. Auch die Einträge in `trash.json` speichern `photoIds`.
- Die Adapter `FileAlbumRepository` und `FileTrashRepository` lösen die IDs beim Laden über das Verzeichnis auf. Die Ports und die Domäne ändern sich dadurch nicht: Ein `Album` hält weiter seine `Photo`-Objekte, und Duplikatregel und Höchstzahl gelten wie bisher je Album.
- Beim Speichern eines Albums schreibt der Adapter zuerst dessen Fotos ins Verzeichnis und danach die Albumdatei. Scheitert die Albumdatei, verweist nichts auf einen fehlenden Eintrag. Der Papierkorb ergänzt nur fehlende Einträge und überschreibt keine Texte, weil Texte und Tags nur über ein Album geändert werden.
- **Regel für alle Schreib- und Löschwege:** Jede Foto-ID in einer Album- oder Papierkorbdatei hat einen Eintrag in `photos.json` und eine App-Kopie. Kopie und Eintrag eines Fotos dürfen nur gelöscht werden, wenn keine Albumdatei und kein Papierkorbeintrag mehr darauf verweist.
- Ändert ein Speichervorgang nur Texte oder Tags, schreibt `FileAlbumRepository` die Albumdatei nicht neu, weil sich ihr Inhalt nicht ändert. Die Änderung hängt dann nur an `photos.json`: Scheitert sie, ist nichts geändert (NFA-01).
- Löscht `FilePhotoStorage` eine App-Kopie, entfernt er auch den Eintrag im Verzeichnis. So bleiben von einem endgültig gelöschten Foto weder Bilddaten noch Texte oder Tags zurück (SR-01).
- Ein bytegleicher Import wird mit dem Foto aus einem anderen aktiven Album verknüpft (FA-11). Ein Foto, das nur noch im Papierkorb liegt, wird nicht verknüpft; der Import wird ein neues Foto (F-4).
- **Migration:** Albumdateien und Papierkorbeinträge von `v1.0.0` mit eingebetteten Fotos bleiben lesbar. Beim nächsten Speichern schreibt der Adapter das neue Format. Bytegleiche Fotos aus verschiedenen Alben von `v1.0.0` bleiben getrennte Fotos mit ihren bisherigen Texten, weil die App nicht entscheiden kann, welche Texte gelten sollen.

## Verworfene Alternativen

- **Fotos weiter in jeder Albumdatei, nur mit geteilter ID.** Dann müsste jede Text- oder Tagänderung alle Albumdateien mit diesem Foto zugleich ändern. Das lässt sich nach ADR-002 nicht als Einheit zurücknehmen, und die Texte könnten auseinanderlaufen.
- **Eigener Port `PhotoRepository` für die Use Cases.** Er hätte jeden Use Case mit Fotos und alle ihre Tests geändert. Weil das Verzeichnis nur das Speicherformat betrifft, bleibt es in der Infrastruktur (ADR-001: Format austauschbar, ohne Use Cases zu ändern).
- **Knopf „In weiteres Album aufnehmen“.** Vom Team als Mehraufwand verworfen (F-2). Ein erneuter Import derselben Datei erfüllt CR-1.1.

## Konsequenzen

- Texte und Tags stehen einmal auf der Platte und sind in allen Alben gleich (AK-11.2).
- Jedes Laden liest zusätzlich `photos.json`. Ist sie unlesbar, sind auch Alben und Papierkorb nicht lesbar; die Bereinigung beim Start löscht dann nichts (AK-N02.2).
- Ein Verstoß gegen die Regel oben ist schwerwiegend: Fehlt ein Foto, auf das `trash.json` verweist, sperrt das den Papierkorb, „Album löschen“, „Foto entfernen“ und die Bereinigung beim Start, bis jemand die Datei von Hand repariert. Fehlt eines, auf das eine Albumdatei verweist, ist die ganze Albenübersicht nicht lesbar. Änderungen an Lösch- oder Schreibwegen müssen die Regel deshalb mit Tests gegen die echten Dateiadapter absichern (`PersistenceIntegrationTest`).
- Ein Speichervorgang schreibt zwei Dateien. Scheitert die zweite, bleibt im Verzeichnis höchstens ein Eintrag ohne Verweis. Er stört nicht und verschwindet, wenn seine Kopie gelöscht wird.
- Nach einer Migration können bytegleiche Fotos aus `v1.0.0` weiter doppelt gespeichert sein. Neue Importe legen keine solchen Doppel mehr an.
