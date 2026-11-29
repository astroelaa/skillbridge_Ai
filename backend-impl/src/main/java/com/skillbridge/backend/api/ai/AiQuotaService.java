package com.skillbridge.backend.api.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * THE HOURLY QUOTA — in memory, per token, enforced on the server.
 *
 * <p><strong>THE KEY IS THE HASH OF THE TOKEN</strong><br>
 * The counter is keyed on the SHA-256 of the bearer token, never on the
 * identifier of the member. The member identifier lives in the profile, and
 * the owner removed the profile from the AI context in v1: reading it to key
 * a counter would open the very door that was closed. The hash is a
 * server-side, non-reversible key that needs no profile read at all.
 *
 * <p><strong>THE QUOTA IS A SERVER LIMIT</strong><br>
 * The counter the client keeps is a courtesy; this one is the limit. It is
 * checked before the provider is called, so an exhausted quota costs nothing.
 *
 * <p><strong>IT IS IN MEMORY</strong><br>
 * A restart empties the buckets. That is a known limit of the sandbox, and it
 * is written down rather than hidden: a member who refreshes their token also
 * gets a fresh bucket, because the hash of the new token is a new key.
 */
@Component
public class AiQuotaService {

    private final int quotaPerHour;
    private final Clock clock;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    /**
     * @param properties the settings of the assistant
     */
    @Autowired
    public AiQuotaService(AiProviderProperties properties) {
        this(properties.getQuotaPerHour(), Clock.systemUTC());
    }

    /**
     * @param quotaPerHour how many calls one caller may make in one hour
     * @param clock        the clock the window is measured with
     */
    AiQuotaService(int quotaPerHour, Clock clock) {
        this.quotaPerHour = quotaPerHour;
        this.clock = clock;
    }

    /**
     * Takes one call out of the caller's bucket.
     *
     * @param token the bearer token of the caller
     * @return the decision: whether the call is allowed, and how many calls are
     *         left in the hour
     */
    public synchronized Quota consume(String token) {
        String key = keyOf(token);
        long hour = currentHour();
        Bucket bucket = buckets.get(key);
        if (bucket == null || bucket.hour() != hour) {
            bucket = new Bucket(hour, 0);
            buckets.put(key, bucket);
        }
        if (bucket.used() >= quotaPerHour) {
            return new Quota(false, 0);
        }
        bucket = new Bucket(hour, bucket.used() + 1);
        buckets.put(key, bucket);
        return new Quota(true, quotaPerHour - bucket.used());
    }

    /**
     * How many calls the caller has left in this hour. Nothing is taken out.
     *
     * @param token the bearer token of the caller
     * @return the number of calls left
     */
    public synchronized long remaining(String token) {
        Bucket bucket = buckets.get(keyOf(token));
        if (bucket == null || bucket.hour() != currentHour()) {
            return quotaPerHour;
        }
        return Math.max(0, quotaPerHour - bucket.used());
    }

    private long currentHour() {
        return Math.floorDiv(clock.instant().getEpochSecond(), 3600L);
    }

    /**
     * The key of a bucket: the SHA-256 of the token, in hex.
     *
     * <p>The token itself is never kept, never logged and never leaves this
     * method.
     *
     * @param token the bearer token of the caller
     * @return the hash, in hex
     */
    private static String keyOf(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * The decision of the quota.
     *
     * @param allowed   whether the call may go on
     * @param remaining how many calls are left in the hour
     */
    public record Quota(boolean allowed, long remaining) {
    }

    /**
     * The bucket of one caller in one hour.
     *
     * @param hour the hour the bucket belongs to
     * @param used how many calls were taken out of it
     */
    private record Bucket(long hour, int used) {
    }
}
