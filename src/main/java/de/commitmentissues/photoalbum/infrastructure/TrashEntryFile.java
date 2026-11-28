package de.commitmentissues.photoalbum.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import de.commitmentissues.photoalbum.domain.AlbumId;
import de.commitmentissues.photoalbum.domain.TrashEntry;
import de.commitmentissues.photoalbum.domain.TrashEntryId;

/**
 * Ein Eintrag in {@code trash.json}. Der Löschzeitpunkt steht als ISO-8601-Text in der Datei,
 * etwa {@code 2026-11-14T12:00:00Z}. Die Fotos stehen als IDs in {@code photoIds} und selbst in
 * {@code photos.json} (ADR-004); Einträge von {@code v1.0.0} enthalten vollständige Fotos in {@code photos}.
 */
record TrashEntryFile(String id, String deletedAt, String originAlbumId, String originAlbumName,
        Boolean album, List<String> photoIds, List<PhotoFile> photos) {

    static TrashEntryFile of(TrashEntry entry) {
        return new TrashEntryFile(entry.getId().value().toString(), entry.getDeletedAt().toString(),
                entry.getOriginAlbumId().value().toString(), entry.getOriginAlbumName(), entry.isAlbum(),
                entry.getPhotos().stream().map(photo -> photo.getId().value().toString()).toList(), null);
    }

    TrashEntry toEntry(Map<String, PhotoFile> catalog) {
        if (id == null || deletedAt == null || originAlbumId == null || originAlbumName == null || album == null) {
            throw new IllegalArgumentException("Ein Papierkorbeintrag ist unvollständig.");
        }
        return TrashEntry.restore(new TrashEntryId(UUID.fromString(id)), Instant.parse(deletedAt),
                new AlbumId(UUID.fromString(originAlbumId)), originAlbumName, album,
                photoIds != null ? PhotoCatalog.resolve(photoIds, catalog) : PhotoFile.toPhotos(photos));
    }
}
