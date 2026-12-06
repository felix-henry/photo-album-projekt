package de.commitmentissues.photoalbum.integration;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import de.commitmentissues.photoalbum.application.AddPhotoUseCase;
import de.commitmentissues.photoalbum.application.AlbumDetails;
import de.commitmentissues.photoalbum.application.AlbumSummary;
import de.commitmentissues.photoalbum.application.CreateAlbumUseCase;
import de.commitmentissues.photoalbum.application.DeleteAlbumUseCase;
import de.commitmentissues.photoalbum.application.DeletePermanentlyUseCase;
import de.commitmentissues.photoalbum.application.EditPhotoTagsUseCase;
import de.commitmentissues.photoalbum.application.EditPhotoTextsUseCase;
import de.commitmentissues.photoalbum.application.LoadPhotoUseCase;
import de.commitmentissues.photoalbum.application.OpenAlbumUseCase;
import de.commitmentissues.photoalbum.application.PhotoSummary;
import de.commitmentissues.photoalbum.application.RemovePhotoUseCase;
import de.commitmentissues.photoalbum.application.RenameAlbumUseCase;
import de.commitmentissues.photoalbum.application.RestoreTrashEntryUseCase;
import de.commitmentissues.photoalbum.application.StartupCleanupUseCase;
import de.commitmentissues.photoalbum.application.Result;
import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.AlbumId;
import de.commitmentissues.photoalbum.domain.Photo;
import de.commitmentissues.photoalbum.domain.PhotoId;
import de.commitmentissues.photoalbum.domain.TrashEntry;
import de.commitmentissues.photoalbum.infrastructure.FileAlbumRepository;
import de.commitmentissues.photoalbum.infrastructure.FilePhotoStorage;
import de.commitmentissues.photoalbum.infrastructure.FileTrashRepository;
import de.commitmentissues.photoalbum.infrastructure.Sha256ImageHasher;

/**
 * Integrationstests: Use Cases mit den echten Dateiadaptern in einem temporären Datenordner.
 * Ein „Neustart“ heißt, dass neue Adapter-Objekte die Daten von der Platte lesen.
 */
