package pt.ua.MovingTree.services;

import java.io.IOException;
import java.util.Optional;

public interface TicketPhotoStorage {
    String store(byte[] content, String contentType) throws IOException;

    Optional<byte[]> read(String key) throws IOException;

    void delete(String key) throws IOException;
}
