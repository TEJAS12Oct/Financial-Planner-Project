package com.tejas.financialplanner.service.storage;

import com.tejas.financialplanner.exception.StorageException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Stores report PDFs in a local folder instead of S3. Used only by the
 * "local" profile for testing on a developer machine.
 */
public class LocalFileReportStorage implements ReportStorage {

    static final String FOLDER = "local-reports";

    private final Path root;

    public LocalFileReportStorage(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    public StoredReport upload(String filename, byte[] pdf) {
        String key = FOLDER + "/" + filename;
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, pdf);
        } catch (IOException e) {
            throw new StorageException("store PDF in local folder failed", e);
        }
        return new StoredReport(target.toUri().toString(), key);
    }

    @Override
    public byte[] download(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (IOException e) {
            throw new StorageException("read PDF from local folder failed", e);
        }
    }

    @Override
    public String folder() {
        return FOLDER;
    }

    /** Keys are already checked by ReportPaths; this also keeps every file inside the root folder. */
    private Path resolve(String key) {
        Path path = root.resolve(key == null ? "" : key).normalize();
        if (!path.startsWith(root) || path.equals(root)) {
            throw new StorageException("invalid report path", null);
        }
        return path;
    }
}
