package pt.ua.MovingTree.dtos;

import java.util.Arrays;
import java.util.Objects;

public record TicketPhotoContent(byte[] content, String contentType) {
    public TicketPhotoContent {
        content = content.clone();
    }

    @Override
    public byte[] content() {
        return content.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof TicketPhotoContent that)) {
            return false;
        }
        return Arrays.equals(content, that.content)
                && Objects.equals(contentType, that.contentType);
    }

    @Override
    public int hashCode() {
        int result = Arrays.hashCode(content);
        result = 31 * result + Objects.hashCode(contentType);
        return result;
    }

    @Override
    public String toString() {
        return "TicketPhotoContent[content=" + Arrays.toString(content)
                + ", contentType=" + contentType + "]";
    }
}
