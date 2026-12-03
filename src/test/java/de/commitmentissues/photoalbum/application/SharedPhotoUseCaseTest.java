package de.commitmentissues.photoalbum.application;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.Photo;
import de.commitmentissues.photoalbum.domain.PhotoId;
import de.commitmentissues.photoalbum.domain.Trash;

/**
 * Ein Foto in mehreren Alben (CR-1.1, CR-1.2): Verknüpfen beim Import (FA-11), Entfernen aus einem von mehreren
 * Alben (AK-11.3) und endgültiges Löschen einer Kachel mit geteiltem Foto.
 */
class SharedPhotoUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-11-28T12:00:00Z");
    private static final byte[] BYTES = {1};

    private final InMemoryAlbumRepository albums = new InMemoryAlbumRepository();
    private final InMemoryTrashRepository trash = new InMemoryTrashRepository();
    private final InMemoryPhotoStorage storage = new InMemoryPhotoStorage();
    private final FakeImageHasher hasher = new FakeImageHasher();
    private final AddPhotoUseCase addPhoto = new AddPhotoUseCase(albums, hasher, storage);
    private final RemovePhotoUseCase removePhoto =
            new RemovePhotoUseCase(albums, trash, Clock.fixed(NOW, ZoneOffset.UTC));
    private final Path copyOfStrand = Path.of("kopie.png");

    @Test
    @DisplayName("AK-11.1: Eine bytegleiche Datei wird mit dem Foto aus dem anderen Album verknüpft, ohne zweite Kopie")
    @Tag("normalfall")
    void linksByteIdenticalPhotoFromOtherAlbum() {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        Album familie = savedAlbumWithStoredPhotos("Familie");
        hasher.returns(copyOfStrand, "hash-strand");

        Result<PhotoSummary> result = addPhoto.execute(familie.getId().value(), copyOfStrand);

        assertTrue(result.isSuccess());
        PhotoId strand = urlaub.getPhotos().get(0).getId();
        assertEquals(strand.value(), result.getValue().id());
        assertEquals(List.of(strand), photoIdsOf(familie));
        assertEquals(List.of(strand), photoIdsOf(urlaub));
        assertEquals(Set.of(strand), storage.storedIds());
    }

    @Test
    @DisplayName("AK-11.5: Ein volles Album lehnt auch ein verknüpftes Foto ab, beide Alben bleiben unverändert")
    @Tag("grenzfall")
    void rejectsLinkIntoFullAlbum() {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        String[] hundred = new String[Album.MAX_PHOTOS];
        for (int i = 0; i < hundred.length; i++) {
            hundred[i] = "hash-" + i;
        }
        Album familie = savedAlbumWithStoredPhotos("Familie", hundred);
        hasher.returns(copyOfStrand, "hash-strand");

        Result<PhotoSummary> result = addPhoto.execute(familie.getId().value(), copyOfStrand);

        assertEquals("Das Album ist voll (maximal 100 Fotos).", result.getMessage());
        assertEquals(Album.MAX_PHOTOS, photoIdsOf(familie).size());
        assertEquals(List.of(urlaub.getPhotos().get(0).getId()), photoIdsOf(urlaub));
        assertEquals(Album.MAX_PHOTOS + 1, storage.storedIds().size());
    }

    @Test
    @DisplayName("AK-11.6: Liegt das bytegleiche Foto nur im Papierkorb, entsteht ein neues Foto mit eigener Kopie")
    @Tag("normalfall")
    void createsNewPhotoWhenTwinIsOnlyInTrash() {
        Album alt = savedAlbumWithStoredPhotos("Alt", "hash-strand");
        Trash content = new Trash(List.of());
        content.moveAlbum(alt, NOW);
        trash.save(content);
        albums.delete(alt.getId());
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub");
        hasher.returns(copyOfStrand, "hash-strand");

        Result<PhotoSummary> result = addPhoto.execute(urlaub.getId().value(), copyOfStrand);

        assertTrue(result.isSuccess());
        PhotoId inTrash = alt.getPhotos().get(0).getId();
        PhotoId added = new PhotoId(result.getValue().id());
        assertFalse(added.equals(inTrash));
        assertEquals(Set.of(inTrash, added), storage.storedIds());
        assertEquals(1, trash.entries().size());
    }

    @Test
    @DisplayName("FA-11, ADR-002: Scheitert beim Verknüpfen das Album, bleibt die vorhandene Kopie erhalten")
    @Tag("fehlerfall")
    void keepsSharedCopyWhenLinkCannotBeSaved() {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        Album familie = savedAlbumWithStoredPhotos("Familie");
        hasher.returns(copyOfStrand, "hash-strand");
        albums.failOnSave = true;

        Result<PhotoSummary> result = addPhoto.execute(familie.getId().value(), copyOfStrand);

        assertEquals("Das Foto konnte nicht gespeichert werden.", result.getMessage());
        albums.failOnSave = false;
        assertEquals(List.of(), photoIdsOf(familie));
        assertEquals(Set.of(urlaub.getPhotos().get(0).getId()), storage.storedIds());
    }

    @Test
    @DisplayName("AK-11.3: Entfernen aus einem von zwei Alben ändert das andere nicht und legt keinen Eintrag an")
    @Tag("normalfall")
    void removesSharedPhotoOnlyFromOneAlbum() {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        Photo strand = urlaub.getPhotos().get(0);
        Album familie = savedAlbumWith("Familie", strand);

        Result<PhotoRemoval> result = removePhoto.execute(urlaub.getId().value(), strand.getId().value());

        assertTrue(result.isSuccess());
        assertFalse(result.getValue().movedToTrash());
        assertEquals(List.of(), photoIdsOf(urlaub));
        assertEquals(List.of(strand.getId()), photoIdsOf(familie));
        assertEquals(List.of(), trash.entries());
        assertEquals(Set.of(strand.getId()), storage.storedIds());
    }

    @Test
    @DisplayName("AK-11.4: Aus dem letzten Album kommt das Foto in den Papierkorb")
    @Tag("normalfall")
    void movesPhotoToTrashFromLastAlbum() {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        Photo strand = urlaub.getPhotos().get(0);

        Result<PhotoRemoval> result = removePhoto.execute(urlaub.getId().value(), strand.getId().value());

        assertTrue(result.getValue().movedToTrash());
        assertEquals(1, trash.entries().size());
        assertEquals(strand.getId(), trash.entries().get(0).getPhotos().get(0).getId());
    }

    @Test
    @DisplayName("CR-1.2, NFA-01: Scheitert das Speichern, bleibt das geteilte Foto in beiden Alben")
    @Tag("fehlerfall")
    void keepsSharedPhotoWhenRemovalCannotBeSaved() {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        Photo strand = urlaub.getPhotos().get(0);
        Album familie = savedAlbumWith("Familie", strand);
        albums.failOnSave = true;

        Result<PhotoRemoval> result = removePhoto.execute(urlaub.getId().value(), strand.getId().value());

        assertEquals("Das Foto konnte nicht aus dem Album entfernt werden.", result.getMessage());
        albums.failOnSave = false;
        assertEquals(List.of(strand.getId()), photoIdsOf(urlaub));
        assertEquals(List.of(strand.getId()), photoIdsOf(familie));
        assertEquals(List.of(), trash.entries());
    }

    @Test
    @DisplayName("CR-1.2, AK-SR01.1: Endgültiges Löschen einer Kachel lässt die Kopie eines geteilten Fotos stehen")
    @Tag("normalfall")
    void deletingTileKeepsCopyOfSharedPhoto() {
        Album alt = savedAlbumWithStoredPhotos("Alt", "hash-strand", "hash-berg");
        Photo strand = alt.getPhotos().get(0);
        PhotoId berg = alt.getPhotos().get(1).getId();
        savedAlbumWith("Familie", strand);
        Trash content = new Trash(List.of());
        content.moveAlbum(alt, NOW);
        trash.save(content);
        albums.delete(alt.getId());

        Result<Void> result = new DeletePermanentlyUseCase(trash, albums, storage)
                .execute(trash.entries().get(0).getId().value());

        assertTrue(result.isSuccess());
        assertEquals(List.of(), trash.entries());
        assertEquals(Set.of(strand.getId()), storage.storedIds());
        assertFalse(storage.storedIds().contains(berg));
    }

    @Test
    @DisplayName("ADR-002: Sind die anderen Alben nicht lesbar, legt der Import ein neues Foto mit eigener Kopie an")
    @Tag("fehlerfall")
    void createsOwnCopyWhenOtherAlbumsAreUnreadable() {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        Album familie = savedAlbumWithStoredPhotos("Familie");
        hasher.returns(copyOfStrand, "hash-strand");
        albums.failOnFindAll = true;

        Result<PhotoSummary> result = addPhoto.execute(familie.getId().value(), copyOfStrand);

        assertTrue(result.isSuccess());
        albums.failOnFindAll = false;
        PhotoId strand = urlaub.getPhotos().get(0).getId();
        PhotoId added = new PhotoId(result.getValue().id());
        assertFalse(added.equals(strand));
        assertEquals(Set.of(strand, added), storage.storedIds());
    }

    @Test
    @DisplayName("A-11: Sind die anderen Alben nicht lesbar, kommt ein geteiltes Foto in den Papierkorb; der Start nimmt es wieder heraus")
    @Tag("fehlerfall")
    void fallsBackToTrashAndStartupCleanupRemovesEntry() {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        Photo strand = urlaub.getPhotos().get(0);
        Album familie = savedAlbumWith("Familie", strand);
        albums.failOnFindAll = true;

        Result<PhotoRemoval> result = removePhoto.execute(urlaub.getId().value(), strand.getId().value());

        assertTrue(result.getValue().movedToTrash());
        assertEquals(1, trash.entries().size());
        albums.failOnFindAll = false;
        new StartupCleanupUseCase(albums, trash, storage).execute(NOW);
        assertEquals(List.of(), trash.entries());
        assertEquals(List.of(strand.getId()), photoIdsOf(familie));
        assertEquals(Set.of(strand.getId()), storage.storedIds());
    }

    @Test
    @DisplayName("R-2, AK-SR01.1: Endgültiges Löschen einer von zwei Kacheln lässt die Kopie des geteilten Fotos für die andere stehen")
    @Tag("fehlerfall")
    void deletingOneOfTwoTilesKeepsSharedCopy() {
        PhotoId strand = twoTilesSharingOnePhoto(NOW, NOW);

        Result<Void> result = new DeletePermanentlyUseCase(trash, albums, storage)
                .execute(trash.entries().get(0).getId().value());

        assertTrue(result.isSuccess());
        assertEquals(1, trash.entries().size());
        assertEquals(List.of(strand), trash.entries().get(0).getPhotos().stream().map(Photo::getId).toList());
        assertEquals(Set.of(strand), storage.storedIds());
    }

    @Test
    @DisplayName("R-2, A-10: Läuft eine von zwei Kacheln ab, bleibt die Kopie des geteilten Fotos für die andere")
    @Tag("grenzfall")
    void expiringOneOfTwoTilesKeepsSharedCopy() {
        Instant older = NOW.minus(java.time.Duration.ofHours(30 * 24));
        PhotoId strand = twoTilesSharingOnePhoto(older, NOW);

        new StartupCleanupUseCase(albums, trash, storage).execute(NOW);

        assertEquals(1, trash.entries().size());
        assertEquals(NOW, trash.entries().get(0).getDeletedAt());
        assertEquals(Set.of(strand), storage.storedIds());
    }

    /**
     * Legt dasselbe Foto in zwei Alben und verschiebt beide Alben in den Papierkorb, zu den angegebenen Zeitpunkten.
     */
    private PhotoId twoTilesSharingOnePhoto(Instant firstDeletedAt, Instant secondDeletedAt) {
        Album urlaub = savedAlbumWithStoredPhotos("Urlaub", "hash-strand");
        Photo strand = urlaub.getPhotos().get(0);
        Album familie = savedAlbumWith("Familie", strand);
        Trash content = new Trash(List.of());
        content.moveAlbum(urlaub, firstDeletedAt);
        content.moveAlbum(familie, secondDeletedAt);
        trash.save(content);
        albums.delete(urlaub.getId());
        albums.delete(familie.getId());
        return strand.getId();
    }

    private Album savedAlbumWithStoredPhotos(String name, String... hashes) {
        Album album = new Album(name);
        for (String hash : hashes) {
            album.addPhoto(new Photo(hash));
        }
        albums.save(album);
        album.getPhotos().forEach(photo -> storage.put(photo.getId(), BYTES));
        return album;
    }

    private Album savedAlbumWith(String name, Photo photo) {
        Album album = new Album(name);
        album.addPhoto(Photo.restore(photo.getId(), photo.getContentHash()));
        albums.save(album);
        return album;
    }

    private List<PhotoId> photoIdsOf(Album album) {
        return albums.findById(album.getId()).orElseThrow().getPhotos().stream().map(Photo::getId).toList();
    }
}
