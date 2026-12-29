package com.example.uploadingfiles.storage;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class UploadResult {

    private int successCount;
    private int failureCount;
    private List<String> errorMessages = new ArrayList<>();

}