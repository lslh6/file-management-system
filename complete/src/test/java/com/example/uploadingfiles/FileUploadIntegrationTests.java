package com.example.uploadingfiles;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.example.uploadingfiles.storage.StorageService;
import com.example.uploadingfiles.storage.UploadResult;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:file_upload_web;MODE=MySQL",
    "spring.datasource.username=sa",
    "spring.datasource.password="
})
@AutoConfigureRestTestClient
public class FileUploadIntegrationTests {

  @Autowired
  private RestTestClient client;

  @MockitoBean
  private StorageService storageService;

  @LocalServerPort
  private int port;

  @Test
  public void shouldUploadFile() throws Exception {
    ClassPathResource resource = new ClassPathResource("testupload.txt", getClass());

    UploadResult result = new UploadResult();
    result.setSuccessCount(1);
    given(this.storageService.store(anyList())).willReturn(result);

    MultiValueMap<String, Object> map = new LinkedMultiValueMap<>();
    map.add("file", resource);

    // 禁止自动跟随重定向，直接验证上传响应和跳转目标。
    ClientHttpRequestFactory requestFactory = ClientHttpRequestFactoryBuilder.jdk()
        .withHttpClientCustomizer(customizer -> customizer.followRedirects(HttpClient.Redirect.NEVER))
        .build();
    RestTestClient noRedirect = RestTestClient
        .bindToServer(requestFactory)
        .baseUrl("http://localhost:" + this.port)
        .build();

    noRedirect.post().uri("/").contentType(MediaType.MULTIPART_FORM_DATA)
        .body(map).exchange()
        .expectStatus().isFound()
        .expectHeader().valueMatches(HttpHeaders.LOCATION, "(?:http://localhost:" + this.port + ")?/");
    then(this.storageService).should().store(argThat(files -> files.size() == 1
        && "testupload.txt".equals(files.get(0).getOriginalFilename())));
  }

  @Test
  public void shouldDownloadFile() {
    ClassPathResource resource = new ClassPathResource("testupload.txt", getClass());
    given(this.storageService.loadAsResource("testupload.txt")).willReturn(resource);

    this.client.get().uri("/files/{filename}", "testupload.txt").exchangeSuccessfully()
        .expectHeader().contentDisposition(ContentDisposition.attachment()
            .filename("testupload.txt", StandardCharsets.UTF_8).build())
        .expectBody(String.class)
        .isEqualTo("Spring Framework");
  }

}
