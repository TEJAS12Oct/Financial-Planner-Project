package com.tejas.financialplanner.service.storage;

/** Where generated report PDFs are kept. Implemented by S3; replaced by a fake in tests. */
public interface ReportStorage {

    /** Location of a stored PDF: a public-style URL and the object key. */
    record StoredReport(String url, String key) {
    }

    StoredReport upload(String filename, byte[] pdf);

    byte[] download(String key);

    /** The folder (key prefix) reports are stored under, without slashes; may be empty. */
    String folder();
}
