package de.commitmentissues.photoalbum.infrastructure;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import de.commitmentissues.photoalbum.domain.Photo;
import de.commitmentissues.photoalbum.domain.PhotoId;

/**
 * Ein Foto im Fotoverzeichnis {@code photos.json} (ADR-004) oder, in Dateien von {@code v1.0.0}, innerhalb einer
 * Album- oder Papierkorbdatei. Die App-Kopie liegt unter derselben ID (ADR-001). Ältere Dateien haben kein
 * {@code title}, keine {@code description} oder keine {@code tags}; Gson liefert dann {@code null}.
 */
record PhotoFile(String id, String contentHash, String title, String description, List<String> tags) {

    static PhotoFile of(Photo photo) {
        return new PhotoFile(photo.getId().value().toString(), photo.getContentHash(),
                photo.getTitle(), photo.getDescription(), photo.getTags());
    }

    /**
     * Wandelt gespeicherte Fotos zurück. Eine fehlende Liste bedeutet keine Fotos, fehlende Texte gelten
     * als leer, fehlende Tags als keine Tags. Fehlen ID oder Inhaltshash, ist die Datei nicht lesbar.
     */
    static List<Photo> toPhotos(List<PhotoFile> files) {
        if (files == null) {
            return List.of();
        }
        List<Photo> photos = new ArrayList<>();
        for (PhotoFile file : files) {
            if (file == null || file.id() == null || file.contentHash() == null) {
                throw new IllegalArgumentException("Ein gespeichertes Foto ist unvollständig.");
            }
            photos.add(Photo.restore(new PhotoId(UUID.fromString(file.id())), file.contentHash(),
                    textOrEmpty(file.title()), textOrEmpty(file.description()),
                    file.tags() == null ? List.of() : file.tags()));
        }
        return photos;
    }

    private static String textOrEmpty(String text) {
        return text == null ? "" : text;
    }
}
