/*
 * Copyright 2016-2017 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.example.uploadingfiles.storage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import com.example.uploadingfiles.storage.mapper.FileMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class FileSystemStorageServiceTests {

  @TempDir
  Path tempDir;

  private final StorageProperties properties = new StorageProperties();
  private final FileMapper mapper = mock(FileMapper.class);
  private FileSystemStorageService service;

  @BeforeEach
  public void init() {
    properties.setLocation(tempDir.resolve("files").toString());
    when(mapper.store(any(FileDisplay.class))).thenReturn(1);
    service = new FileSystemStorageService(properties, mapper);
    service.init();
  }

  @Test
  public void emptyUploadLocation() {
    properties.setLocation("");
    assertThrows(StorageException.class, () -> new FileSystemStorageService(properties, mapper));
  }

  @Test
  public void loadNonExistent() {
    assertThat(service.load("foo.txt")).doesNotExist();
  }

  @Test
  public void saveAndLoad() throws IOException {
    UploadResult result = service.store(List.of(file("foo.txt")));
    assertThat(result.getSuccessCount()).isEqualTo(1);
    assertThat(result.getFailureCount()).isZero();
    assertThat(result.getErrorMessages()).isEmpty();
    Path saved = service.load("foo.txt");
    assertThat(saved).exists();
    assertThat(Files.readString(saved)).isEqualTo("Hello, World");
    verify(mapper).store(argThat(info -> "foo.txt".equals(info.getFileName())
        && saved.toAbsolutePath().toString().equals(info.getPath())));
  }

  @Test
  public void saveRelativePathNotPermitted() {
    assertRejected("../foo.txt");
    assertThat(tempDir.resolve("foo.txt")).doesNotExist();
  }

  @Test
  public void saveAbsolutePathNotPermitted() {
    Path outside = tempDir.resolve("outside.txt").toAbsolutePath();
    assertRejected(outside.toString());
    assertThat(outside).doesNotExist();
  }

  @Test
  public void shouldRejectBackslashPathsOnAllPlatforms() {
    assertRejected("..\\foo.txt");
    assertThat(tempDir.resolve("foo.txt")).doesNotExist();
  }

  @Test
  public void shouldRejectEmbeddedPathSegments() {
    assertRejected("bar/../foo.txt");
  }

  @Test
  public void shouldKeepOriginalAndContinueAfterDuplicate() throws IOException {
    Path original = service.load("existing.txt");
    Files.writeString(original, "original");
    UploadResult result = service.store(List.of(file("existing.txt"), file("last.txt")));

    assertThat(result.getSuccessCount()).isEqualTo(1);
    assertThat(result.getFailureCount()).isEqualTo(1);
    assertThat(result.getErrorMessages()).singleElement().asString().contains("existing.txt");
    assertThat(Files.readString(original)).isEqualTo("original");
    assertThat(service.load("last.txt")).exists();
    verify(mapper).store(argThat(info -> "last.txt".equals(info.getFileName())));
  }

  @Test
  public void shouldCleanUpFailedInsertAndContinueBatch() {
    when(mapper.store(any(FileDisplay.class)))
        .thenThrow(new DataAccessResourceFailureException("模拟数据库故障"))
        .thenReturn(1);

    UploadResult result = service.store(List.of(file("first.txt"), file("last.txt")));

    assertThat(result.getSuccessCount()).isEqualTo(1);
    assertThat(result.getFailureCount()).isEqualTo(1);
    assertThat(result.getErrorMessages()).singleElement().asString().contains("first.txt");
    assertThat(service.load("first.txt")).doesNotExist();
    assertThat(service.load("last.txt")).exists();
  }

  private void assertRejected(String name) {
    UploadResult result = service.store(List.of(file(name)));
    assertThat(result.getSuccessCount()).isZero();
    assertThat(result.getFailureCount()).isEqualTo(1);
    assertThat(result.getErrorMessages()).hasSize(1);
    assertThat(tempDir.resolve("files")).isEmptyDirectory();
    verifyNoInteractions(mapper);
  }

  private static MockMultipartFile file(String name) {
    return new MockMultipartFile("file", name, MediaType.TEXT_PLAIN_VALUE,
        "Hello, World".getBytes(StandardCharsets.UTF_8));
  }
}
