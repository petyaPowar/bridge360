package ru.bridge360.db;

import java.sql.SQLException;

public final class DatabaseException extends RuntimeException {

    public DatabaseException(SQLException cause) {
        super(cause.getMessage(), cause);
    }
}
