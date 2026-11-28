package de.commitmentissues.photoalbum.application;

import java.util.List;
import java.util.UUID;

import de.commitmentissues.photoalbum.domain.Photo;

/**
 * Was die UI über ein Foto wissen muss: ID, Titel, Beschreibung (FA-10) und Tags (FA-12).
 * Ein leerer Text bedeutet: kein Titel bzw. keine Beschreibung.
 */
public record PhotoSummary(UUID id, String title, String description, List<String> tags) {

    public PhotoSummary {
        tags = List.copyOf(tags);
    }


    static PhotoSummary of(Photo photo) {
        return new PhotoSummary(photo.getId().value(), photo.getTitle(), photo.getDescription(), photo.getTags());
    }
}
