package de.commitmentissues.photoalbum.domain;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tagregeln aus FA-12 und A-13 (CR-1.3): höchstens 5 Tags, je 1 bis 20 Zeichen, je Foto eindeutig, gespeichert
 * ohne äußere Leerzeichen und in Kleinbuchstaben.
 */
class PhotoTagTest {

    private final Photo photo = new Photo("hash-strand");

    @Test
    @DisplayName("AK-12.1: Ein fünfter Tag wird ohne äußere Leerzeichen in Kleinbuchstaben gespeichert")
    @Tag("grenzfall")
    void acceptsFifthTagInNormalizedForm() {
        photo.changeTags(List.of("sommer", "strand", "freunde", "urlaub"));

        photo.changeTags(List.of("sommer", "strand", "freunde", "urlaub", " Meer "));

        assertEquals(List.of("sommer", "strand", "freunde", "urlaub", "meer"), photo.getTags());
    }

    @Test
    @DisplayName("AK-12.2: Ein sechster Tag wird abgelehnt, die fünf Tags bleiben")
    @Tag("grenzfall")
    void rejectsSixthTag() {
        List<String> five = List.of("a", "b", "c", "d", "e");
        photo.changeTags(five);
        List<String> six = new ArrayList<>(five);
        six.add("f");

        DomainException exception = assertThrows(DomainException.class, () -> photo.changeTags(six));

        assertEquals(Violation.TOO_MANY_TAGS, exception.getViolation());
        assertEquals(five, photo.getTags());
    }

    @Test
    @DisplayName("AK-12.3: Ein Tag in anderer Schreibweise gilt als doppelt, die Tags bleiben")
    @Tag("fehlerfall")
    void rejectsTagDifferingOnlyInCase() {
        photo.changeTags(List.of("meer"));

        DomainException exception = assertThrows(DomainException.class,
                () -> photo.changeTags(List.of("meer", "MEER")));

        assertEquals(Violation.TAG_DUPLICATE, exception.getViolation());
        assertEquals(List.of("meer"), photo.getTags());
    }

    @ParameterizedTest(name = "„{0}“ → {1}")
    @DisplayName("AK-12.4: Ein neuer Tag braucht 1 bis 20 Zeichen und mindestens ein sichtbares Zeichen")
    @Tag("grenzfall")
    @CsvSource(delimiter = '|', textBlock = """
            '   '                    | TAG_EMPTY
            ' a '                    | OK
            abcdefghijklmnopqrst     | OK
            abcdefghijklmnopqrstu    | TAG_TOO_LONG
            '\u00A0'                 | TAG_EMPTY
            '\u200B'                 | TAG_EMPTY
            '\u00A0 \u200B'          | TAG_EMPTY
            'a\u200B'                | OK
            """)
    void checksTagLength(String tag, String expected) {
        if (expected.equals("OK")) {
            photo.changeTags(List.of(tag));
            assertEquals(List.of(tag.strip()), photo.getTags());
            return;
        }
        DomainException exception = assertThrows(DomainException.class, () -> photo.changeTags(List.of(tag)));
        assertEquals(Violation.valueOf(expected), exception.getViolation());
        assertEquals(List.of(), photo.getTags());
    }

    @Test
    @DisplayName("AK-12.5: Ein entfernter Tag verschwindet, die übrigen bleiben")
    @Tag("normalfall")
    void removesOneTag() {
        photo.changeTags(List.of("meer", "sommer"));

        photo.changeTags(List.of("sommer"));

        assertEquals(List.of("sommer"), photo.getTags());
    }

    @Test
    @DisplayName("A-13: Umlaute und ein Emoji zählen je als ein Zeichen, 19 Buchstaben und ein Emoji sind gültig")
    void countsEmojiAsOneCharacter() {
        photo.changeTags(List.of("ä".repeat(19) + "🌊"));

        assertEquals(List.of("ä".repeat(19) + "🌊"), photo.getTags());
    }

    @Test
    @DisplayName("A-13: Auch ein gespeichertes Foto mit zu vielen Tags wird beim Laden abgelehnt")
    void restoreChecksTags() {
        DomainException exception = assertThrows(DomainException.class,
                () -> Photo.restore(PhotoId.newId(), "hash-strand", "", "", List.of("a", "b", "c", "d", "e", "f")));

        assertEquals(Violation.TOO_MANY_TAGS, exception.getViolation());
    }
}
