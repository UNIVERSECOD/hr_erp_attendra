package com.abv.hrerpisapi.config;

import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** MCG installs the shared V9 after V4. Apply main's intervening releases on upgrade. */
@Configuration
public class HistoryMigrationConfiguration {
    @Bean
    FlywayConfigurationCustomizer allowMcgHistoryUpgrade() {
        return configuration -> {
            try (var connection = configuration.getDataSource().getConnection()) {
                String schema = configuration.getDefaultSchema();
                if (schema == null && configuration.getSchemas().length > 0) schema = configuration.getSchemas()[0];
                if (schema == null) schema = connection.getSchema();
                String table = configuration.getTable();
                try (var tables = connection.getMetaData().getTables(null, schema, table, new String[]{"TABLE"})) {
                    if (!tables.next()) return;
                }
                try (var statement = connection.createStatement()) {
                    String history = statement.enquoteIdentifier(schema, true) + "." + statement.enquoteIdentifier(table, true);
                    try (var result = statement.executeQuery("SELECT EXISTS (SELECT 1 FROM " + history
                             + " WHERE version='9' AND script='V9__device_history_coverage.sql' AND success) "
                             + "AND NOT EXISTS (SELECT 1 FROM " + history + " WHERE version='8' AND success)")) {
                        if (result.next() && result.getBoolean(1)) configuration.outOfOrder(true);
                    }
                }
            } catch (java.sql.SQLException ex) {
                throw new IllegalStateException("Cannot verify ISAPI migration history", ex);
            }
        };
    }
}
