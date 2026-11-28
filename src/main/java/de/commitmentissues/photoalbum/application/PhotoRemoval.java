package de.commitmentissues.photoalbum.application;

/**
 * Ergebnis von „Foto entfernen“ (FA-09, CR-1.2): das Album danach und ob das Foto im Papierkorb liegt. Liegt es
 * noch in einem anderen Album, hat dieses Album nur seinen Verweis verloren (AK-11.3).
 */
public record PhotoRemoval(AlbumDetails album, boolean movedToTrash) {
}
