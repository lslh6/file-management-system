package com.example.uploadingfiles.storage;

public class StorageFileCanNotBeDeletedException extends RuntimeException {
    public StorageFileCanNotBeDeletedException(String message) {
        super(message);
    }
}
