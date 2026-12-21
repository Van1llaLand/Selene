package ru.moonlightproject.dev.selene.paper;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class ParkRequest {
    private static final byte[] PAYLOAD = "SPARK".getBytes(StandardCharsets.US_ASCII);

    private ParkRequest() {}

    static boolean matches(byte[] message) {
        return Arrays.equals(PAYLOAD, message);
    }
}
