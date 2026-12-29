package com.example.uploadingfiles;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import com.example.uploadingfiles.mapper.FileInfoMapper;
import com.example.uploadingfiles.storage.FileInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.FileSystemUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class FileListIntegrationTests {

  private static final String TEST_PREFIX = "it-";

  @TempDir
  static Path storageLocation;

  @Autowired
  private MockMvc mvc;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Autowired
  private FileInfoMapper fileInfoMapper;

  @DynamicPropertySource
  static void storageProperties(DynamicPropertyRegistry registry) {
    registry.add("storage.location", () -> storageLocation.toString());
  }

  @BeforeEach
  public void cleanState() throws Exception {
    FileSystemUtils.deleteRecursively(storageLocation);
    Files.createDirectories(storageLocation);
    jdbcTemplate.update("DELETE FROM file_info WHERE filename LIKE ?", TEST_PREFIX + "%");
  }

  @AfterEach
  public void cleanDatabase() {
    jdbcTemplate.update("DELETE FROM file_info WHERE filename LIKE ?", TEST_PREFIX + "%");
  }

  private MockMultipartFile textFile(String filename, String content) {
    return new MockMultipartFile("file", filename, "text/plain",
        content.getBytes(StandardCharsets.UTF_8));
  }

  private int countRows(String filename) {
    Integer count = jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM file_info WHERE filename = ?", Integer.class, filename);
    return count == null ? 0 : count;
  }

  @Test
  public void uploadSavesRowAndHomepageSearchUseDatabase() throws Exception {
    String content = "a".repeat(1536);
    mvc.perform(multipart("/").file(textFile("it-report.txt", content)))
        .andExpect(status().isFound())
        .andExpect(redirectedUrl("/"));

    assertThat(storageLocation.resolve("it-report.txt")).exists();

    Map<String, Object> row = jdbcTemplate.queryForMap(
        "SELECT id, filename, file_size, upload_time FROM file_info WHERE filename = ?",
        "it-report.txt");
    assertThat(((Number) row.get("id")).longValue()).isPositive();
    assertThat(row.get("file_size")).isEqualTo("1.50 KB");
    String uploadTime = row.get("upload_time").toString();
    String expectedTime = Files.getLastModifiedTime(storageLocation.resolve("it-report.txt")).toInstant()
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    assertThat(uploadTime).isEqualTo(expectedTime);

    List<FileInfo> mappedRows = fileInfoMapper.selectByKeyword("it-report");
    assertThat(mappedRows).hasSize(1);
    assertThat(mappedRows.get(0).getId()).isNotNull();
    assertThat(mappedRows.get(0).getFilename()).isEqualTo("it-report.txt");
    assertThat(mappedRows.get(0).getFileSize()).isEqualTo("1.50 KB");
    assertThat(mappedRows.get(0).getUploadTime()).isEqualTo(uploadTime);

    mvc.perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("<th>文件名</th>")))
        .andExpect(content().string(containsString("<th>文件大小</th>")))
        .andExpect(content().string(containsString("<th>上传时间</th>")))
        .andExpect(content().string(containsString("it-report.txt")))
        .andExpect(content().string(containsString("1.50 KB")))
        .andExpect(content().string(containsString(uploadTime)));

    mvc.perform(get("/select").param("filename", "REPORT"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("it-report.txt")))
        .andExpect(content().string(containsString("1.50 KB")))
        .andExpect(content().string(containsString(uploadTime)));

    mvc.perform(get("/files/{filename}", "it-report.txt"))
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
            containsString("it-report.txt")))
        .andExpect(content().bytes(content.getBytes(StandardCharsets.UTF_8)));

    // 直接往数据库插入一条没有磁盘文件的记录，首页和搜索仍显示它，证明列表来自数据库
    jdbcTemplate.update("""
        INSERT INTO file_info (filename, file_size, upload_time)
        VALUES (?, ?, ?)
        """, "it-only-in-db.txt", "7 B", "2026-12-28 12:00:00");

    mvc.perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("it-only-in-db.txt")))
        .andExpect(content().string(containsString("7 B")));

    mvc.perform(get("/select").param("filename", "only-in-db"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("it-only-in-db.txt")))
        .andExpect(content().string(not(containsString("it-report.txt"))));

    mvc.perform(get("/files/{filename}", "it-only-in-db.txt"))
        .andExpect(status().isNotFound());
  }

  @Test
  public void uploadFailuresDoNotCreateRecords() throws Exception {
    mvc.perform(multipart("/").file(textFile("it-dup.txt", "12345")))
        .andExpect(status().isFound())
        .andExpect(redirectedUrl("/"));
    assertThat(countRows("it-dup.txt")).isEqualTo(1);

    mvc.perform(multipart("/").file(textFile("it-dup.txt", "changed content")))
        .andExpect(status().isFound())
        .andExpect(redirectedUrl("/"))
        .andExpect(flash().attribute("message", containsString("Failed1")));
    assertThat(countRows("it-dup.txt")).isEqualTo(1);
    assertThat(Files.readString(storageLocation.resolve("it-dup.txt"))).isEqualTo("12345");
    Map<String, Object> row = jdbcTemplate.queryForMap(
        "SELECT file_size FROM file_info WHERE filename = ?", "it-dup.txt");
    assertThat(row.get("file_size")).isEqualTo("5 B");

    mvc.perform(multipart("/").file(textFile("it-bad.exe", "x")))
        .andExpect(status().isFound())
        .andExpect(redirectedUrl("/"))
        .andExpect(flash().attribute("message", containsString("Failed1")));
    assertThat(countRows("it-bad.exe")).isZero();
    assertThat(storageLocation.resolve("it-bad.exe")).doesNotExist();

    mvc.perform(multipart("/").file(textFile("it-empty.txt", "")))
        .andExpect(status().isFound())
        .andExpect(redirectedUrl("/"))
        .andExpect(flash().attribute("message", containsString("Failed1")));
    assertThat(countRows("it-empty.txt")).isZero();
    assertThat(storageLocation.resolve("it-empty.txt")).doesNotExist();
  }

  @Test
  public void mixedBatchOnlySavesSuccessfulFiles() throws Exception {
    mvc.perform(multipart("/")
            .file(textFile("it-ok-1.txt", "12345"))
            .file(textFile("it-bad.exe", "bad"))
            .file(textFile("it-ok-2.txt", "abcde")))
        .andExpect(status().isFound())
        .andExpect(redirectedUrl("/"))
        .andExpect(flash().attribute("message",
            containsString("successfully uploaded 2file And Failed1file")));

    assertThat(countRows("it-ok-1.txt")).isEqualTo(1);
    assertThat(countRows("it-ok-2.txt")).isEqualTo(1);
    assertThat(countRows("it-bad.exe")).isZero();
    assertThat(storageLocation.resolve("it-ok-1.txt")).exists();
    assertThat(storageLocation.resolve("it-ok-2.txt")).exists();
    assertThat(storageLocation.resolve("it-bad.exe")).doesNotExist();

    List<Map<String, Object>> rows = jdbcTemplate.queryForList(
        "SELECT filename FROM file_info WHERE filename LIKE ? ORDER BY filename", TEST_PREFIX + "%");
    assertThat(rows).extracting(r -> r.get("filename"))
        .containsExactly("it-ok-1.txt", "it-ok-2.txt");
  }

  @Test
  public void deleteRemovesFileAndDatabaseRecord() throws Exception {
    mvc.perform(multipart("/").file(textFile("it-del.txt", "delete me")))
        .andExpect(status().isFound());
    mvc.perform(multipart("/").file(textFile("it-keep.txt", "keep me")))
        .andExpect(status().isFound());
    assertThat(countRows("it-del.txt")).isEqualTo(1);

    mvc.perform(delete("/delete").param("filename", "it-del.txt"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/"));

    assertThat(storageLocation.resolve("it-del.txt")).doesNotExist();
    assertThat(countRows("it-del.txt")).isZero();
    assertThat(countRows("it-keep.txt")).isEqualTo(1);
    assertThat(storageLocation.resolve("it-keep.txt")).exists();

    mvc.perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(content().string(not(containsString("it-del.txt"))))
        .andExpect(content().string(containsString("it-keep.txt")));

    mvc.perform(get("/select").param("filename", "it-del"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("暂无文件")));

    mvc.perform(get("/files/{filename}", "it-del.txt"))
        .andExpect(status().isNotFound());
  }

  @Test
  public void searchUsesTrimCaseInsensitiveContainsAndEmptyKeywordReturnsAll() throws Exception {
    mvc.perform(multipart("/").file(textFile("it-Report-2026.txt", "a".repeat(2048))))
        .andExpect(status().isFound());
    mvc.perform(multipart("/").file(textFile("it-other.txt", "other")))
        .andExpect(status().isFound());
    mvc.perform(multipart("/").file(textFile("it-中文报告.txt", "内容")))
        .andExpect(status().isFound());

    mvc.perform(get("/select").param("filename", "report"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("it-Report-2026.txt")))
        .andExpect(content().string(containsString("2.00 KB")))
        .andExpect(content().string(not(containsString("it-other.txt"))));

    mvc.perform(get("/select").param("filename", "  REPORT  "))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("it-Report-2026.txt")))
        .andExpect(content().string(not(containsString("it-other.txt"))));

    mvc.perform(get("/select").param("filename", "中文"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("it-中文报告.txt")));

    mvc.perform(get("/select").param("filename", ""))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("it-Report-2026.txt")))
        .andExpect(content().string(containsString("it-other.txt")))
        .andExpect(content().string(containsString("it-中文报告.txt")));

    mvc.perform(get("/select").param("filename", "%"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("暂无文件")));

    mvc.perform(get("/select").param("filename", "not-found"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("暂无文件")));
  }
}
