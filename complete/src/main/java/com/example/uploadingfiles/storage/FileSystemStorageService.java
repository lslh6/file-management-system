package com.example.uploadingfiles.storage;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileSystemStorageService implements StorageService {

  private final Path rootLocation;


  @Autowired
  public FileSystemStorageService(StorageProperties properties) {
        
        if(properties.getLocation().trim().length() == 0){
            throw new StorageException("File upload location can not be Empty."); 
        }

    this.rootLocation = Paths.get(properties.getLocation());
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

      //String filename=file.getName();
      //String FileName=StringUtils.getFilenameExtension(filename);

      //int index=filename.lastIndexOf(".");
      //String fileName=filename.substring(index + 1);

      //String lowercaseformatname=FileName.toLowerCase(Locale.ROOT);

      //String lowercaseformatname=fileName.toLowerCase(Locale.ROOT);

      //List<String> AvailableFormatName=List.of("png", "jpg","txt","pdf","jpeg");

      //问题原因上面的传的都是file和之前一样应该用地址

      //这个List用错了这个AvailableFormatName显示5

      //if(!AvailableFormatName.contains(lowercaseformatname)){
        //throw new StorageFileFormatIsNotRightException("不支持该文件类型，请重新选择文件");
      //}
      if (!destinationFile.getParent().equals(this.rootLocation.toAbsolutePath())) {
        // This is a security check
        throw new StorageException(
                "Cannot store file outside current directory.");
      }

      String FileName=StringUtils.getFilenameExtension(String.valueOf(destinationFile));

      if(FileName==null){
        throw new StorageFileFormatIsNotRightException("没有扩展名的文件禁止上传");
      }

      String LowerCaseFormatName=FileName.toLowerCase(Locale.ROOT);

      List<String> AvailableFormatName=List.of("png", "jpg","txt","pdf","jpeg");

      if(!AvailableFormatName.contains(LowerCaseFormatName)){
        throw new StorageFileFormatIsNotRightException("不支持该文件类型，请重新选择文件");
      }

      if(Files.exists(destinationFile)){
        throw new StorageFileAlreadyExistsException("文件已存在，请修改文件名后重新上传");
      }

      try (InputStream inputStream = file.getInputStream()) {
        Files.copy(inputStream, destinationFile);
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
  public void delete(String filename) {
    Path path=Paths.get(filename);
    Path destinationFile = this.rootLocation.resolve(
                    path)
            .normalize().toAbsolutePath();

    if(!Files.exists(destinationFile)){
      throw new StorageFileCanNotBeDeletedException("文件不存在或已被删除");
    }

    if(!Files.isRegularFile(destinationFile, LinkOption.NOFOLLOW_LINKS)){
      throw new StorageFileIsNotOrdinaryException("不是普通文件无法删除");
    }

    if(!rootLocation.toAbsolutePath().normalize().equals(destinationFile.getParent())){
      throw new StorageFileIsNotOrdinaryException("路径错误");
    }
      try {
          Files.delete(destinationFile);
      } catch (IOException e) {
          throw new RuntimeException(e);
      }

  }
  @Override
  public List<String> select(String filename) {
    String a=filename.toLowerCase(Locale.ROOT).trim();
    List<String> names;
    try (Stream<Path> paths = Files.walk(rootLocation, 1)) {
      names = paths
              .filter(path -> !path.equals(rootLocation))
              .map(path -> path.getFileName().toString())
              .collect(Collectors.toList());
    } catch (IOException e) {
      throw new RuntimeException(e);
    }
    List<String> result=new ArrayList<>();
    for (String name : names) {
      if (name.toLowerCase(Locale.ROOT).trim().contains(a)) {
        result.add(name);
      }
    }
    return result;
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
}
