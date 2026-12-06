package de.commitmentissues.photoalbum.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Ein Foto mit seiner App-Kopie. Es kann in mehreren Alben liegen (FA-11). Der Inhaltshash erkennt bytegleiche
 * Bilder (A-01).
 * Titel und Beschreibung sind optional und lassen sich unabhängig voneinander ändern und
 * leeren (FA-10, A-04). Ein leerer Text bedeutet: kein Titel bzw. keine Beschreibung.
 */
public class Photo {

    static final int MAX_TITLE_LENGTH = 100;
    static final int MAX_DESCRIPTION_LENGTH = 500;
    static final int MAX_TAGS = 5;
    static final int MAX_TAG_LENGTH = 20;

    private final PhotoId id;
    private final String contentHash;
    private String title;
    private String description;
    private List<String> tags;

    public Photo(String contentHash) {
        this(PhotoId.newId(), contentHash, "", "", List.of());
    }

    private Photo(PhotoId id, String contentHash, String title, String description, List<String> tags) {
        this.id = Objects.requireNonNull(id, "id");
        this.contentHash = Objects.requireNonNull(contentHash, "contentHash");
        if (contentHash.isBlank()) {
            throw new IllegalArgumentException("Der Inhaltshash darf nicht leer sein.");
        }
        this.title = checkTitle(title);
        this.description = checkDescription(description);
        this.tags = checkTags(tags, tag -> true);
    }

    /**
     * Stellt ein gespeichertes Foto ohne Titel und Beschreibung mit seiner bisherigen ID wieder her.
     */
    public static Photo restore(PhotoId id, String contentHash) {
        return restore(id, contentHash, "", "");
    }

    /**
     * Stellt ein gespeichertes Foto mit seiner bisherigen ID, seinem Titel und seiner Beschreibung wieder her.
     */
    public static Photo restore(PhotoId id, String contentHash, String title, String description) {
        return restore(id, contentHash, title, description, List.of());
    }

    /**
     * Stellt ein gespeichertes Foto mit Texten und Tags wieder her (FA-12). Bisher zulässige
     * rein unsichtbare Tags bleiben beim Lesen erhalten (A-13).
     */
    public static Photo restore(PhotoId id, String contentHash, String title, String description,
            List<String> tags) {
        return new Photo(id, contentHash, title, description, tags);
    }

    public PhotoId getId() {
        return id;
    }

    public String getContentHash() {
        return contentHash;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    /**
     * Die Tags in Kleinbuchstaben, in der Reihenfolge der Eingabe (FA-12, A-13).
     */
    public List<String> getTags() {
        return tags;
    }

    /**
     * Ersetzt alle Tags (FA-12). Zuweisen und Entfernen laufen über die neue Liste. Verletzt ein Tag eine
     * Regel, bleiben die bisherigen Tags unverändert.
     */
    public void changeTags(List<String> newTags) {
        this.tags = checkTags(newTags, tags::contains);
    }

    /**
     * Bringt einen Tag in die gespeicherte Form: ohne äußere Leerzeichen, in Kleinbuchstaben (A-13). Auch
     * der Filter nutzt diese Form (FA-13).
     */
    public static String normalizeTag(String tag) {
        return Objects.requireNonNull(tag, "tag").strip().toLowerCase(Locale.ROOT);
    }

    public void changeTitle(String newTitle) {
        this.title = checkTitle(newTitle);
    }

    public void changeDescription(String newDescription) {
        this.description = checkDescription(newDescription);
    }

    /**
     * Prüft einen Titel nach A-04. Öffentlich, damit auch ein Titelvorschlag dieselbe Regel
     * nutzt (ARCHITECTURE, Abschnitt 7).
     */
    public static String checkTitle(String title) {
        Objects.requireNonNull(title, "title");
        if (TextLength.count(title) > MAX_TITLE_LENGTH) {
            throw new DomainException(Violation.PHOTO_TITLE_TOO_LONG);
        }
        return title;
    }

    private static List<String> checkTags(List<String> tags, Predicate<String> mayKeepInvisible) {
        Objects.requireNonNull(tags, "tags");
        if (tags.size() > MAX_TAGS) {
            throw new DomainException(Violation.TOO_MANY_TAGS);
        }
        List<String> checked = new ArrayList<>();
        for (String tag : tags) {
            String normalized = normalizeTag(tag);
            if (normalized.isEmpty() || (!TextLength.hasVisibleCharacter(normalized)
                    && !mayKeepInvisible.test(normalized))) {
                throw new DomainException(Violation.TAG_EMPTY);
            }
            if (TextLength.count(normalized) > MAX_TAG_LENGTH) {
                throw new DomainException(Violation.TAG_TOO_LONG);
            }
            if (checked.contains(normalized)) {
                throw new DomainException(Violation.TAG_DUPLICATE);
            }
            checked.add(normalized);
        }
        return List.copyOf(checked);
    }

    private static String checkDescription(String description) {
        Objects.requireNonNull(description, "description");
        if (TextLength.count(description) > MAX_DESCRIPTION_LENGTH) {
            throw new DomainException(Violation.PHOTO_DESCRIPTION_TOO_LONG);
        }
        return description;
    }
}
