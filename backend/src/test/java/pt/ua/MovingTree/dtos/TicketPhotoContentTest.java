package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TicketPhotoContentTest {
    private static final byte[] BYTES = {1, 2, 3};

    @Test
    @DisplayName("Copies the content on construction and when read")
    void copiesContent() {
        byte[] source = BYTES.clone();
        TicketPhotoContent photo = new TicketPhotoContent(source, "image/png");

        source[0] = 9;
        assertArrayEquals(BYTES, photo.content());

        byte[] read = photo.content();
        read[0] = 9;
        assertArrayEquals(BYTES, photo.content());
        assertNotSame(photo.content(), photo.content());
    }

    @Test
    @DisplayName("Two records are equal when content and content type match")
    void equalWhenContentAndTypeMatch() {
        TicketPhotoContent photo = new TicketPhotoContent(BYTES, "image/png");
        TicketPhotoContent same = new TicketPhotoContent(BYTES.clone(), "image/png");

        assertEquals(photo, photo);
        assertEquals(photo, same);
        assertEquals(photo.hashCode(), same.hashCode());
    }

    @Test
    @DisplayName("Records differ when content or content type differ")
    void notEqualWhenContentOrTypeDiffer() {
        TicketPhotoContent photo = new TicketPhotoContent(BYTES, "image/png");

        assertNotEquals(photo, new TicketPhotoContent(new byte[] {9}, "image/png"));
        assertNotEquals(photo, new TicketPhotoContent(BYTES, "image/jpeg"));
        assertNotEquals(photo, null);
        assertNotEquals(photo, "not a photo");
    }

    @Test
    @DisplayName("Hash code distinguishes content and content type")
    void hashCodesDifferForDifferentValues() {
        TicketPhotoContent photo = new TicketPhotoContent(BYTES, "image/png");

        assertNotEquals(photo.hashCode(), new TicketPhotoContent(new byte[] {9}, "image/png").hashCode());
        assertNotEquals(photo.hashCode(), new TicketPhotoContent(BYTES, "image/jpeg").hashCode());
        assertNotEquals(photo.hashCode(), new TicketPhotoContent(BYTES, null).hashCode());
    }

    @Test
    @DisplayName("toString shows the content and content type")
    void toStringShowsContentAndType() {
        TicketPhotoContent photo = new TicketPhotoContent(BYTES, "image/png");

        assertEquals("TicketPhotoContent[content=[1, 2, 3], contentType=image/png]", photo.toString());
    }
}
