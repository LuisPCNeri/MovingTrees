package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertThrows;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.exceptions.TicketPhotoTooLargeException;
import pt.ua.MovingTree.exceptions.UnsupportedTicketPhotoTypeException;

@DisplayName("Ticket photo validation")
class TicketPhotoPolicyTest {
    private final TicketPhotoPolicy policy = new TicketPhotoPolicy();

    @Test
    @DisplayName("Rejects a photo larger than 5 MiB")
    @Requirement("MT-47")
    void rejectsPhotosAboveMaximumSize() {
        byte[] content = new byte[TicketPhotoPolicy.MAX_SIZE_BYTES + 1];
        content[0] = (byte) 0x89;
        content[1] = 'P';
        content[2] = 'N';
        content[3] = 'G';

        assertThrows(TicketPhotoTooLargeException.class, () -> policy.validate(content, "image/png"));
    }

    @Test
    @DisplayName("Rejects a photo with an unsupported or mismatched file type")
    @Requirement("MT-47")
    void rejectsUnsupportedOrMismatchedType() {
        byte[] jpeg = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0x00};

        assertThrows(UnsupportedTicketPhotoTypeException.class, () -> policy.validate(jpeg, "image/png"));
        assertThrows(UnsupportedTicketPhotoTypeException.class, () -> policy.validate(new byte[] {1, 2, 3}, "image/png"));
    }
}
