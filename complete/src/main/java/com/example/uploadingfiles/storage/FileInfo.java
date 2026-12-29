package com.example.uploadingfiles.storage;

public class FileInfo {
    private Long id;
    private String filename;
    private String fileSize;
    private String uploadTime;

    public FileInfo() {
    }

    public FileInfo(String filename, String fileSize, String uploadTime) {
        this.filename = filename;
        this.fileSize = fileSize;
        this.uploadTime = uploadTime;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFilename() {
        return filename;
    }

    public void setFilename(String filename) {
        this.filename = filename;
    }

    public String getFileSize() {
        return fileSize;
    }

    public void setFileSize(String fileSize) {
        this.fileSize = fileSize;
    }

    public String getUploadTime() {
        return uploadTime;
    }

    public void setUploadTime(String uploadTime) {
        this.uploadTime = uploadTime;
    }
}
