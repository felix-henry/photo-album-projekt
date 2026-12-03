package de.commitmentissues.photoalbum.application;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.Photo;

/**
 * Tags setzen (FA-12) und nach einem Tag filtern (FA-13), CR-1.3 und CR-1.4.
 */
class EditPhotoTagsUseCaseTest {

    private final InMemoryAlbumRepository albums = new InMemoryAlbumRepository();
    private final EditPhotoTagsUseCase editTags = new EditPhotoTagsUseCase(albums);
    private final OpenAlbumUseCase openAlbum = new OpenAlbumUseCase(albums);
    private final Album urlaub = albumWith("hash-1", "hash-2", "hash-3", "hash-4", "hash-5");

    @Test
    @DisplayName("AK-12.1: Gespeicherte Tags sind nach dem erneuten Öffnen in Kleinbuchstaben abrufbar")
    @Tag("normalfall")
    void savesTags() {
        Result<PhotoSummary> result = editTags.execute(urlaub.getId().value(), photoId(0), List.of(" Meer ", "Sommer"));

        assertTrue(result.isSuccess());
        assertEquals(List.of("meer", "sommer"), openedPhotos("").get(0).tags());
    }

    @Test
    @DisplayName("AK-12.2: Sechs Tags werden mit Meldung abgelehnt, die gespeicherten Tags bleiben")
    @Tag("fehlerfall")
    void rejectsSixTags() {
        editTags.execute(urlaub.getId().value(), photoId(0), List.of("meer"));

        Result<PhotoSummary> result = editTags.execute(urlaub.getId().value(), photoId(0),
                List.of("a", "b", "c", "d", "e", "f"));

        assertEquals("Ein Foto darf höchstens 5 Tags haben.", result.getMessage());
        assertEquals(List.of("meer"), openedPhotos("").get(0).tags());
    }

    @Test
    @DisplayName("AK-12.3: Ein doppelter Tag wird mit Meldung abgelehnt")
    @Tag("fehlerfall")
    void rejectsDuplicateTag() {
        Result<PhotoSummary> result = editTags.execute(urlaub.getId().value(), photoId(0), List.of("Meer", "MEER"));

        assertEquals("Jeder Tag darf bei einem Foto nur einmal vorkommen.", result.getMessage());
        assertEquals(List.of(), openedPhotos("").get(0).tags());
    }

    @Test
    @DisplayName("AK-12.4: Ein leerer Tag wird mit Meldung abgelehnt")
    @Tag("grenzfall")
    void rejectsEmptyTag() {
        Result<PhotoSummary> result = editTags.execute(urlaub.getId().value(), photoId(0), List.of("meer", " "));

        assertEquals("Ein Tag darf nicht leer sein.", result.getMessage());
        assertEquals(List.of(), openedPhotos("").get(0).tags());
    }

    @Test
    @DisplayName("AK-12.4: Ein Tag mit 21 Zeichen wird mit Meldung abgelehnt")
    @Tag("grenzfall")
    void rejectsTooLongTag() {
        Result<PhotoSummary> result = editTags.execute(urlaub.getId().value(), photoId(0), List.of("a".repeat(21)));

        assertEquals("Ein Tag darf höchstens 20 Zeichen lang sein.", result.getMessage());
        assertEquals(List.of(), openedPhotos("").get(0).tags());
    }

    @Test
    @DisplayName("Ein unbekanntes Album wird mit Meldung abgelehnt")
    void reportsUnknownAlbum() {
        Result<PhotoSummary> result = editTags.execute(UUID.randomUUID(), photoId(0), List.of("meer"));

        assertEquals("Das Album wurde nicht gefunden.", result.getMessage());
    }

    @Test
    @DisplayName("ADR-002: Bei einem Speicherfehler bleiben die gespeicherten Tags unverändert")
    @Tag("fehlerfall")
    void reportsSaveFailure() {
        albums.failOnSave = true;

        Result<PhotoSummary> result = editTags.execute(urlaub.getId().value(), photoId(0), List.of("meer"));

        assertEquals("Die Tags konnten nicht gespeichert werden.", result.getMessage());
        albums.failOnSave = false;
        assertEquals(List.of(), openedPhotos("").get(0).tags());
    }

    @Test
    @DisplayName("Ein unbekanntes Foto wird mit Meldung abgelehnt")
    void reportsUnknownPhoto() {
        Result<PhotoSummary> result = editTags.execute(urlaub.getId().value(), UUID.randomUUID(), List.of("meer"));

        assertEquals("Das Foto wurde nicht gefunden.", result.getMessage());
    }

    @Test
    @DisplayName("AK-13.1: Der Filter zeigt unabhängig von der Schreibweise nur die Treffer, hier 2 von 5")
    @Tag("normalfall")
    void filtersByTagIgnoringCase() {
        editTags.execute(urlaub.getId().value(), photoId(1), List.of("meer"));
        editTags.execute(urlaub.getId().value(), photoId(3), List.of("sommer", "meer"));

        List<PhotoSummary> hits = openedPhotos(" Meer ");

        assertEquals(List.of(photoId(1), photoId(3)), hits.stream().map(PhotoSummary::id).toList());
    }

    @Test
    @DisplayName("AK-13.2: Ohne Treffer zeigt der Filter keine Fotos, die Trefferzahl ist 0")
    @Tag("grenzfall")
    void showsNoPhotosWithoutHit() {
        editTags.execute(urlaub.getId().value(), photoId(0), List.of("meer"));

        assertEquals(List.of(), openedPhotos("berg"));
    }

    @Test
    @DisplayName("FA-13: Ein leerer Filter zeigt alle Fotos")
    void showsAllPhotosWithEmptyFilter() {
        assertEquals(5, openedPhotos("  ").size());
    }

    private List<PhotoSummary> openedPhotos(String tag) {
        return openAlbum.execute(urlaub.getId().value(), tag).getValue().photos();
    }

    private UUID photoId(int index) {
        return urlaub.getPhotos().get(index).getId().value();
    }

    private Album albumWith(String... hashes) {
        Album album = new Album("Urlaub");
        for (String hash : hashes) {
            album.addPhoto(new Photo(hash));
        }
        albums.save(album);
        return album;
    }
}
