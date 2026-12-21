/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.config;

import com.muczynski.library.domain.MusicLanguage;
import jakarta.persistence.EntityManagerFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Fills {@code book.language} after Hibernate's schema update adds the column.
 *
 * <p>Literature, art, and a null item type become {@code English}. Music is
 * read from the description. A description that does not name a language is
 * stored as blank so the next startup does not read it again. A value that
 * is already set, including a later edit, is left alone.
 */
@Component
@Slf4j
public class LanguageMigration implements InitializingBean {

    private final DataSource dataSource;

    public LanguageMigration(DataSource dataSource, EntityManagerFactory entityManagerFactory) {
        this.dataSource = dataSource;
        if (entityManagerFactory == null) {
            throw new IllegalStateException("Schema update must finish before languages are filled");
        }
    }

    @Override
    public void afterPropertiesSet() {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                backfill(connection);
                connection.commit();
            } catch (Exception ex) {
                rollback(connection);
                if (ex instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw new IllegalStateException("Could not fill title languages", ex);
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not fill title languages", ex);
        }
    }

    static void backfill(Connection connection) throws SQLException {
        if (!tableExists(connection, "book") || !columnExists(connection, "book", "language")) {
            log.info("Title languages skipped; book.language is not present yet");
            return;
        }
        int books;
        try (Statement statement = connection.createStatement()) {
            books = statement.executeUpdate(
                    "UPDATE book SET language = 'English' "
                            + "WHERE language IS NULL AND (item_type IS NULL OR item_type <> 'music')");
        }
        int music = 0;
        int named = 0;
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT id, detailed_description FROM book WHERE language IS NULL AND item_type = 'music'");
                PreparedStatement update = connection.prepareStatement(
                        "UPDATE book SET language = ? WHERE id = ? AND language IS NULL")) {
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    String parsed = MusicLanguage.fromDescription(rows.getString(2));
                    update.setString(1, parsed == null ? "" : parsed);
                    update.setLong(2, rows.getLong(1));
                    update.addBatch();
                    music++;
                    if (parsed != null) {
                        named++;
                    }
                    if (music % 500 == 0) {
                        update.executeBatch();
                    }
                }
            }
            update.executeBatch();
        }
        if (books > 0 || music > 0) {
            log.info("Filled title languages: {} non-music set to English, {} music ({} named)",
                    books, music, named);
        }
    }

    private static boolean tableExists(Connection connection, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?")) {
            statement.setString(1, table);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    private static boolean columnExists(Connection connection, String table, String column) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND table_name = ? AND column_name = ?")) {
            statement.setString(1, table);
            statement.setString(2, column);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    private static void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException ex) {
            log.warn("Title language rollback failed: {}", ex.getMessage());
        }
    }
}
