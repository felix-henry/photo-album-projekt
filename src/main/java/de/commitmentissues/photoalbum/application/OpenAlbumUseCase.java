package de.commitmentissues.photoalbum.application;

import java.util.List;
import java.util.UUID;

import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.Photo;

/**
 * Ein Album öffnen und seine Fotos nennen (FA-05 Vorbedingung, FA-08), auf Wunsch nur die mit einem Tag
 * (FA-13). Die Trefferzahl ist die Zahl der gelieferten Fotos.
 */
public class OpenAlbumUseCase {

    private final AlbumRepository albums;

    public OpenAlbumUseCase(AlbumRepository albums) {
        this.albums = albums;
    }

    public Result<AlbumDetails> execute(UUID albumId) {
        return execute(albumId, "");
    }

    /**
     * Ein leerer Tag zeigt alle Fotos. Groß- und Kleinschreibung und äußere Leerzeichen zählen nicht (A-13).
     */
    public Result<AlbumDetails> execute(UUID albumId, String tag) {
        Result<Album> loaded = AlbumLookup.load(albums, albumId);
        if (!loaded.isSuccess()) {
            return Result.failure(loaded.getMessage());
        }
        Album album = loaded.getValue();
        AlbumDetails details = AlbumDetails.of(album);
        String wanted = Photo.normalizeTag(tag);
        if (wanted.isEmpty()) {
            return Result.success(details);
        }
        List<PhotoSummary> hits = details.photos().stream().filter(photo -> photo.tags().contains(wanted)).toList();
        return Result.success(new AlbumDetails(details.id(), details.name(), hits));
    }
}
