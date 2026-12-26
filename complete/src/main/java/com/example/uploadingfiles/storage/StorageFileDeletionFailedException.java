package com.example.uploadingfiles.storage;

public class StorageFileDeletionFailedException extends RuntimeException {
    public StorageFileDeletionFailedException(String message) {
        super(message);
    }
}
