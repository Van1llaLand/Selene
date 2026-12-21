package ru.moonlightproject.dev.selene.paper;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/** Fetches the cache checksum required by Minecraft's resource pack protocol. */
final class PackHashWatcher {
    private static final long MAX_BYTES = 250L * 1024 * 1024;
    private final URI url;
    private final AtomicBoolean polling = new AtomicBoolean();
    private String etag;
    private byte[] lastHash;

    PackHashWatcher(URI url) {
        this.url = url;
    }

    Optional<byte[]> poll() throws IOException {
        if (!polling.compareAndSet(false, true)) return Optional.empty();
        try {
            return fetch();
        } finally {
            polling.set(false);
        }
    }

    private Optional<byte[]> fetch() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.toURL().openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        if (etag != null) connection.setRequestProperty("If-None-Match", etag);
        try {
            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED) return Optional.empty();
            if (status != HttpURLConnection.HTTP_OK) throw new IOException("Unexpected HTTP status: " + status);
            if (connection.getContentLengthLong() > MAX_BYTES) throw new IOException("Resource pack too large");
            MessageDigest digest = sha1();
            try (var stream = connection.getInputStream()) {
                byte[] buffer = new byte[64 * 1024];
                long total = 0;
                for (int count; (count = stream.read(buffer)) != -1;) {
                    total += count;
                    if (total > MAX_BYTES) throw new IOException("Resource pack too large");
                    digest.update(buffer, 0, count);
                }
            }
            byte[] hash = digest.digest();
            etag = connection.getHeaderField("ETag");
            if (Arrays.equals(lastHash, hash)) return Optional.empty();
            lastHash = hash;
            return Optional.of(hash.clone());
        } finally {
            connection.disconnect();
        }
    }

    private static MessageDigest sha1() {
        try {
            return MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
