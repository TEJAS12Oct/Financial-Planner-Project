package com.tejas.financialplanner.security;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** A set of IP addresses and CIDR ranges, matched without DNS lookups. */
final class IpRanges {

    private static final Pattern IP_LITERAL = Pattern.compile("^[0-9a-fA-F:.]+$");

    private record Range(byte[] network, int prefix) {
    }

    private final List<Range> ranges = new ArrayList<>();

    /** Entries were validated at startup (TejasProperties); unparsable ones are ignored. */
    IpRanges(List<String> entries) {
        for (String entry : entries) {
            String value = entry.trim();
            int slash = value.indexOf('/');
            byte[] address = parse(slash < 0 ? value : value.substring(0, slash));
            if (address == null) {
                continue;
            }
            int prefix = slash < 0 ? address.length * 8 : Integer.parseInt(value.substring(slash + 1));
            ranges.add(new Range(address, prefix));
        }
    }

    boolean isEmpty() {
        return ranges.isEmpty();
    }

    boolean contains(String ip) {
        byte[] address = parse(ip);
        if (address == null) {
            return false;
        }
        for (Range range : ranges) {
            if (range.network().length == address.length && matches(range, address)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(Range range, byte[] address) {
        int fullBytes = range.prefix() / 8;
        for (int i = 0; i < fullBytes; i++) {
            if (range.network()[i] != address[i]) {
                return false;
            }
        }
        int remainingBits = range.prefix() % 8;
        if (remainingBits == 0) {
            return true;
        }
        int mask = 0xFF << (8 - remainingBits) & 0xFF;
        return (range.network()[fullBytes] & mask) == (address[fullBytes] & mask);
    }

    /** Parses an IP literal; returns null for anything else (never resolves host names). */
    static byte[] parse(String value) {
        if (value == null || value.isBlank() || !IP_LITERAL.matcher(value.trim()).matches()) {
            return null;
        }
        try {
            byte[] bytes = InetAddress.getByName(value.trim()).getAddress();
            if (bytes.length == 16 && isIpv4Mapped(bytes)) {
                byte[] v4 = new byte[4];
                System.arraycopy(bytes, 12, v4, 0, 4);
                return v4;
            }
            return bytes;
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private static boolean isIpv4Mapped(byte[] bytes) {
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return bytes[10] == (byte) 0xFF && bytes[11] == (byte) 0xFF;
    }
}
