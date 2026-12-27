package com.example.uploadingfiles.storage;

public class StorageFileIsNotOrdinaryException extends RuntimeException {
    public StorageFileIsNotOrdinaryException(String message) {
        super(message);
    }
}
