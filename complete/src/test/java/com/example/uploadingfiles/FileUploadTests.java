package com.example.uploadingfiles;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.uploadingfiles.storage.FileDisplay;
import com.example.uploadingfiles.storage.StorageFileNotFoundException;
import com.example.uploadingfiles.storage.StorageService;
import com.example.uploadingfiles.storage.UploadResult;

@WebMvcTest(FileUploadController.class)
public class FileUploadTests {

  @Autowired
  private MockMvc mvc;

  @MockitoBean
  private StorageService storageService;

  @Test
  public void shouldListAllFiles() throws Exception {
    List<FileDisplay> files = List.of(display("first.txt"), display("second.txt"));
    given(this.storageService.showFileDisplayList("")).willReturn(files);

    this.mvc.perform(get("/")).andExpect(status().isOk())
        .andExpect(model().attribute("files", files))
        .andExpect(content().string(containsString("href=\"/files/first.txt\"")))
        .andExpect(content().string(containsString("href=\"/files/second.txt\"")));
  }

  @Test
  public void shouldPassSearchKeywordToService() throws Exception {
    List<FileDisplay> files = List.of(display("java.txt"));
    given(this.storageService.showFileDisplayList("java")).willReturn(files);

    this.mvc.perform(get("/select").param("filename", "java"))
        .andExpect(status().isOk())
        .andExpect(model().attribute("files", files))
        .andExpect(content().string(containsString("href=\"/files/java.txt\"")));
  }

  @Test
  public void shouldSaveUploadedFile() throws Exception {
    MockMultipartFile multipartFile = new MockMultipartFile("file", "test.txt",
        "text/plain", "Spring Framework".getBytes(StandardCharsets.UTF_8));
    UploadResult result = new UploadResult();
    result.setSuccessCount(1);
    given(this.storageService.store(List.of(multipartFile))).willReturn(result);

    this.mvc.perform(multipart("/").file(multipartFile))
        .andExpect(status().isFound())
        .andExpect(flash().attribute("message", "上传成功 1 个，失败 0 个"))
        .andExpect(header().string("Location", "/"));

    then(this.storageService).should().store(List.of(multipartFile));
  }

  @Test
  public void shouldDeleteByFilename() throws Exception {
    this.mvc.perform(delete("/delete").param("filename", "test.txt"))
        .andExpect(status().isFound())
        .andExpect(header().string("Location", "/"));

    then(this.storageService).should().delete("test.txt");
  }

  @Test
  public void should404WhenMissingFile() throws Exception {
    given(this.storageService.loadAsResource("test.txt"))
        .willThrow(new StorageFileNotFoundException("文件不存在"));

    this.mvc.perform(get("/files/test.txt")).andExpect(status().isNotFound());
  }

  private static FileDisplay display(String name) {
    FileDisplay file = new FileDisplay();
    file.setFileName(name);
    return file;
  }
}
