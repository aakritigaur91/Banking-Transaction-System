package com.banking.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

    private static final String USER = "root";

    private static final String PASSWORD =
            System.getenv("DB_PASSWORD");

    public static Connection getConnection() throws SQLException {

        String url = System.getProperty(
                "db.url",
                "jdbc:mysql://localhost:3306/banking_system"
        );

        return DriverManager.getConnection(url, USER, PASSWORD);
    }
}