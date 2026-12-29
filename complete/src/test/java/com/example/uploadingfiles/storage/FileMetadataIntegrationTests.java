package com.example.uploadingfiles.storage;

import com.example.uploadingfiles.storage.mapper.FileMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class FileMetadataIntegrationTests {
  @TempDir
  static Path directory;

  @DynamicPropertySource
  static void testSettings(DynamicPropertyRegistry registry) {
    // 测试使用独立内存库和临时目录，避免读写本机的练习数据。
    registry.add("storage.location", directory::toString);
    registry.add("spring.datasource.url", () -> "jdbc:h2:mem:metadata;MODE=MySQL");
    registry.add("spring.datasource.username", () -> "sa");
    registry.add("spring.datasource.password", () -> "");
  }

  @Autowired StorageService service;
  @Autowired FileMapper fileMapper;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void createTable() {
    jdbc.execute("""
        CREATE TABLE IF NOT EXISTS file_display (
          id BIGINT AUTO_INCREMENT PRIMARY KEY,
          file_name VARCHAR(255) NOT NULL UNIQUE,
          file_size VARCHAR(32) NOT NULL,
          upload_time DATETIME NOT NULL,
          path VARCHAR(1024) NOT NULL
        )
        """);
  }

  @Test
  void uploadSearchAndDelete() throws IOException {
    String name = "Java_笔记.txt";
    UploadResult result = service.store(List.of(
        file(name, 1536), file("bad.exe", 2), file("empty.txt", 0), file("last.txt", 4)));
    assertThat(result.getSuccessCount()).isEqualTo(2);
    assertThat(result.getFailureCount()).isEqualTo(2);
    assertThat(service.showFileDisplayList("")).extracting(FileDisplay::getFileName)
        .containsExactly(name, "last.txt");
    FileDisplay saved = service.showFileDisplayList("  JAVA ").get(0);
    assertThat(saved.getFileName()).isEqualTo(name);
    assertThat(saved.getId()).isPositive();
    assertThat(saved.getFileSize()).isEqualTo("1.50 KB");
    assertThat(saved.getUploadTime()).matches("[0-9-]{10} [0-9:]{8}");
    assertThat(Files.size(Path.of(saved.getPath()))).isEqualTo(1536);
    assertThat(service.showFileDisplayList("_")).hasSize(1);
    assertThat(service.showFileDisplayList("%")).isEmpty();
    service.delete(name);
    assertThat(directory.resolve(name)).doesNotExist();
    assertThat(fileMapper.select("java")).isEmpty();
    service.delete("last.txt");
  }

  @Test
  void listUsesDatabaseAndFailedInsertDoesNotLeaveNewFile() {
    FileDisplay existing = new FileDisplay();
    existing.setFileName("registered.txt");
    existing.setPath("original");
    existing.setFileSize("5 B");
    existing.setUploadTime("2026-12-29 12:00:00");
    assertThat(fileMapper.store(existing)).isEqualTo(1);
    try {
      assertThat(service.showFileDisplayList("registered")).extracting(FileDisplay::getFileName)
          .containsExactly("registered.txt");
      UploadResult result = service.store(List.of(file("registered.txt", 5)));
      assertThat(result.getFailureCount()).isEqualTo(1);
      assertThat(directory.resolve("registered.txt")).doesNotExist();
      assertThat(fileMapper.select("registered").get(0).getPath()).isEqualTo("original");
    } finally {
      fileMapper.delete("registered.txt");
    }
  }

  @Test
  void missingRowDoesNotRemoveLocalFile() throws IOException {
    Path local = Files.writeString(directory.resolve("local.txt"), "保留原文件");
    assertThrows(StorageFileCanNotBeDeletedException.class, () -> service.delete("local.txt"));
    assertThat(Files.readString(local)).isEqualTo("保留原文件");
  }

  private MockMultipartFile file(String name, int bytes) {
    return new MockMultipartFile("file", name, "text/plain", new byte[bytes]);
  }
}
