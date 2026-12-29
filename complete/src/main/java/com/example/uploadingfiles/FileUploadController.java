package com.example.uploadingfiles;

import java.util.List;
import java.nio.charset.StandardCharsets;

import com.example.uploadingfiles.storage.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class FileUploadController {

  private final StorageService storageService;

  @Autowired
  public FileUploadController(StorageService storageService) {
    this.storageService = storageService;
  }

  @GetMapping("/")
  public String listUploadedFiles(Model model) {

    model.addAttribute("files", storageService.showFileDisplayList(""));

    return "uploadForm";
  }

  @GetMapping("/files/{filename:.+}")
  @ResponseBody
  public ResponseEntity<Resource> serveFile(@PathVariable String filename) {

    Resource file = storageService.loadAsResource(filename);

    if (file == null)
      return ResponseEntity.notFound().build();

    ContentDisposition disposition = ContentDisposition.attachment()
        .filename(file.getFilename(), StandardCharsets.UTF_8).build();
    return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString()).body(file);
  }

  @PostMapping("/")
  public String handleFileUpload(@RequestParam("file") List<MultipartFile> files,
      RedirectAttributes redirectAttributes) {
    UploadResult uploadResults = storageService.store(files);

    redirectAttributes.addFlashAttribute("message",
            "上传成功 " + uploadResults.getSuccessCount()
                    + " 个，失败 " + uploadResults.getFailureCount() + " 个");

    redirectAttributes.addFlashAttribute("errorMessages",
            uploadResults.getErrorMessages());

    return "redirect:/";
  }
  @DeleteMapping("/delete")
  public String delete(@RequestParam String filename,RedirectAttributes redirectAttributes){
    storageService.delete(filename);
    redirectAttributes.addFlashAttribute("message",
            "文件删除成功");

    return "redirect:/";
  }

  @GetMapping("/select")
  public String select(@RequestParam String filename,Model model){

    model.addAttribute("files",storageService.showFileDisplayList(filename));

    return "uploadForm";

  }

  @ExceptionHandler(StorageFileNotFoundException.class)
  public ResponseEntity<?> handleStorageFileNotFound(StorageFileNotFoundException exc) {
    return ResponseEntity.notFound().build();
  }

  @ExceptionHandler(StorageFileAlreadyExistsException.class)
  public String handleStorageFileAlreadyExists(RedirectAttributes redirectAttributes) {
    redirectAttributes.addFlashAttribute("message",
            "文件已存在，请修改文件名后重新上传");

    return "redirect:/";
  }

  @ExceptionHandler(StorageFileFormatIsNotRightException.class)
  public String handleStorageFileFormatIsNotRight(RedirectAttributes redirectAttributes) {
    redirectAttributes.addFlashAttribute("message",
            "不支持该文件类型，请重新选择文件");

    return "redirect:/";
  }
  @ExceptionHandler(StorageFileCanNotBeDeletedException.class)
  public String handleStorageFileCanNotBeDelete(RedirectAttributes redirectAttributes) {
    redirectAttributes.addFlashAttribute("message",
            "文件不存在或已被删除");

    return "redirect:/";
  }

  @ExceptionHandler(StorageFileIsNotOrdinaryException.class)
  public String handleStorageFileIsNotOrdinary(RedirectAttributes redirectAttributes) {
    redirectAttributes.addFlashAttribute("message",
            "路径错误");

    return "redirect:/";
  }
}
