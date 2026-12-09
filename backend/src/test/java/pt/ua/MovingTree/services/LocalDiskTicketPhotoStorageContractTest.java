package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Local ticket photo storage contract")
class LocalDiskTicketPhotoStorageContractTest {
    @TempDir
    private Path directory;

    @Test
    @DisplayName("Stores and reads photo bytes using a generated storage key")
    void storesAndReadsPhotoBytes() throws Exception {
        LocalDiskTicketPhotoStorage storage = new LocalDiskTicketPhotoStorage(directory.toString());
        byte[] photo = {(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0x01};

        String key = storage.store(photo, "image/png");

        assertTrue(Files.isRegularFile(directory.resolve(key)));
        assertArrayEquals(photo, storage.read(key).orElseThrow());
        storage.delete(key);
        assertFalse(Files.exists(directory.resolve(key)));
    }
}
