package com.example.uploadingfiles.storage;

import com.example.uploadingfiles.storage.mapper.FileMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.FileSystemUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileSystemStorageService implements StorageService {

  private static final Logger log = LoggerFactory.getLogger(FileSystemStorageService.class);
  private static final Set<String> ALLOWED_EXTENSIONS = Set.of("png", "jpg", "txt", "pdf", "jpeg");
  private static final DateTimeFormatter UPLOAD_TIME = DateTimeFormatter
      .ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

  private final Path rootLocation;
  private final FileMapper fileMapper;

  public FileSystemStorageService(StorageProperties properties, FileMapper fileMapper) {
    if (!StringUtils.hasText(properties.getLocation())) {
      throw new StorageException("上传目录不能为空");
    }
    this.rootLocation = Paths.get(properties.getLocation()).toAbsolutePath().normalize();
    this.fileMapper = fileMapper;
  }

  @Override
  public UploadResult store(List<MultipartFile> files) {
    UploadResult result = new UploadResult();
    int successCount = 0;
    for (MultipartFile file : files) {
      String filename = file.getOriginalFilename();
      try {
        storeOne(file, filename);
        successCount++;
      } catch (FileAlreadyExistsException | DuplicateKeyException e) {
        result.getErrorMessages().add(filename + " — 文件已存在，请修改文件名后重新上传");
      } catch (StorageException | StorageFileFormatIsNotRightException e) {
        result.getErrorMessages().add(filename + " — " + e.getMessage());
      } catch (DataAccessException | IOException e) {
        log.error("保存文件或登记文件信息失败", e);
        result.getErrorMessages().add(filename + " — 文件保存失败");
      }
    }
    result.setSuccessCount(successCount);
    result.setFailureCount(result.getErrorMessages().size());
    return result;
  }

  private void storeOne(MultipartFile file, String filename) throws IOException {
    if (file.isEmpty()) {
      throw new StorageException("不能上传空文件");
    }
    Path destinationFile = load(filename);
    String extension = StringUtils.getFilenameExtension(filename);
    if (extension == null || !ALLOWED_EXTENSIONS.contains(extension.toLowerCase(Locale.ROOT))) {
      throw new StorageFileFormatIsNotRightException("不支持该文件类型，请重新选择文件");
    }

    // 只有本次成功创建了文件，失败时才有权清理它。重名时保留原文件。
    boolean created = false;
    try {
      try (InputStream input = file.getInputStream();
           OutputStream output = Files.newOutputStream(destinationFile, StandardOpenOption.CREATE_NEW)) {
        created = true;
        input.transferTo(output);
      }
      FileDisplay fileDisplay = new FileDisplay();
      fileDisplay.setFileName(filename);
      fileDisplay.setPath(destinationFile.toString());
      fileDisplay.setFileSize(formatSize(Files.size(destinationFile)));
      fileDisplay.setUploadTime(UPLOAD_TIME.format(Files.getLastModifiedTime(destinationFile).toInstant()));
      if (fileMapper.store(fileDisplay) != 1) {
        throw new StorageException("文件信息写入失败");
      }
    } catch (IOException | RuntimeException e) {
      if (created) {
        try {
          Files.deleteIfExists(destinationFile);
        } catch (IOException cleanupError) {
          log.error("写入失败后未能清理本次创建的文件", cleanupError);
          e.addSuppressed(cleanupError);
        }
      }
      throw e;
    }
  }

  private static String formatSize(long bytes) {
    if (bytes < 1024) {
      return bytes + " B";
    }
    String[] units = {"B", "KB", "MB", "GB", "TB"};
    double size = bytes;
    int i = 0;
    while (size >= 1024 && i < units.length - 1) {
      size /= 1024;
      i++;
    }
    return String.format(Locale.ROOT, "%.2f %s", size, units[i]);
  }

  @Override
  public List<FileDisplay> showFileDisplayList(String keyword) {
    return fileMapper.select(keyword == null ? "" : keyword.trim());
  }

  @Override
  public Stream<Path> loadAll() {
    try {
      return Files.list(rootLocation).map(Path::getFileName);
    } catch (IOException e) {
      throw new StorageException("无法读取上传目录", e);
    }
  }

  @Override
  public Path load(String filename) {
    if (!StringUtils.hasText(filename) || filename.contains("/") || filename.contains("\\")
        || filename.contains(":") || filename.equals(".") || filename.equals("..")) {
      throw new StorageException("文件名或路径无效");
    }
    try {
      return rootLocation.resolve(filename);
    } catch (InvalidPathException e) {
      throw new StorageException("文件名或路径无效", e);
    }
  }

  @Override
  public Resource loadAsResource(String filename) {
    try {
      Path file = load(filename);
      if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.isReadable(file)) {
        return new UrlResource(file.toUri());
      }
    } catch (MalformedURLException | StorageException e) {
      throw new StorageFileNotFoundException("无法读取文件", e);
    }
    throw new StorageFileNotFoundException("文件不存在或不可读");
  }

  @Override
  public void deleteAll() {
    FileSystemUtils.deleteRecursively(rootLocation.toFile());
  }

  @Override
  @Transactional
  public void delete(String filename) {
    Path destinationFile;
    try {
      destinationFile = load(filename);
    } catch (StorageException e) {
      throw new StorageFileIsNotOrdinaryException("文件路径无效");
    }
    if (!Files.exists(destinationFile, LinkOption.NOFOLLOW_LINKS)) {
      throw new StorageFileCanNotBeDeletedException("文件不存在或已被删除");
    }
    if (!Files.isRegularFile(destinationFile, LinkOption.NOFOLLOW_LINKS)) {
      throw new StorageFileIsNotOrdinaryException("只能删除普通文件");
    }
    // 先确认记录存在。磁盘删除抛出异常时，事务会回滚数据库删除。
    if (fileMapper.delete(filename) != 1) {
      throw new StorageFileCanNotBeDeletedException("未找到对应的文件记录");
    }
    try {
      Files.delete(destinationFile);
    } catch (IOException e) {
      log.error("从磁盘删除文件失败", e);
      throw new StorageFileCanNotBeDeletedException("文件删除失败");
    }
  }

  @Override
  public void init() {
    try {
      Files.createDirectories(rootLocation);
    } catch (IOException e) {
      throw new StorageException("无法创建上传目录", e);
    }
  }
}
