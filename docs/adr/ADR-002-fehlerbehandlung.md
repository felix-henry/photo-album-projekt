# ADR-002: Fehlerbehandlung über Exceptions und Result

**Status:** akzeptiert · **Datum:** 10.11.2026 · **geändert:** 28.11.2026

## Kontext

Abgelehnte Eingaben brauchen eine verständliche Meldung mit Grund. Der gespeicherte Zustand muss bei einem Fehler unverändert bleiben oder wiederhergestellt werden (NFA-01, A-11). Die UI soll keine Geschäftsregeln kennen.

## Entscheidung

- Die Domäne und `ImageHasher` lehnen Verstöße mit einer Exception samt Grund ab, zum Beispiel Duplikat, Album voll oder ungültige Datei.
- Der Use Case fängt diese Exceptions und auch Speicherfehler der Ports. Er gibt der UI ein `Result` zurück. Es enthält entweder den Erfolg oder die Meldung für den Nutzer.
- Ein Use Case prüft zuerst alles und speichert erst danach. Bis zum Speichern ändert er das Album nur im Arbeitsspeicher.
- Adapter schreiben jede Datei zuerst unter einem temporären Namen und ersetzen das Original erst danach in einem Schritt. Bricht die App dabei ab, ist eine Datei dadurch immer vollständig alt oder vollständig neu. Bei einem Stromausfall gilt das nicht sicher, weil die App die Daten vor dem Ersetzen nicht ausdrücklich auf den Datenträger schreibt (ARCHITECTURE, Abschnitt 9). Eine abgebrochene Teildatei entfernt der Adapter selbst.
- Beim Hinzufügen eines Fotos legt der Use Case zuerst die App-Kopie an und speichert danach das Album. Scheitert das Anlegen, bleibt das gespeicherte Album unverändert. Scheitert das Speichern, löscht er die angelegte Kopie wieder. Scheitert auch dieses Löschen, gilt die Ausnahme aus A-11: Der Use Case meldet den Fehler, und beim nächsten Start bereinigt die Anwendung verwaiste Kopien, siehe Bereinigung beim Start unten. Wird ein bytegleiches Foto aus einem anderen Album verknüpft (FA-11), gibt es keine neue Kopie; scheitert das Speichern des Albums, ist nichts zurückzunehmen (ADR-004).
- Liegt ein Foto beim Entfernen noch in einem anderen Album, ändert der Use Case nur die Albumdatei (CR-1.2). Scheitert sie, bleibt alles unverändert. Kann er die übrigen Alben nicht lesen, verschiebt er das Foto vorsichtshalber in den Papierkorb; die Bereinigung beim Start nimmt den Einzeleintrag wieder heraus, wenn das Foto doch noch in einem Album liegt.
- Beim Erstellen eines Albums gibt es nur einen Schreibvorgang. Scheitert er, ist nichts zurückzunehmen.
- Verschieben in den Papierkorb und Wiederherstellen ändern zwei Dateien: die Albumdatei und `trash.json`. Der jeweilige Use Case koordiniert beide. Er ändert zuerst die Datei, die das Foto oder Album aufnimmt, und danach die, aus der es verschwindet: beim Verschieben erst `trash.json`, dann die Albumdatei, beim Wiederherstellen umgekehrt. Scheitert der zweite Schritt, stellt er den alten Stand der ersten Datei wieder her (AK-04.2, AK-04.5, AK-09.2). So ist ein Foto nach einem Fehler höchstens doppelt gespeichert, aber nie verloren.
- Scheitert auch das Wiederherstellen des alten Stands, gilt die Ausnahme aus A-11: Dieselbe Foto-ID liegt dann zugleich in einem aktiven Album und im Papierkorb. Beim nächsten Start nimmt die Anwendung das Foto aus dem Papierkorbeintrag heraus, ein leerer Eintrag entfällt. Das Foto bleibt also im Album, auch wenn der Vorgang ein Wiederherstellen war. Seit CR-1 gilt das nur für Einzelfoto-Einträge: Eine Kachel darf Fotos enthalten, die noch in anderen Alben liegen, und bleibt deshalb unverändert. Scheitert das Zurücknehmen beim Wiederherstellen einer Kachel, liegt sie danach im Album und weiter im Papierkorb; der Nutzer kann sie dort endgültig löschen, ohne dass Kopien verloren gehen.
- Beim endgültigen Löschen nimmt der Use Case den Eintrag zuerst aus `trash.json` und löscht danach die App-Kopien. Scheitert das Speichern, ist nichts gelöscht. Fotos, deren Kopie sich nicht löschen ließ, schreibt er danach wieder in den Eintrag (A-12). Scheitert auch dieses zweite Speichern, bleiben sie nicht im Papierkorb. Ihre Kopien sind dann verwaist und werden beim nächsten Start gelöscht (A-11). So verweist kein Papierkorbeintrag auf eine gelöschte Kopie, und kein Foto ohne Bilddatei lässt sich wiederherstellen.
- `StartupCleanupUseCase` bereinigt beim Start in dieser Reihenfolge: doppelte Foto-IDs, fällige Einträge (A-10), verwaiste Kopien. Fällige Einträge und verwaiste Kopien löscht er nur, wenn jede Albumdatei und `trash.json` fehlerfrei gelesen wurden. `findAll` und `load` melden eine unlesbare Datei dafür als Fehler, statt sie zu überspringen. Sonst lässt er alle Kopien unberührt (AK-N02.2). Folgen für die übrigen Use Cases stehen in ARCHITECTURE, Abschnitt 9. Das Löschen einer schon fehlenden Kopie gilt als Erfolg. Endgültiges Löschen und die Bereinigung nach A-10 löschen keine App-Kopie, auf die noch ein Album oder ein anderer Papierkorbeintrag verweist (seit CR-1, R-2; beide Wege nutzen dafür `DueEntryCleanup.deleteCopies`).
- `Sha256ImageHasher` fragt zuerst die Dateigröße ab. Bis 20 MiB liest er die Datei vollständig, entschlüsselt sie zur Prüfung und meldet Fehler in der Reihenfolge aus UC-01. Über 20 MiB liest er nur den Dateikopf: Ist sie kein JPEG oder PNG, meldet er „kein gültiges Bild“, sonst „zu groß“. So muss die App keine beliebig großen Dateien laden. Ein beschädigtes JPEG oder PNG über 20 MiB wird deshalb als zu groß gemeldet.
- Bilder mit mehr als 100 Millionen Pixeln lehnt `Sha256ImageHasher` als ungültiges Bild ab, bevor er sie entschlüsselt. Eine kleine Datei mit riesigen Bildmaßen würde sonst den Arbeitsspeicher füllen. Smartphone-Fotos haben üblicherweise 12 bis 50 Millionen Pixel.

## Verworfene Alternativen

- **Exceptions bis in die UI weiterreichen.** Die UI müsste dann jeden fachlichen Fehler kennen und selbst in Meldungen übersetzen. Damit läge Fachwissen in der Oberfläche.
- **Rückgabewerte statt Exceptions in der Domäne.** Übersieht der Use Case einen Rückgabewert, legt er trotz Ablehnung eine Kopie an und speichert. Eine Exception bricht den Ablauf ab, bevor etwas gespeichert wird. An der Grenze zur UI genügt dagegen ein `Result`, weil die UI nur anzeigt und keinen Zustand ändert.

## Konsequenzen

- Die UI zeigt nur an, was im `Result` steht.
- Unit-Tests prüfen Ablehnungen direkt an der Exception und am unveränderten Zustand.
- Jeder Use Case braucht die Übersetzung von Exceptions in Meldungen. Die Meldungstexte stehen damit an einer Stelle je Use Case.
