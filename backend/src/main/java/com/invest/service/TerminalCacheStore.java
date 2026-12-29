package com.invest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cache stale-while-error para o Modo Terminal.
 * Persiste o último payload válido em Redis (hard TTL de 7 dias) com fallback em memória
 * para ambientes sem Redis (ex.: testes ou SQLite).
 */
@Component
public class TerminalCacheStore {

    private static final Logger log = LoggerFactory.getLogger(TerminalCacheStore.class);
    private static final Duration HARD_TTL = Duration.ofDays(7);
    public static final Duration FORCE_REFRESH_COOLDOWN = Duration.ofSeconds(25);
    private static final String KEY_PREFIX = "terminal:v1:";

    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;
    private final ConcurrentHashMap<String, CacheEnvelope> memoryFallback = new ConcurrentHashMap<>();

    @Autowired
    public TerminalCacheStore(
            ObjectMapper objectMapper,
            @Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
    }

    public TerminalCacheStore(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    public <T> Optional<CachedEntry<T>> get(String key, Class<T> payloadClass) {
        String fullKey = KEY_PREFIX + key;
        CacheEnvelope envelope = null;

        if (redisTemplate != null) {
            try {
                String raw = redisTemplate.opsForValue().get(fullKey);
                if (raw != null && !raw.isBlank()) {
                    envelope = objectMapper.readValue(raw, CacheEnvelope.class);
                }
            } catch (Exception ex) {
                log.debug("Falha ao ler cache Redis '{}' ({}). Tentando fallback em memória.", fullKey, ex.getMessage());
            }
        }

        if (envelope == null) {
            envelope = memoryFallback.get(fullKey);
        }
        if (envelope == null || envelope.payloadJson() == null) {
            return Optional.empty();
        }
        if (envelope.updatedAt() != null && envelope.updatedAt().plus(HARD_TTL).isBefore(Instant.now())) {
            memoryFallback.remove(fullKey);
            return Optional.empty();
        }

        try {
            T payload = objectMapper.readValue(envelope.payloadJson(), payloadClass);
            return Optional.of(new CachedEntry<>(payload, envelope.updatedAt(), envelope.lastForceRefreshAt()));
        } catch (Exception ex) {
            log.warn("Falha ao desserializar entrada de cache '{}': {}", fullKey, ex.getMessage());
            return Optional.empty();
        }
    }

    public <T> CachedEntry<T> put(String key, T payload, boolean markForceRefresh) {
        String fullKey = KEY_PREFIX + key;
        Instant now = Instant.now();
        Instant lastForce = markForceRefresh ? now : getExistingForceTimestamp(fullKey);
        try {
            String payloadJson = objectMapper.writeValueAsString(payload);
            CacheEnvelope envelope = new CacheEnvelope(payloadJson, now, lastForce);
            memoryFallback.put(fullKey, envelope);
            if (redisTemplate != null) {
                try {
                    String raw = objectMapper.writeValueAsString(envelope);
                    redisTemplate.opsForValue().set(fullKey, raw, HARD_TTL);
                } catch (Exception ex) {
                    log.debug("Falha ao gravar cache Redis '{}': {}", fullKey, ex.getMessage());
                }
            }
            return new CachedEntry<>(payload, now, lastForce);
        } catch (Exception ex) {
            log.warn("Falha ao serializar cache '{}': {}", fullKey, ex.getMessage());
            return new CachedEntry<>(payload, now, lastForce);
        }
    }

    public boolean isFresh(CachedEntry<?> entry, Duration softTtl) {
        if (entry == null || entry.updatedAt() == null) {
            return false;
        }
        return entry.updatedAt().plus(softTtl).isAfter(Instant.now());
    }

    public boolean canForceRefresh(CachedEntry<?> entry, Duration cooldown) {
        if (entry == null) {
            return true;
        }
        Instant ref = entry.lastForceRefreshAt() != null ? entry.lastForceRefreshAt() : entry.updatedAt();
        if (ref == null) {
            return true;
        }
        return ref.plus(cooldown).isBefore(Instant.now());
    }

    private Instant getExistingForceTimestamp(String fullKey) {
        CacheEnvelope existing = memoryFallback.get(fullKey);
        return existing != null ? existing.lastForceRefreshAt() : null;
    }

    public record CacheEnvelope(String payloadJson, Instant updatedAt, Instant lastForceRefreshAt) {}

    public record CachedEntry<T>(T payload, Instant updatedAt, Instant lastForceRefreshAt) {}
}
