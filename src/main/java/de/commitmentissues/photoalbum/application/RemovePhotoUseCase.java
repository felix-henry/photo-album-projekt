package de.commitmentissues.photoalbum.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.Photo;
import de.commitmentissues.photoalbum.domain.PhotoId;
import de.commitmentissues.photoalbum.domain.Trash;
import de.commitmentissues.photoalbum.domain.TrashEntry;

/**
 * Ein Foto aus einem Album entfernen (FA-09, CR-1.2), ohne Rückfrage (AK-09.1). Liegt es noch in einem anderen
 * Album, verliert nur dieses Album den Verweis (AK-11.3). Sonst kommt es in den Papierkorb (A-07).
 * Speichert zuerst {@code trash.json} und danach die Albumdatei. Scheitert die Albumdatei, stellt er den
 * alten Papierkorb wieder her (ADR-002, AK-09.2).
 */
public class RemovePhotoUseCase {

    static final String MOVE_FAILED = "Das Foto konnte nicht in den Papierkorb verschoben werden.";
    static final String REMOVE_FAILED = "Das Foto konnte nicht aus dem Album entfernt werden.";

    private final AlbumRepository albums;
    private final TrashRepository trashRepository;
    private final Clock clock;

    public RemovePhotoUseCase(AlbumRepository albums, TrashRepository trashRepository, Clock clock) {
        this.albums = albums;
        this.trashRepository = trashRepository;
        this.clock = clock;
    }

    public Result<PhotoRemoval> execute(UUID albumId, UUID photoId) {
        Result<Album> loaded = AlbumLookup.load(albums, albumId);
        if (!loaded.isSuccess()) {
            return Result.failure(loaded.getMessage());
        }
        Album album = loaded.getValue();
        Photo photo = album.findPhoto(new PhotoId(photoId)).orElse(null);
        if (photo == null) {
            return Result.failure("Das Foto wurde nicht gefunden.");
        }
        if (inAnotherAlbum(album, photo.getId())) {
            album.removePhoto(photo.getId());
            try {
                albums.save(album);
            } catch (StorageException e) {
                return Result.failure(REMOVE_FAILED);
            }
            return Result.success(new PhotoRemoval(AlbumDetails.of(album), false));
        }
        Trash trash;
        try {
            trash = trashRepository.load();
        } catch (StorageException e) {
            return Result.failure("Der Papierkorb konnte nicht geladen werden.");
        }

        List<TrashEntry> before = trash.getEntries();
        trash.movePhoto(photo, album, clock.instant());
        try {
            trashRepository.save(trash);
        } catch (StorageException e) {
            return Result.failure(MOVE_FAILED);
        }
        try {
            albums.save(album);
        } catch (StorageException e) {
            return rollBack(before);
        }
        return Result.success(new PhotoRemoval(AlbumDetails.of(album), true));
    }

    /**
     * Sind die übrigen Alben nicht lesbar, kommt das Foto vorsichtshalber in den Papierkorb. Liegt es doch in
     * einem anderen Album, nimmt die Bereinigung beim Start den Eintrag wieder heraus (A-11).
     */
    private boolean inAnotherAlbum(Album album, PhotoId id) {
        try {
            return albums.findAll().stream()
                    .anyMatch(other -> !other.getId().equals(album.getId()) && other.findPhoto(id).isPresent());
        } catch (StorageException e) {
            return false;
        }
    }

    private Result<PhotoRemoval> rollBack(List<TrashEntry> before) {
        try {
            trashRepository.save(new Trash(before));
            return Result.failure(MOVE_FAILED);
        } catch (StorageException e) {
            return Result.failure(AddPhotoUseCase.CLEANUP_ON_NEXT_START);
        }
    }
}
