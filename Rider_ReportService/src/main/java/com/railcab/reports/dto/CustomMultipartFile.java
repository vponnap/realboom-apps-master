package com.railcab.reports.dto;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

import org.springframework.web.multipart.MultipartFile;

/**
 * A custom implementation of Spring's MultipartFile interface.
 * Useful for creating an in-memory MultipartFile from byte arrays
 * (e.g., when you need to upload files programmatically without an actual file on disk).
 */
public class CustomMultipartFile implements MultipartFile {

    private final byte[] content;           // File content as byte array
    private final String name;              // Form field name
    private final String originalFilename;  // Original file name (as uploaded)
    private final String contentType;       // MIME type of the file

    public CustomMultipartFile(byte[] content, String name, String originalFilename, String contentType) {
        this.content = content;
        this.name = name;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getOriginalFilename() {
        return originalFilename;
    }

    @Override
    public String getContentType() {
        return contentType;
    }

    @Override
    public boolean isEmpty() {
        return content == null || content.length == 0;
    }

    @Override
    public long getSize() {
        return content.length;
    }

    @Override
    public byte[] getBytes() {
        return content;
    }

    @Override
    public InputStream getInputStream() {
        return new ByteArrayInputStream(content);
    }

    @Override
    public void transferTo(File dest) throws IOException {
        // Write the in-memory byte array to the provided file on disk
        try (FileOutputStream out = new FileOutputStream(dest)) {
            out.write(content);
        }
    }
}
