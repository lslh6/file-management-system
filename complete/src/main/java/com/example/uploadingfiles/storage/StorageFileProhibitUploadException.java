package com.example.uploadingfiles.storage;

public class StorageFileProhibitUploadException extends RuntimeException {
    public StorageFileProhibitUploadException(String message) {
        super(message);
    }
}
