package com.tejas.financialplanner.util;

import com.tejas.financialplanner.exception.StorageException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.web.util.UriUtils;

/** Report download paths: validating storage keys and building API download paths. */
public final class ReportPaths {

    public static final String DOWNLOAD_PREFIX = "/api/tejas-financial-planner/reports/";

    private ReportPaths() {
    }

    /**
     * Checks a requested report reference: a .pdf key, no "." or ".." segments,
     * and inside the configured folder. Returns the cleaned key.
     */
    public static String validStorageKey(String reference, String folder) {
        String key = reference == null ? "" : reference.trim();
        while (key.startsWith("/")) {
            key = key.substring(1);
        }
        if (key.isEmpty() || !key.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new StorageException("invalid report path", null);
        }
        for (String segment : key.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment) || segment.contains("\\")) {
                throw new StorageException("invalid report path", null);
            }
        }
        if (!folder.isEmpty() && !key.startsWith(folder + "/")) {
            throw new StorageException("invalid report folder", null);
        }
        return key;
    }

    /**
     * API download path for a stored report key or URL; empty when it does
     * not name a PDF. The whole object key is kept, so links work for any
     * configured folder.
     */
    public static String downloadPath(String stored) {
        String value = stored == null ? "" : stored.trim();
        if (value.isEmpty()) {
            return "";
        }
        try {
            String path = new URI(value).getPath();
            if (path != null && !path.isEmpty()) {
                value = path;
            }
        } catch (URISyntaxException e) {
            // Not a URL: treat the value as a plain path.
        }
        value = value.trim();
        while (value.startsWith("/")) {
            value = value.substring(1);
        }
        String apiPrefix = DOWNLOAD_PREFIX.substring(1);
        if (value.startsWith(apiPrefix)) {
            value = value.substring(apiPrefix.length());
        }
        List<String> segments = new ArrayList<>();
        for (String segment : value.split("/")) {
            String clean = segment.trim();
            if (!clean.isEmpty() && !".".equals(clean) && !"..".equals(clean)) {
                segments.add(UriUtils.encodePathSegment(clean, java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        if (segments.isEmpty() || !segments.get(segments.size() - 1).toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return "";
        }
        return DOWNLOAD_PREFIX + String.join("/", segments);
    }
}
