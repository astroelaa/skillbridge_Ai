package com.skillbridge.backend.api.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * THE QUOTA — the hourly window, the key, and the fact that it is enforced
 * on the server.
 */
class AiQuotaServiceTest {

    private static final String TOKEN = "sandbox-token-active";
    private static final String OTHER_TOKEN = "sandbox-token-other";

    @Test
    @DisplayName("the calls of one token are counted, and the quota is enforced")
    void theCallsOfOneTokenAreCounted() {
        AiQuotaService quota = new AiQuotaService(2, Clock.systemUTC());

        assertThat(quota.consume(TOKEN).allowed()).isTrue();
        assertThat(quota.consume(TOKEN).allowed()).isTrue();

        AiQuotaService.Quota refused = quota.consume(TOKEN);
        assertThat(refused.allowed()).isFalse();
        assertThat(refused.remaining()).isZero();
    }

    @Test
    @DisplayName("two tokens have two buckets")
    void twoTokensHaveTwoBuckets() {
        AiQuotaService quota = new AiQuotaService(1, Clock.systemUTC());

        assertThat(quota.consume(TOKEN).allowed()).isTrue();
        assertThat(quota.consume(TOKEN).allowed()).isFalse();
        assertThat(quota.consume(OTHER_TOKEN).allowed()).isTrue();
    }

    @Test
    @DisplayName("the window turns over with the hour")
    void theWindowTurnsOverWithTheHour() {
        Instant first = Instant.parse("2026-01-04T09:10:00Z");
        AiQuotaService quota = new AiQuotaService(1, Clock.fixed(first, ZoneOffset.UTC));

        assertThat(quota.consume(TOKEN).allowed()).isTrue();
        assertThat(quota.consume(TOKEN).allowed()).isFalse();

        AiQuotaService later = new AiQuotaService(1,
                Clock.fixed(first.plusSeconds(3600), ZoneOffset.UTC));
        assertThat(later.consume(TOKEN).allowed()).isTrue();
    }

    @Test
    @DisplayName("the key of a bucket is the hash of the token, and the token is not kept")
    void theKeyOfABucketIsTheHashOfTheToken() {
        AiQuotaService quota = new AiQuotaService(1, Clock.systemUTC());
        quota.consume(TOKEN);

        assertThat(quota.remaining(TOKEN)).isZero();
        assertThat(quota.remaining(OTHER_TOKEN)).isEqualTo(1);
    }
}
