package pt.ua.MovingTree.services;

import java.util.Arrays;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.exceptions.TicketPhotoTooLargeException;
import pt.ua.MovingTree.exceptions.UnsupportedTicketPhotoTypeException;

@Component
public class TicketPhotoPolicy {
    public static final int MAX_SIZE_BYTES = 5 * 1024 * 1024;

    public void validate(byte[] content, String declaredContentType) {
        if (content.length > MAX_SIZE_BYTES) {
            throw new TicketPhotoTooLargeException();
        }
        String detectedContentType = detectContentType(content);
        if (detectedContentType == null || !detectedContentType.equalsIgnoreCase(declaredContentType)) {
            throw new UnsupportedTicketPhotoTypeException();
        }
    }

    private String detectContentType(byte[] content) {
        if (startsWith(content, new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff})) {
            return "image/jpeg";
        }
        if (startsWith(content, new byte[] {
                (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a
        })) {
            return "image/png";
        }
        if (content.length >= 12
                && startsWith(content, new byte[] {'R', 'I', 'F', 'F'})
                && Arrays.equals(Arrays.copyOfRange(content, 8, 12), new byte[] {'W', 'E', 'B', 'P'})) {
            return "image/webp";
        }
        return null;
    }

    private boolean startsWith(byte[] content, byte[] prefix) {
        return content.length >= prefix.length
                && Arrays.equals(Arrays.copyOf(content, prefix.length), prefix);
    }
}
