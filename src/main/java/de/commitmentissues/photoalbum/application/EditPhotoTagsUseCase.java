package de.commitmentissues.photoalbum.application;

import java.util.List;
import java.util.UUID;

import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.DomainException;
import de.commitmentissues.photoalbum.domain.Photo;
import de.commitmentissues.photoalbum.domain.PhotoId;
import de.commitmentissues.photoalbum.domain.Violation;

/**
 * Die Tags eines Fotos setzen (FA-12, CR-1.3). Die neue Liste ersetzt die bisherige; so lassen sich Tags zuweisen
 * und entfernen. Verletzt ein Tag eine Regel, bleibt alles unverändert (ADR-002). Weil die Tags zum Foto gehören,
 * gelten sie in jedem Album, das das Foto enthält (ADR-004).
 */
public class EditPhotoTagsUseCase {

    private final AlbumRepository albums;

    public EditPhotoTagsUseCase(AlbumRepository albums) {
        this.albums = albums;
    }

    public Result<PhotoSummary> execute(UUID albumId, UUID photoId, List<String> tags) {
        Result<Album> loaded = AlbumLookup.load(albums, albumId);
        if (!loaded.isSuccess()) {
            return Result.failure(loaded.getMessage());
        }
        Album album = loaded.getValue();
        Photo photo = album.findPhoto(new PhotoId(photoId)).orElse(null);
        if (photo == null) {
            return Result.failure("Das Foto wurde nicht gefunden.");
        }

        try {
            photo.changeTags(tags);
            albums.save(album);
        } catch (DomainException e) {
            return Result.failure(messageFor(e.getViolation()));
        } catch (StorageException e) {
            return Result.failure("Die Tags konnten nicht gespeichert werden.");
        }
        return Result.success(PhotoSummary.of(photo));
    }

    private static String messageFor(Violation violation) {
        return switch (violation) {
            case TAG_EMPTY -> "Ein Tag darf nicht leer sein.";
            case TAG_TOO_LONG -> "Ein Tag darf höchstens 20 Zeichen lang sein.";
            case TAG_DUPLICATE -> "Jeder Tag darf bei einem Foto nur einmal vorkommen.";
            case TOO_MANY_TAGS -> "Ein Foto darf höchstens 5 Tags haben.";
            default -> throw new IllegalStateException("Unerwartete Regelverletzung: " + violation);
        };
    }
}
