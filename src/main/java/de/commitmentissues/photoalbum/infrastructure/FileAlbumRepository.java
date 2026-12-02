package de.commitmentissues.photoalbum.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import de.commitmentissues.photoalbum.application.AlbumRepository;
import de.commitmentissues.photoalbum.application.StorageException;
import de.commitmentissues.photoalbum.domain.Album;
import de.commitmentissues.photoalbum.domain.AlbumId;
import de.commitmentissues.photoalbum.domain.DomainException;

/**
 * Speichert jedes Album als eigene JSON-Datei {@code albums/<AlbumId>.json} mit den IDs seiner Fotos; die Fotos
 * selbst stehen in {@code photos.json} (ADR-001, ADR-003, ADR-004). Passt die ID in der Datei nicht zum
 * Dateinamen, gilt die Datei als unlesbar. Albumdateien von {@code v1.0.0} mit eingebetteten Fotos bleiben
 * lesbar und werden beim nächsten Speichern umgestellt.
 */
public class FileAlbumRepository implements AlbumRepository {

    private static final String SUFFIX = ".json";

    private final Path directory;
    private final PhotoCatalog catalog;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public FileAlbumRepository(Path dataDirectory) {
        this.directory = dataDirectory.resolve("albums");
        this.catalog = new PhotoCatalog(dataDirectory);
    }

    @Override
    public Optional<Album> findById(AlbumId id) {
        Path file = fileFor(id);
        if (Files.notExists(file)) {
            return Optional.empty();
        }
        return Optional.of(read(file, catalog.load()));
    }

    @Override
    public List<Album> findAll() {
        if (Files.notExists(directory)) {
            return List.of();
        }
        Map<String, PhotoFile> photos = catalog.load();
        List<Album> albums = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.filter(FileAlbumRepository::isAlbumFile).sorted().toList()) {
                albums.add(read(file, photos));
            }
        } catch (IOException e) {
            throw new StorageException("Der Albumordner ist nicht lesbar: " + directory, e);
        }
        return albums;
    }

    @Override
    public void save(Album album) {
        Path target = fileFor(album.getId());
        // Zuerst die Fotos: Scheitert danach die Albumdatei, verweist nichts auf einen fehlenden Eintrag (ADR-004).
        catalog.put(album.getPhotos(), true);
        String content = gson.toJson(AlbumFile.of(album));
        if (hasContent(target, content)) {
            // Nur Texte oder Tags geändert: Sie stehen schon in photos.json. Ohne zweiten Schreibschritt kann kein
            // Fehler danach eine schon gespeicherte Änderung als gescheitert melden (NFA-01, ADR-002).
            return;
        }
        try {
            AtomicFile.write(target, content);
        } catch (IOException e) {
            throw new StorageException("Das Album ist nicht speicherbar: " + target, e);
        }
    }

    @Override
    public void delete(AlbumId id) {
        Path file = fileFor(id);
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new StorageException("Die Albumdatei ist nicht löschbar: " + file, e);
        }
    }

    private static boolean hasContent(Path file, String content) {
        try {
            return Files.exists(file) && Files.readString(file, StandardCharsets.UTF_8).equals(content);
        } catch (IOException e) {
            return false;
        }
    }

    private Path fileFor(AlbumId id) {
        return directory.resolve(id.value() + SUFFIX);
    }

    private Album read(Path file, Map<String, PhotoFile> photos) {
        try {
            AlbumFile data = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), AlbumFile.class);
            if (data == null || data.id() == null || data.name() == null) {
                throw new StorageException("Die Albumdatei ist unvollständig: " + file);
            }
            AlbumId id = new AlbumId(UUID.fromString(data.id()));
            if (!file.getFileName().toString().equals(id.value() + SUFFIX)) {
                throw new StorageException("Die ID in der Albumdatei passt nicht zum Dateinamen: " + file);
            }
            return Album.restore(id, data.name(), data.photoIds() != null
                    ? PhotoCatalog.resolve(data.photoIds(), photos)
                    : PhotoFile.toPhotos(data.photos()));
        } catch (IOException | JsonParseException | IllegalArgumentException | DomainException e) {
            throw new StorageException("Die Albumdatei ist nicht lesbar: " + file, e);
        }
    }

    private static boolean isAlbumFile(Path file) {
        return file.getFileName().toString().endsWith(SUFFIX);
    }
}
