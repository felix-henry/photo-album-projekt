package de.commitmentissues.photoalbum.domain;

import java.util.regex.Pattern;

/**
 * Zählt Zeicheneinheiten aus Nutzersicht (A-04) und prüft Eingaben auf sichtbaren Inhalt.
 */
final class TextLength {

    private static final Pattern USER_CHARACTER = Pattern.compile("\\X");

    private TextLength() {
    }

    static int count(String text) {
        return (int) USER_CHARACTER.matcher(text).results().count();
    }

    static boolean hasVisibleCharacter(String text) {
        return text.codePoints().anyMatch(codePoint -> !Character.isWhitespace(codePoint)
                && !Character.isSpaceChar(codePoint)
                && !Character.isISOControl(codePoint)
                && Character.getType(codePoint) != Character.FORMAT);
    }
}
