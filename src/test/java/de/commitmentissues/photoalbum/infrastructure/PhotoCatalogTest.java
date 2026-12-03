package de.commitmentissues.photoalbum.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import de.commitmentissues.photoalbum.application.EditPhotoTextsUseCase;
import de.commitmentissues.photoalbum.application.PhotoSummary;
import de.commitmentissues.photoalbum.application.Result;
import de.commitmentissues.photoalbum.application.StorageException;
import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.AlbumId;
import de.commitmentissues.photoalbum.domain.Photo;
import de.commitmentissues.photoalbum.domain.PhotoId;
import de.commitmentissues.photoalbum.domain.Trash;
import de.commitmentissues.photoalbum.domain.TrashEntry;

/**
 * Das Fotoverzeichnis {@code photos.json} (ADR-004): Albumdateien und Papierkorb verweisen nur noch auf Foto-IDs,
 * und Dateien von {@code v1.0.0} bleiben lesbar (NFA-02, Risiko R-1 in CHANGE_REQUEST.md).
 */
class PhotoCatalogTest {

    @TempDir
    Path dataDirectory;

    @Test
    @DisplayName("ADR-004: Die Albumdatei enthält nur Foto-IDs, Texte und Tags stehen in photos.json")
    void storesPhotosOnceInCatalog() throws IOException {
        Album album = new Album("Urlaub");
        Photo strand = Photo.restore(PhotoId.newId(), "hash-strand", "Am Strand", "", List.of("meer"));
        album.addPhoto(strand);

        new FileAlbumRepository(dataDirectory).save(album);

        String albumFile = read("albums/" + album.getId().value() + ".json");
        assertTrue(albumFile.contains("\"photoIds\""));
        assertFalse(albumFile.contains("Am Strand"));
        String catalog = read("photos.json");
        assertTrue(catalog.contains("Am Strand"));
        assertTrue(catalog.contains("\"meer\""));
    }

    @Test
    @DisplayName("AK-11.2, NFA-02: Ändert ein Album die Texte eines geteilten Fotos, zeigt das andere sie nach einem Neustart")
    void sharesTextsBetweenAlbums() {
        PhotoId id = PhotoId.newId();
        Album urlaub = albumWith("Urlaub", Photo.restore(id, "hash-strand", "alt", "", List.of()));
        Album familie = albumWith("Familie", Photo.restore(id, "hash-strand", "alt", "", List.of()));
        FileAlbumRepository repository = new FileAlbumRepository(dataDirectory);
        repository.save(urlaub);
        repository.save(familie);
        Photo inFamilie = familie.getPhotos().get(0);
        inFamilie.changeTitle("neu");
        inFamilie.changeTags(List.of("Strand"));
        repository.save(familie);

        Album reloaded = new FileAlbumRepository(dataDirectory).findById(urlaub.getId()).orElseThrow();

        assertEquals("neu", reloaded.getPhotos().get(0).getTitle());
        assertEquals(List.of("strand"), reloaded.getPhotos().get(0).getTags());
    }

    @Test
    @DisplayName("NFA-02, R-1: Eine Albumdatei von v1.0.0 mit eingebetteten Fotos wird gelesen und beim Speichern umgestellt")
    @Tag("normalfall")
    void migratesAlbumFileOfVersionOne() throws IOException {
        AlbumId albumId = AlbumId.newId();
        UUID photoId = UUID.randomUUID();
        write("albums/" + albumId.value() + ".json", """
                {"id": "%s", "name": "Urlaub",
                 "photos": [{"id": "%s", "contentHash": "hash-strand", "title": "Am Strand", "description": "Tag 1"}]}
                """.formatted(albumId.value(), photoId));
        FileAlbumRepository repository = new FileAlbumRepository(dataDirectory);

        Album legacy = repository.findById(albumId).orElseThrow();
        repository.save(legacy);
        Album migrated = new FileAlbumRepository(dataDirectory).findById(albumId).orElseThrow();

        Photo photo = migrated.getPhotos().get(0);
        assertEquals(new PhotoId(photoId), photo.getId());
        assertEquals("Am Strand", photo.getTitle());
        assertEquals("Tag 1", photo.getDescription());
        assertEquals(List.of(), photo.getTags());
        assertTrue(read("albums/" + albumId.value() + ".json").contains("\"photoIds\""));
    }

