package com.example.uploadingfiles.storage;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.*;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.example.uploadingfiles.storage.mapper.FileMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileSystemStorageService implements StorageService {

  private static final DateTimeFormatter UPLOAD_TIME_FORMATTER =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private static final String[] SIZE_UNITS = {"B", "KB", "MB", "GB", "TB", "PB", "EB"};

  private final Path rootLocation;
  private final FileMapper fileMapper;

  @Autowired
  public FileSystemStorageService(StorageProperties properties, FileMapper fileMapper) {

    if (properties.getLocation().trim().length() == 0) {
      throw new StorageException("File upload location can not be Empty.");
    }

    this.rootLocation = Paths.get(properties.getLocation());
    this.fileMapper = fileMapper;
  }

  @Override
  public void store(MultipartFile file) {
    try {


      if (file.isEmpty()) {
        throw new StorageException("Failed to store empty file.");
      }
      Path destinationFile = this.rootLocation.resolve(
          Paths.get(file.getOriginalFilename()))
          .normalize().toAbsolutePath();
      if (!destinationFile.getParent().equals(this.rootLocation.toAbsolutePath())) {
        // This is a security check
        throw new StorageException(
            "Cannot store file outside current directory.");
      }
      if (Files.exists(destinationFile)) {
        throw new StorageFileAlreadyExistsException("File already exists.");
      }
      String filename = file.getOriginalFilename();
      String extension = StringUtils.getFilenameExtension(filename);
      if (extension != null) {
        extension = extension.toLowerCase(Locale.ROOT);
      }
      List<String> formats = new ArrayList<>();

      formats.add("png");
      formats.add("jpeg");
      formats.add("jpg");
      formats.add("pdf");
      formats.add("txt");

      if (formats.contains(extension)) {
        try (InputStream inputStream = file.getInputStream()) {
          Files.copy(inputStream, destinationFile);
        }

      } else {
        throw new StorageFileProhibitUploadException("File prohibit uploading.");

      }
      try {
        fileMapper.store(getFileInfo(destinationFile));
      } catch (DataIntegrityViolationException | StorageException e) {
        try {
          // 删除本次刚保存的文件
          Files.deleteIfExists(destinationFile);
        } catch (IOException cleanupError) {
          e.addSuppressed(cleanupError);
          throw new StorageException("入库失败，磁盘文件清理失败", e);
        }

        throw new StorageException("文件信息保存失败", e);
      } catch (DataAccessException e) {
        throw new StorageException("数据库异常，需核对入库结果", e);
      }

    }
    catch (IOException e) {
      throw new StorageException("Failed to store file.", e);
    }

  }

  @Override
  public Stream<Path> loadAll() {
    try {
      return Files.walk(this.rootLocation, 1)
        .filter(path -> !path.equals(this.rootLocation))
        .map(this.rootLocation::relativize);
    }
    catch (IOException e) {
      throw new StorageException("Failed to read stored files", e);
    }

  }

  @Override
  public Path load(String filename) {
    return rootLocation.resolve(filename);
  }

  @Override
  public Resource loadAsResource(String filename) {
    try {
      Path file = load(filename);
      Resource resource = new UrlResource(file.toUri());
      if (resource.exists() || resource.isReadable()) {
        return resource;
      }
      else {
        throw new StorageFileNotFoundException(
            "Could not read file: " + filename);

      }
    }
    catch (MalformedURLException e) {
      throw new StorageFileNotFoundException("Could not read file: " + filename, e);
    }
  }

  @Override
  public void deleteAll() {
    FileSystemUtils.deleteRecursively(rootLocation.toFile());
  }

  @Override
  public void delete(String filename,Long id) {
      try {
        Path destinationFile = this.rootLocation.resolve(
                        filename)
                .normalize().toAbsolutePath();
        if (!destinationFile.getParent().equals(this.rootLocation.toAbsolutePath())) {
          // This is a security check
          throw new StorageException(
                  "Cannot store file outside current directory.");
        }
        boolean result = Files.isRegularFile(
        destinationFile, LinkOption.NOFOLLOW_LINKS);
        if (!result) {
          // 抛出异常，拒绝删除
          throw new StorageFileCanNotDeleteRegularException("文件删除失败");
        }

        String filename2 = fileMapper.findFilenameById(id);

        if(filename.equals(filename2)) {

          Files.delete(destinationFile);   // path 必须是 Path 类型

          fileMapper.delete(id, filename);

        }
      } catch (NoSuchFileException e) {
        throw new StorageFileDeletionFailedException("文件删除失败");
      }
      catch (IOException e) {
        // 其他 IO 错误走这里
        throw new StorageException("Failed to delete file.", e);
      }


  }

  @Override
  public List<String> select(String filename) {
    List<String> result = new ArrayList<>();
    if (filename != null) {
      filename = filename.toLowerCase(Locale.ROOT);
      String keyword = filename.trim().toLowerCase(Locale.ROOT);
      try (Stream<Path> paths = loadAll()) {
        paths.forEach(path -> {
          String originalName = path.getFileName().toString();
          if (originalName.toLowerCase(Locale.ROOT).contains(keyword)) {
            result.add(originalName);
          }
        });


      }



    }
    return result;
  }

  @Override
  public List<FileInfo> listFileInfos(String keyword) {

    return fileMapper.select(keyword);

  }

  @Override
  public void init() {
    try {
      Files.createDirectories(rootLocation);
    }
    catch (IOException e) {
      throw new StorageException("Could not initialize storage", e);
    }
  }

  private FileInfo getFileInfo(Path path) {
    try {
      long size = Files.size(path);
      String uploadTime = Files.getLastModifiedTime(path).toInstant()
          .atZone(ZoneId.systemDefault())
          .format(UPLOAD_TIME_FORMATTER);
      return new FileInfo(
              path.getFileName().toString(),
              formatSize(size),
              uploadTime,
              path.toString(),
              null
      );
    } catch (IOException e) {
      throw new StorageException("Failed to read file information: " + path.getFileName(), e);
    }



  }

  static String formatSize(long size) {
    if (size < 1024) {
      return size + " B";
    }

    double value = size;
    int index = 0;

    while (value >= 1024 && index < SIZE_UNITS.length - 1) {
      value /= 1024;
      index++;
    }

    String formatted = String.format(Locale.ROOT, "%.2f", value);
    // 四舍五入后达到 1024 时继续进位，避免显示“1024.00 KB”。
    if (index < SIZE_UNITS.length - 1 && Double.parseDouble(formatted) >= 1024) {
      value /= 1024;
      index++;
      formatted = String.format(Locale.ROOT, "%.2f", value);
    }
    return formatted + " " + SIZE_UNITS[index];
  }
}
