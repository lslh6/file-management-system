package com.example.uploadingfiles.storage;

public class FileInfo {
    private final String filename;
    private final String fileSize;
    private final String uploadTime;
    private final String path;
    private final Long id;

    public FileInfo(String filename, String fileSize, String uploadTime,String path,Long id) {
        this.filename = filename;
        this.fileSize = fileSize;
        this.uploadTime = uploadTime;
        this.path=path;
        this.id=id;
    }

    public String getFilename() {
        return filename;
    }

    public String getFileSize() {
        return fileSize;
    }

    public String getUploadTime() {
        return uploadTime;
    }

    public String getPath(){return path;}

    public Long getId(){return id;}
}
