package de.commitmentissues.photoalbum.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.Photo;
import de.commitmentissues.photoalbum.domain.PhotoId;
import de.commitmentissues.photoalbum.domain.Trash;
import de.commitmentissues.photoalbum.domain.TrashEntry;

/**
 * Löscht fällige Papierkorbeinträge samt App-Kopien (A-10, SR-01). Läuft vor dem Anzeigen des Papierkorbs,
 * vor einer Wiederherstellung und beim Start. Eine Kopie, auf die noch ein Album oder ein anderer
 * Papierkorbeintrag verweist, bleibt erhalten (ADR-002, ADR-004).
 */
final class DueEntryCleanup {

    private DueEntryCleanup() {
    }

    static Set<PhotoId> photosInAlbums(List<Album> albums) {
        return albums.stream()
                .flatMap(album -> album.getPhotos().stream())
                .map(Photo::getId)
                .collect(Collectors.toSet());
    }

    /**
     * Speichert den Papierkorb vor dem Löschen der Kopien, damit keine Verweise auf gelöschte Fotos bleiben.
     * Gibt den zuletzt gespeicherten Papierkorb zurück.
     */
    static Trash run(Trash trash, Set<PhotoId> photosInAlbums, TrashRepository trashRepository,
            PhotoStorage photoStorage, Instant now) {
        List<TrashEntry> due = trash.dueEntries(now);
        Trash withoutDue = new Trash(trash.getEntries().stream().filter(entry -> !entry.isDue(now)).toList());
        trashRepository.save(withoutDue);

        boolean hasFailedDeletions = false;
        for (TrashEntry entry : due) {
            List<PhotoId> removed = deleteCopies(entry, trash, photosInAlbums, photoStorage);
            hasFailedDeletions |= removed.size() < entry.getPhotos().size();
            trash.remove(entry.getId(), removed);
        }
        if (hasFailedDeletions) {
            try {
                trashRepository.save(trash);
                return trash;
            } catch (StorageException e) {
                // Die nicht aufgenommenen Kopien räumt die Bereinigung beim Start auf.
            }
        }
        return withoutDue;
    }

    /**
     * Löscht die App-Kopien eines Eintrags und nennt die Fotos, die danach aus dem Papierkorb dürfen: die
     * gelöschten und die, auf die noch ein Album oder ein anderer Eintrag im Papierkorb verweist. Deren Kopie
     * bleibt, damit der andere Eintrag wiederherstellbar ist (R-2). Auch das endgültige Löschen nutzt diese Regel.
     */
    static List<PhotoId> deleteCopies(TrashEntry entry, Trash trash, Set<PhotoId> photosInAlbums,
            PhotoStorage photoStorage) {
        Set<PhotoId> stillReferenced = new HashSet<>(photosInAlbums);
        trash.getEntries().stream()
                .filter(other -> !other.getId().equals(entry.getId()))
                .forEach(other -> other.getPhotos().forEach(photo -> stillReferenced.add(photo.getId())));
        List<PhotoId> removable = new ArrayList<>();
        for (Photo photo : entry.getPhotos()) {
            if (stillReferenced.contains(photo.getId()) || tryDelete(photoStorage, photo.getId())) {
                removable.add(photo.getId());
            }
        }
        return removable;
    }

    private static boolean tryDelete(PhotoStorage photoStorage, PhotoId id) {
        try {
            photoStorage.delete(id);
            return true;
        } catch (StorageException e) {
            return false;
        }
    }
}
