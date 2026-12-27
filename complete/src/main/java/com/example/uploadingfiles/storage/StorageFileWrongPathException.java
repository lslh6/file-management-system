package com.example.uploadingfiles.storage;

public class StorageFileWrongPathException extends RuntimeException {
    public StorageFileWrongPathException(String message) {
        super(message);
    }
}
