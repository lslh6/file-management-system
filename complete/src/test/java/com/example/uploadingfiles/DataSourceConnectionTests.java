package com.example.uploadingfiles;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class DataSourceConnectionTests {

    @Autowired
    private DataSource dataSource;

    @Test
    void shouldConnectToUploadFilesDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM file_info");
             ResultSet result = statement.executeQuery()) {
            assertEquals("upload_files", connection.getCatalog());
            assertTrue(result.next());
            System.out.println("file_info 当前行数 = " + result.getInt(1));
        }
    }
}