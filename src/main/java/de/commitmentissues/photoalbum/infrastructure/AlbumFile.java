package de.commitmentissues.photoalbum.infrastructure;

import java.util.List;

import de.commitmentissues.photoalbum.domain.Album;

/**
 * Inhalt einer Albumdatei. Nur Gson arbeitet mit dieser Klasse (ADR-003). Seit ADR-004 stehen nur die
 * Foto-IDs in {@code photoIds}; die Fotos selbst stehen in {@code photos.json}. Dateien von {@code v1.0.0}
 * enthalten stattdessen vollständige Fotos in {@code photos}, ganz alte Dateien keines der beiden Felder.
 */
record AlbumFile(String id, String name, List<String> photoIds, List<PhotoFile> photos) {

    static AlbumFile of(Album album) {
        List<String> photoIds = album.getPhotos().stream().map(photo -> photo.getId().value().toString()).toList();
        return new AlbumFile(album.getId().value().toString(), album.getName(), photoIds, null);
    }
}
