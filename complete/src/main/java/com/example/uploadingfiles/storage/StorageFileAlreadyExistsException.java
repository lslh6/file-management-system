package com.example.uploadingfiles.storage;

public class StorageFileAlreadyExistsException extends RuntimeException {
    public StorageFileAlreadyExistsException(String message) {
        super(message);
    }
}
