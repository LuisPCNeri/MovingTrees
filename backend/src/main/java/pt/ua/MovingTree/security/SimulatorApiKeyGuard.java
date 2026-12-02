package pt.ua.MovingTree.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.exceptions.InvalidCredentialsException;

@Component
public class SimulatorApiKeyGuard {
    private final byte[] expectedApiKey;

    public SimulatorApiKeyGuard(@Value("${simulator.api-key:}") String expectedApiKey) {
        this.expectedApiKey = expectedApiKey.getBytes(StandardCharsets.UTF_8);
    }

    public void requireValid(String providedApiKey) {
        if (providedApiKey == null
                || expectedApiKey.length == 0
                || !MessageDigest.isEqual(
                        expectedApiKey,
                        providedApiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new InvalidCredentialsException();
        }
    }
}
