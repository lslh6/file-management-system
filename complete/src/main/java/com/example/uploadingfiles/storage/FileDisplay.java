package com.example.uploadingfiles.storage;

import lombok.Data;

@Data
public class FileDisplay {
    private String fileName;
    private String fileSize;
    private String uploadTime;
    private String path;
    private long id;
}