@Tag("integration")
class PersistenceIntegrationTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-18T10:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dataDirectory;

    @TempDir
    Path pictures;

    @Test
    @DisplayName("AK-06.1, NFA-02: Ein bytegleiches Bild wird auch nach einem Neustart als Duplikat erkannt, das vorhandene Foto bleibt unverändert")
    void duplicateIsDetectedAfterRestart() throws IOException {
        UUID albumId = new CreateAlbumUseCase(new FileAlbumRepository(dataDirectory)).execute("Urlaub").getValue().id();
        Path original = writePng("strand.png");
        UUID photoId = addPhotoUseCase().execute(albumId, original).getValue().id();
        new EditPhotoTextsUseCase(new FileAlbumRepository(dataDirectory))
                .execute(albumId, photoId, "Strand am Morgen", "Erster Urlaubstag");
        Path renamedCopy = Files.copy(original, pictures.resolve("kopie.jpg"));

        Result<PhotoSummary> result = addPhotoUseCase().execute(albumId, renamedCopy);

        assertEquals("Dieses Bild befindet sich schon in diesem Album", result.getMessage());
        assertEquals(List.of(new PhotoSummary(photoId, "Strand am Morgen", "Erster Urlaubstag", List.of())),
                openAlbum(albumId).photos());
        assertEquals(1, new FilePhotoStorage(dataDirectory).ids().size());
    }

    @Test
    @DisplayName("AK-04.3, NFA-02: Ein gelöschtes Album lässt sich nach einem Neustart mit Name und Bild wiederherstellen")
    void deletedAlbumIsRestoredAfterRestart() throws IOException {
        UUID albumId = new CreateAlbumUseCase(new FileAlbumRepository(dataDirectory)).execute("Urlaub").getValue().id();
        Path original = writePng("strand.png");
        UUID photoId = addPhotoUseCase().execute(albumId, original).getValue().id();
        new DeleteAlbumUseCase(new FileAlbumRepository(dataDirectory), new FileTrashRepository(dataDirectory), CLOCK)
                .execute(albumId);
        TrashEntry tile = new FileTrashRepository(dataDirectory).load().getEntries().get(0);

        Result<AlbumSummary> result = new RestoreTrashEntryUseCase(new FileAlbumRepository(dataDirectory),
                new FileTrashRepository(dataDirectory), new FilePhotoStorage(dataDirectory), CLOCK)
                .execute(tile.getId().value());

        assertTrue(result.isSuccess());
        AlbumDetails restored = openAlbum(result.getValue().id());
        assertEquals("Urlaub", restored.name());
        assertEquals(List.of(photoId), restored.photos().stream().map(PhotoSummary::id).toList());
        assertArrayEquals(Files.readAllBytes(original),
                new LoadPhotoUseCase(new FilePhotoStorage(dataDirectory)).execute(photoId).getValue());
        assertEquals(List.of(), new FileTrashRepository(dataDirectory).load().getEntries());
    }

    @Test
    @DisplayName("NFA-02: Unsichtbare Namen und Tags aus Altdaten bleiben lesbar und lassen sich korrigieren")
    void keepsLegacyInvisibleNamesAndTagsEditable() {
        String oldName = "\u00A0";
        String oldTag = "\u200B";
        FileAlbumRepository albums = new FileAlbumRepository(dataDirectory);
        Photo photo = Photo.restore(PhotoId.newId(), "hash-strand", "", "", List.of(oldTag));
        Album legacy = Album.restore(AlbumId.newId(), oldName, List.of(photo));
        albums.save(legacy);
        UUID albumId = legacy.getId().value();
        UUID photoId = photo.getId().value();

        assertEquals(oldName, openAlbum(albumId).name());
        assertEquals(List.of(oldTag), openAlbum(albumId).photos().getFirst().tags());
        EditPhotoTagsUseCase editTags = new EditPhotoTagsUseCase(new FileAlbumRepository(dataDirectory));
        assertTrue(editTags.execute(albumId, photoId, List.of(oldTag, "Meer")).isSuccess());
        assertEquals(List.of(oldTag, "meer"), openAlbum(albumId).photos().getFirst().tags());

        RenameAlbumUseCase renameAlbum = new RenameAlbumUseCase(new FileAlbumRepository(dataDirectory));
        assertTrue(renameAlbum.execute(albumId, "Urlaub").isSuccess());
        assertTrue(editTags.execute(albumId, photoId, List.of("meer")).isSuccess());
        AlbumDetails corrected = openAlbum(albumId);
        assertEquals("Urlaub", corrected.name());
        assertEquals(List.of("meer"), corrected.photos().getFirst().tags());
    }

    @Test
    @DisplayName("AK-11.1, AK-11.3, NFA-02: Ein Bild in zwei Alben hat eine Kopie; aus einem entfernt, bleibt es nach einem Neustart im anderen")
    void sharedPhotoSurvivesRemovalFromOneAlbum() throws IOException {
        CreateAlbumUseCase createAlbum = new CreateAlbumUseCase(new FileAlbumRepository(dataDirectory));
        UUID urlaub = createAlbum.execute("Urlaub").getValue().id();
        UUID familie = createAlbum.execute("Familie").getValue().id();
        Path original = writePng("strand.png");
        UUID photoId = addPhotoUseCase().execute(urlaub, original).getValue().id();
        Path renamedCopy = Files.copy(original, pictures.resolve("kopie.jpg"));
        assertEquals(photoId, addPhotoUseCase().execute(familie, renamedCopy).getValue().id());

        new RemovePhotoUseCase(new FileAlbumRepository(dataDirectory), new FileTrashRepository(dataDirectory), CLOCK)
                .execute(urlaub, photoId);

        assertEquals(List.of(), openAlbum(urlaub).photos());
        assertEquals(List.of(photoId), openAlbum(familie).photos().stream().map(PhotoSummary::id).toList());
        assertEquals(1, new FilePhotoStorage(dataDirectory).ids().size());
        assertEquals(List.of(), new FileTrashRepository(dataDirectory).load().getEntries());
        assertArrayEquals(Files.readAllBytes(original),
                new LoadPhotoUseCase(new FilePhotoStorage(dataDirectory)).execute(photoId).getValue());
    }

    @Test
    @DisplayName("R-2, AK-SR01.1: Nach dem endgültigen Löschen einer von zwei Kacheln lässt sich die andere nach einem Neustart samt Bild wiederherstellen")
    void otherTileStaysRestorableAfterDeletingTile() throws IOException {
        SharedTiles tiles = twoTilesSharingOnePhoto(CLOCK, CLOCK);

        new DeletePermanentlyUseCase(new FileTrashRepository(dataDirectory), new FileAlbumRepository(dataDirectory),
                new FilePhotoStorage(dataDirectory)).execute(tiles.older().getId().value());

        assertRestorableWithImage(tiles, CLOCK);
    }

    @Test
    @DisplayName("R-2, A-10: Läuft eine von zwei Kacheln ab, lässt sich die andere nach einem Neustart samt Bild wiederherstellen")
    void otherTileStaysRestorableAfterTileExpires() throws IOException {
        Clock later = Clock.offset(CLOCK, java.time.Duration.ofHours(30 * 24));
        SharedTiles tiles = twoTilesSharingOnePhoto(CLOCK, Clock.offset(CLOCK, java.time.Duration.ofDays(10)));

        new StartupCleanupUseCase(new FileAlbumRepository(dataDirectory), new FileTrashRepository(dataDirectory),
                new FilePhotoStorage(dataDirectory)).execute(later.instant());

        assertEquals(1, new FileTrashRepository(dataDirectory).load().getEntries().size());
        assertRestorableWithImage(tiles, later);
    }

    private record SharedTiles(Path original, UUID photoId, TrashEntry older, TrashEntry younger) {
    }

    /**
     * Dieselbe Datei in „Urlaub“ und „Familie“, danach beide Alben zu den Zeitpunkten der beiden Uhren gelöscht.
     */
    private SharedTiles twoTilesSharingOnePhoto(Clock first, Clock second) throws IOException {
        CreateAlbumUseCase createAlbum = new CreateAlbumUseCase(new FileAlbumRepository(dataDirectory));
        UUID urlaub = createAlbum.execute("Urlaub").getValue().id();
        UUID familie = createAlbum.execute("Familie").getValue().id();
        Path original = writePng("strand.png");
        UUID photoId = addPhotoUseCase().execute(urlaub, original).getValue().id();
        addPhotoUseCase().execute(familie, Files.copy(original, pictures.resolve("kopie.jpg")));
        new DeleteAlbumUseCase(new FileAlbumRepository(dataDirectory), new FileTrashRepository(dataDirectory), first)
                .execute(urlaub);
        new DeleteAlbumUseCase(new FileAlbumRepository(dataDirectory), new FileTrashRepository(dataDirectory), second)
                .execute(familie);
        List<TrashEntry> entries = new FileTrashRepository(dataDirectory).load().getEntries();
        return new SharedTiles(original, photoId, entries.get(0), entries.get(1));
    }

    private void assertRestorableWithImage(SharedTiles tiles, Clock clock) throws IOException {
        Result<AlbumSummary> restored = new RestoreTrashEntryUseCase(new FileAlbumRepository(dataDirectory),
                new FileTrashRepository(dataDirectory), new FilePhotoStorage(dataDirectory), clock)
                .execute(tiles.younger().getId().value());

        assertTrue(restored.isSuccess());
        assertEquals("Familie", openAlbum(restored.getValue().id()).name());
        assertArrayEquals(Files.readAllBytes(tiles.original()),
                new LoadPhotoUseCase(new FilePhotoStorage(dataDirectory)).execute(tiles.photoId()).getValue());
    }

    private AddPhotoUseCase addPhotoUseCase() {
        return new AddPhotoUseCase(new FileAlbumRepository(dataDirectory), new Sha256ImageHasher(),
                new FilePhotoStorage(dataDirectory));
    }

    private AlbumDetails openAlbum(UUID albumId) {
        return new OpenAlbumUseCase(new FileAlbumRepository(dataDirectory)).execute(albumId).getValue();
    }

    private Path writePng(String name) throws IOException {
        BufferedImage image = new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB);
        image.setRGB(1, 1, 0x3366CC);
        Path file = pictures.resolve(name);
        assertTrue(ImageIO.write(image, "png", file.toFile()));
        return file;
    }
}
