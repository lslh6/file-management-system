package com.example.uploadingfiles.storage;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Random;

import com.example.uploadingfiles.mapper.FileInfoMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class FileSystemStorageServiceTests {

  private StorageProperties properties = new StorageProperties();

  private FileInfoMapper fileInfoMapper;

  private FileSystemStorageService service;

  @BeforeEach
  public void init() {
    properties.setLocation("target/files/" + Math.abs(new Random().nextLong()));
    fileInfoMapper = mock(FileInfoMapper.class);
    service = new FileSystemStorageService(properties, fileInfoMapper);
    service.init();
  }

  @Test
  public void emptyUploadLocation() {
    properties.setLocation("");
    assertThrows(StorageException.class, () -> {
      new FileSystemStorageService(properties, fileInfoMapper);
    });
  }

  @Test
  public void loadNonExistent() {
    assertThat(service.load("foo.txt")).doesNotExist();
  }

  @Test
  public void saveAndLoad() {
    service.store(new MockMultipartFile("foo", "foo.txt", MediaType.TEXT_PLAIN_VALUE,
        "Hello, World".getBytes()));
    assertThat(service.load("foo.txt")).exists();
    verify(fileInfoMapper).insert(any(FileInfo.class));
  }

  @Test
  public void saveRelativePathNotPermitted() {
    assertThrows(StorageException.class, () -> {
      service.store(new MockMultipartFile("foo", "../foo.txt",
          MediaType.TEXT_PLAIN_VALUE, "Hello, World".getBytes()));
    });
    verify(fileInfoMapper, never()).insert(any(FileInfo.class));
  }

  @Test
  public void saveAbsolutePathNotPermitted() {
    assertThrows(StorageException.class, () -> {
      service.store(new MockMultipartFile("foo", "/etc/passwd",
          MediaType.TEXT_PLAIN_VALUE, "Hello, World".getBytes()));
    });
    verify(fileInfoMapper, never()).insert(any(FileInfo.class));
  }

  @Test
  @EnabledOnOs({OS.LINUX})
  public void saveAbsolutePathInFilenamePermitted() {
    // Unix file systems (e.g. ext4) allow backslash '\' in file names.
    String fileName = "\\etc\\passwd.txt";
    service.store(new MockMultipartFile(fileName, fileName,
        MediaType.TEXT_PLAIN_VALUE, "Hello, World".getBytes()));
    assertTrue(Files.exists(
        Paths.get(properties.getLocation()).resolve(Paths.get(fileName))));
  }

  @Test
  public void savePermitted() {
    service.store(new MockMultipartFile("foo", "bar/../foo.txt",
        MediaType.TEXT_PLAIN_VALUE, "Hello, World".getBytes()));
    assertThat(service.load("foo.txt")).exists();
  }

  @Test
  public void storeInsertsFormattedFileInfo() throws Exception {
    service.store(new MockMultipartFile("foo", "report.txt",
        MediaType.TEXT_PLAIN_VALUE, "12345".getBytes()));

    ArgumentCaptor<FileInfo> captor = ArgumentCaptor.forClass(FileInfo.class);
    verify(fileInfoMapper).insert(captor.capture());
    FileInfo saved = captor.getValue();
    String expectedTime = Files.getLastModifiedTime(service.load("report.txt")).toInstant()
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

    assertThat(saved.getFilename()).isEqualTo("report.txt");
    assertThat(saved.getFileSize()).isEqualTo("5 B");
    assertThat(saved.getUploadTime()).isEqualTo(expectedTime);
  }

  @Test
  public void storeDoesNotInsertForRejectedFiles() {
    assertThrows(StorageFileProhibitUploadException.class, () -> {
      service.store(new MockMultipartFile("foo", "bad.exe",
          MediaType.APPLICATION_OCTET_STREAM_VALUE, "bad".getBytes()));
    });
    assertThrows(StorageException.class, () -> {
      service.store(new MockMultipartFile("foo", "empty.txt",
          MediaType.TEXT_PLAIN_VALUE, new byte[0]));
    });

    verify(fileInfoMapper, never()).insert(any(FileInfo.class));
    assertThat(service.load("bad.exe")).doesNotExist();
    assertThat(service.load("empty.txt")).doesNotExist();
  }

  @Test
  public void storeDoesNotInsertDuplicate() throws Exception {
    service.store(new MockMultipartFile("foo", "dup.txt",
        MediaType.TEXT_PLAIN_VALUE, "first".getBytes()));

    assertThrows(StorageFileAlreadyExistsException.class, () -> {
      service.store(new MockMultipartFile("foo", "dup.txt",
          MediaType.TEXT_PLAIN_VALUE, "second".getBytes()));
    });

    verify(fileInfoMapper, times(1)).insert(any(FileInfo.class));
    assertThat(Files.readString(service.load("dup.txt"))).isEqualTo("first");
  }

  @Test
  public void storeRemovesFileWhenDatabaseInsertFails() {
    doThrow(new RuntimeException("db down")).when(fileInfoMapper).insert(any(FileInfo.class));

    assertThrows(StorageException.class, () -> {
      service.store(new MockMultipartFile("foo", "report.txt",
          MediaType.TEXT_PLAIN_VALUE, "12345".getBytes()));
    });

    assertThat(service.load("report.txt")).doesNotExist();
  }

  @Test
  public void listFileInfosQueriesDatabaseByKeyword() {
    List<FileInfo> rows = List.of(
        new FileInfo("report.txt", "5 B", "2026-12-28 13:04:05"));
    when(fileInfoMapper.selectByKeyword("REPORT")).thenReturn(rows);

    assertThat(service.listFileInfos("REPORT")).isEqualTo(rows);
    verify(fileInfoMapper).selectByKeyword("REPORT");
  }

  @Test
  public void deleteRemovesFileAndDatabaseRecord() {
    service.store(new MockMultipartFile("foo", "delete.txt",
        MediaType.TEXT_PLAIN_VALUE, "delete me".getBytes()));

    service.delete("delete.txt");

    assertThat(service.load("delete.txt")).doesNotExist();
    verify(fileInfoMapper).deleteByFilename("delete.txt");
  }
}
