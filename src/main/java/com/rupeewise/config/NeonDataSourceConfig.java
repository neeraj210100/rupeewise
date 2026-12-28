package com.rupeewise.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Connects the app to Neon using the {@code DATABASE_URL} written by {@code neon init}
 * (or supplied by the hosting platform). Neon hands out a {@code postgresql://user:password@host/db}
 * URL; PostgreSQL JDBC needs {@code jdbc:postgresql://host/db} plus separate credentials.
 *
 * <p>The "dev" profile keeps using its in-memory H2 database from application-dev.yml.
 */
@Configuration(proxyBeanMethods = false)
@Profile("!dev")
public class NeonDataSourceConfig {

    @Bean
    public DataSource dataSource(Environment environment) {
        String databaseUrl = environment.getProperty("DATABASE_URL");
        if (databaseUrl == null || databaseUrl.isBlank()) {
            throw new IllegalStateException(
                    "DATABASE_URL is not set. Run `neon init` in the project root, or set DATABASE_URL in the environment.");
        }
        return neonDataSource(stripQuotes(databaseUrl.trim()));
    }

    static HikariDataSource neonDataSource(String databaseUrl) {
        URI uri = URI.create(databaseUrl);
        String scheme = uri.getScheme();
        if (!"postgresql".equalsIgnoreCase(scheme) && !"postgres".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("DATABASE_URL must be a postgresql:// URL");
        }
        if (uri.getHost() == null) {
            throw new IllegalArgumentException("DATABASE_URL is missing a host");
        }
        String userInfo = uri.getRawUserInfo();
        if (userInfo == null || userInfo.isEmpty()) {
            throw new IllegalArgumentException("DATABASE_URL is missing credentials");
        }
        int colon = userInfo.indexOf(':');
        String username = decode(colon < 0 ? userInfo : userInfo.substring(0, colon));
        String password = colon < 0 ? "" : decode(userInfo.substring(colon + 1));

        StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() != -1) {
            jdbcUrl.append(':').append(uri.getPort());
        }
        String path = uri.getRawPath();
        if (path != null && !path.isEmpty()) {
            jdbcUrl.append(path);
        }
        String query = uri.getRawQuery();
        if (query != null && !query.isEmpty()) {
            jdbcUrl.append('?').append(query);
        }

        HikariConfig config = new HikariConfig();
        config.setPoolName("neon");
        config.setJdbcUrl(jdbcUrl.toString());
        config.setUsername(username);
        config.setPassword(password);
        return new HikariDataSource(config);
    }

    private static String stripQuotes(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    private static String decode(String value) {
        // URLDecoder turns '+' into a space, which is wrong for URI userinfo.
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
