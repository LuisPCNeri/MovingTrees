package pt.ua.MovingTree.services;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LocalDiskTicketPhotoStorage implements TicketPhotoStorage {
    private final Path root;

    public LocalDiskTicketPhotoStorage(
            @Value("${ticket.photo.storage-dir:/var/lib/movingtrees/ticket-photos}") String storageDirectory) {
        this.root = Path.of(storageDirectory).toAbsolutePath().normalize();
    }

    @Override
    public String store(byte[] content, String contentType) throws IOException {
        Files.createDirectories(root);
        String key = UUID.randomUUID().toString();
        Files.write(pathFor(key), content);
        return key;
    }

    @Override
    public Optional<byte[]> read(String key) throws IOException {
        Path path = pathFor(key);
        if (!Files.isRegularFile(path)) {
            return Optional.empty();
        }
        return Optional.of(Files.readAllBytes(path));
    }

    @Override
    public void delete(String key) throws IOException {
        Files.deleteIfExists(pathFor(key));
    }

    private Path pathFor(String key) {
        UUID.fromString(key);
        return root.resolve(key).normalize();
    }
}
