package de.commitmentissues.photoalbum.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import de.commitmentissues.photoalbum.application.StorageException;
import de.commitmentissues.photoalbum.domain.Photo;
import de.commitmentissues.photoalbum.domain.PhotoId;

/**
 * Das zentrale Fotoverzeichnis {@code photos.json} (ADR-004): Hash, Titel, Beschreibung und Tags jedes Fotos.
 * Albumdateien und {@code trash.json} enthalten nur Foto-IDs. So gehören die Texte zum Foto und sind in allen
 * Alben gleich (CR-1.1). Nur die Adapter dieses Pakets nutzen die Klasse.
 */
final class PhotoCatalog {

    private final Path file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    PhotoCatalog(Path dataDirectory) {
        this.file = dataDirectory.resolve("photos.json");
    }

    /**
     * Alle Einträge nach Foto-ID. Eine fehlende Datei ist ein leeres Verzeichnis, eine unlesbare ein Fehler.
     */
    Map<String, PhotoFile> load() {
        if (Files.notExists(file)) {
            return new LinkedHashMap<>();
        }
        try {
            CatalogFile data = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), CatalogFile.class);
            if (data == null || data.photos() == null) {
                throw new StorageException("Das Fotoverzeichnis ist unvollständig: " + file);
            }
            Map<String, PhotoFile> photos = new LinkedHashMap<>();
            for (PhotoFile photo : data.photos()) {
                if (photo == null || photo.id() == null) {
                    throw new StorageException("Ein Eintrag im Fotoverzeichnis ist unvollständig: " + file);
                }
                photos.put(photo.id(), photo);
            }
            return photos;
        } catch (IOException | JsonParseException e) {
            throw new StorageException("Das Fotoverzeichnis ist nicht lesbar: " + file, e);
        }
    }

    /**
     * Schreibt die Fotos ins Verzeichnis. Mit {@code overwrite} ersetzt es vorhandene Einträge, sonst ergänzt es
     * nur fehlende. Der Papierkorb ergänzt nur, damit ein Eintrag dort keine neueren Texte aus einem Album
     * überschreibt.
     */
    void put(Collection<Photo> photos, boolean overwrite) {
        Map<String, PhotoFile> catalog = load();
        boolean changed = false;
        for (Photo photo : photos) {
            String id = photo.getId().value().toString();
            if (overwrite || !catalog.containsKey(id)) {
                PhotoFile entry = PhotoFile.of(photo);
                changed |= !entry.equals(catalog.put(id, entry));
            }
        }
        if (changed) {
            write(catalog);
        }
    }

    /**
     * Entfernt ein endgültig gelöschtes Foto samt Texten und Tags (SR-01).
     */
    void remove(PhotoId id) {
        Map<String, PhotoFile> catalog = load();
        if (catalog.remove(id.value().toString()) != null) {
            write(catalog);
        }
    }

    /**
     * Löst gespeicherte Foto-IDs über das Verzeichnis auf. Fehlt eine ID, ist die verweisende Datei nicht lesbar.
     */
    static List<Photo> resolve(List<String> ids, Map<String, PhotoFile> catalog) {
        List<PhotoFile> files = new ArrayList<>();
        for (String id : ids) {
            PhotoFile photo = catalog.get(id);
            if (photo == null) {
                throw new IllegalArgumentException("Das Foto fehlt im Fotoverzeichnis: " + id);
            }
            files.add(photo);
        }
        return PhotoFile.toPhotos(files);
    }

    private void write(Map<String, PhotoFile> catalog) {
        try {
            AtomicFile.write(file, gson.toJson(new CatalogFile(List.copyOf(catalog.values()))));
        } catch (IOException e) {
            throw new StorageException("Das Fotoverzeichnis ist nicht speicherbar: " + file, e);
        }
    }

    private record CatalogFile(List<PhotoFile> photos) {
    }
}
