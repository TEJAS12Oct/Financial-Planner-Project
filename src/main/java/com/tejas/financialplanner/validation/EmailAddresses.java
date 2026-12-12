package com.tejas.financialplanner.validation;

import java.util.regex.Pattern;

/**
 * Email check for customer addresses.
 *
 * <p>Only a bare address such as {@code name@example.com} is accepted. A
 * display name ({@code Name <a@b.com>}), quoted local parts and IP-literal
 * domains are rejected, so they are never stored or emailed as the address.
 */
public final class EmailAddresses {

    private static final String ATOM = "[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+";
    private static final Pattern ADDRESS = Pattern.compile(ATOM + "(\\." + ATOM + ")*@" + ATOM + "(\\." + ATOM + ")*");
    private static final int MAX_LENGTH = 254;

    private EmailAddresses() {
    }

    public static boolean isValid(String email) {
        return email != null && email.length() <= MAX_LENGTH && ADDRESS.matcher(email).matches();
    }
}