    @Test
    @DisplayName("NFA-02, R-1: Ein Papierkorb von v1.0.0 mit eingebetteten Fotos bleibt lesbar")
    void readsTrashFileOfVersionOne() throws IOException {
        UUID photoId = UUID.randomUUID();
        write("trash.json", """
                {"entries": [{"id": "%s", "deletedAt": "2026-11-20T10:00:00Z", "originAlbumId": "%s",
                  "originAlbumName": "Urlaub", "album": false,
                  "photos": [{"id": "%s", "contentHash": "hash-strand", "title": "Am Strand", "description": ""}]}]}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), photoId));

        TrashEntry entry = new FileTrashRepository(dataDirectory).load().getEntries().get(0);

        assertEquals(new PhotoId(photoId), entry.getPhotos().get(0).getId());
        assertEquals("Am Strand", entry.getPhotos().get(0).getTitle());
    }

    @Test
    @DisplayName("ADR-004: Der Papierkorb überschreibt keine neueren Texte aus einem Album")
    void trashDoesNotOverwriteNewerTexts() {
        PhotoId id = PhotoId.newId();
        Album alt = albumWith("Alt", Photo.restore(id, "hash-strand", "alt", "", List.of()));
        Trash trash = new Trash(List.of());
        trash.moveAlbum(alt, Instant.parse("2026-11-28T10:00:00Z"));
        Album familie = albumWith("Familie", Photo.restore(id, "hash-strand", "neu", "", List.of()));
        new FileAlbumRepository(dataDirectory).save(familie);

        new FileTrashRepository(dataDirectory).save(trash);

        Photo inTrash = new FileTrashRepository(dataDirectory).load().getEntries().get(0).getPhotos().get(0);
        assertEquals("neu", inTrash.getTitle());
    }

    @Test
    @DisplayName("SR-01: Löscht die App eine Kopie, entfernt sie auch Texte und Tags aus photos.json")
    void deletingCopyRemovesCatalogEntry() throws IOException {
        Photo strand = Photo.restore(PhotoId.newId(), "hash-strand", "Am Strand", "", List.of("meer"));
        new FileAlbumRepository(dataDirectory).save(albumWith("Urlaub", strand));

        new FilePhotoStorage(dataDirectory).delete(strand.getId());

        assertFalse(read("photos.json").contains("Am Strand"));
    }

    @Test
    @DisplayName("AK-02.3: Fehlt ein verwiesenes Foto in photos.json, ist die Albumdatei nicht lesbar")
    @Tag("fehlerfall")
    void reportsMissingCatalogEntry() throws IOException {
        AlbumId albumId = AlbumId.newId();
        write("albums/" + albumId.value() + ".json", """
                {"id": "%s", "name": "Urlaub", "photoIds": ["%s"]}
                """.formatted(albumId.value(), UUID.randomUUID()));

        assertThrows(StorageException.class, () -> new FileAlbumRepository(dataDirectory).findAll());
    }

    @Test
    @DisplayName("AK-N02.2: Eine unlesbare photos.json wird als Fehler gemeldet statt als leeres Verzeichnis")
    @Tag("fehlerfall")
    void reportsUnreadableCatalog() throws IOException {
        new FileAlbumRepository(dataDirectory).save(new Album("Urlaub"));
        new FileTrashRepository(dataDirectory).save(new Trash(List.of()));
        write("photos.json", "{ kaputt");

        assertThrows(StorageException.class, () -> new FileAlbumRepository(dataDirectory).findAll());
        assertThrows(StorageException.class, () -> new FileTrashRepository(dataDirectory).load());
    }

    @Test
    @DisplayName("NFA-01: Scheitert photos.json beim Ändern des Titels, ist nach einem Neustart der alte Titel gespeichert")
    @Tag("fehlerfall")
    void failedTextChangeLeavesTitleUnchanged() throws IOException {
        Album album = albumWith("Urlaub", Photo.restore(PhotoId.newId(), "hash-strand", "alt", "", List.of()));
        new FileAlbumRepository(dataDirectory).save(album);
        Files.createDirectory(dataDirectory.resolve("photos.json.tmp"));

        Result<PhotoSummary> result = new EditPhotoTextsUseCase(new FileAlbumRepository(dataDirectory))
                .execute(album.getId().value(), album.getPhotos().get(0).getId().value(), "neu", "");

        assertFalse(result.isSuccess());
        Album reloaded = new FileAlbumRepository(dataDirectory).findById(album.getId()).orElseThrow();
        assertEquals("alt", reloaded.getPhotos().get(0).getTitle());
    }

    @Test
    @DisplayName("NFA-01: Ändern von Texten schreibt die unveränderte Albumdatei nicht neu und meldet daher keinen falschen Fehler")
    void textChangeDoesNotRewriteAlbumFile() throws IOException {
        Album album = albumWith("Urlaub", Photo.restore(PhotoId.newId(), "hash-strand", "alt", "", List.of()));
        new FileAlbumRepository(dataDirectory).save(album);
        Files.createDirectory(dataDirectory.resolve("albums/" + album.getId().value() + ".json.tmp"));

        Result<PhotoSummary> result = new EditPhotoTextsUseCase(new FileAlbumRepository(dataDirectory))
                .execute(album.getId().value(), album.getPhotos().get(0).getId().value(), "neu", "");

        assertTrue(result.isSuccess());
        Album reloaded = new FileAlbumRepository(dataDirectory).findById(album.getId()).orElseThrow();
        assertEquals("neu", reloaded.getPhotos().get(0).getTitle());
    }

    private static Album albumWith(String name, Photo photo) {
        Album album = new Album(name);
        album.addPhoto(photo);
        return album;
    }

    private String read(String relative) throws IOException {
        return Files.readString(dataDirectory.resolve(relative), StandardCharsets.UTF_8);
    }

    private void write(String relative, String content) throws IOException {
        Path file = dataDirectory.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
