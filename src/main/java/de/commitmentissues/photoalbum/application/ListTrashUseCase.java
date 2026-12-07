package de.commitmentissues.photoalbum.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import de.commitmentissues.photoalbum.domain.Trash;

/**
 * Den Papierkorb anzeigen (A-08, AK-04.8). Bereinigt vorher fällige Einträge (A-10).
 */
public class ListTrashUseCase {

    private final TrashRepository trashRepository;
    private final AlbumRepository albums;
    private final PhotoStorage photoStorage;
    private final Clock clock;

    public ListTrashUseCase(TrashRepository trashRepository, AlbumRepository albums, PhotoStorage photoStorage,
            Clock clock) {
        this.trashRepository = trashRepository;
        this.albums = albums;
        this.photoStorage = photoStorage;
        this.clock = clock;
    }

    public Result<List<TrashEntrySummary>> execute() {
        Instant now = clock.instant();
        Trash trash;
        try {
            trash = trashRepository.load();
        } catch (StorageException e) {
            return Result.failure("Der Papierkorb konnte nicht geladen werden.");
        }
        Trash saved = cleanUpDueEntries(trash, now);
        return Result.success(saved.getEntries().stream().map(entry -> TrashEntrySummary.of(entry, now)).toList());
    }

    /**
     * Scheitert das Speichern vor dem Löschen der Kopien, bleiben die fälligen Einträge gesperrt (AK-SR01.6).
     */
    private Trash cleanUpDueEntries(Trash trash, Instant now) {
        if (trash.dueEntries(now).isEmpty()) {
            return trash;
        }
        try {
            return DueEntryCleanup.run(trash, DueEntryCleanup.photosInAlbums(albums.findAll()), trashRepository,
                    photoStorage, now);
        } catch (StorageException e) {
            return trash;
        }
    }
}
