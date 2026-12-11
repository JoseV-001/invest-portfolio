package com.invest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Duration;
import java.util.Map;

@Configuration
public class CacheConfig {

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    @Bean
    @ConditionalOnProperty(name = "spring.cache.type", havingValue = "redis")
    @ConditionalOnBean(RedisConnectionFactory.class)
    public RedisCacheManager redisCacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(15))
                .disableCachingNullValues();
        Map<String, RedisCacheConfiguration> perCacheTtl = Map.of(
                "cdi_rates", defaultConfig.entryTtl(Duration.ofHours(6)),
                "cash_flow_summary", defaultConfig.entryTtl(Duration.ofMinutes(10)),
                "cash_flow_history", defaultConfig.entryTtl(Duration.ofMinutes(10)),
                "rebalance_targets", defaultConfig.entryTtl(Duration.ofMinutes(15)),
                "dividends_summary", defaultConfig.entryTtl(Duration.ofMinutes(10)),
                "portfolio_benchmark", defaultConfig.entryTtl(Duration.ofMinutes(15))
        );
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(perCacheTtl)
                .build();
    }

    /**
     * Garante expiração periódica (15 min) mesmo quando o cache em memória (simple) está ativo.
     */
    @Scheduled(fixedRate = 900_000, initialDelay = 900_000)
    @CacheEvict(value = {
            "quotes", "currency_rates",
            "cash_flow_summary", "cash_flow_history",
            "rebalance_targets", "dividends_summary", "portfolio_benchmark"
    }, allEntries = true)
    public void evictCachesPeriodically() {
        log.debug("Caches periódicos invalidados.");
    }

    /**
     * Garante expiração periódica de 6 horas para a série do CDI quando cache em memória está ativo.
     */
    @Scheduled(fixedRate = 21_600_000, initialDelay = 21_600_000)
    @CacheEvict(value = "cdi_rates", allEntries = true)
    public void evictCdiCachePeriodically() {
        log.debug("Cache 'cdi_rates' invalidado após TTL de 6 horas.");
    }
}
