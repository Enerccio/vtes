package com.github.enerccio.vtes.app.decks;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

/** The part of a link that nobody can guess: 192 bits, as 32 characters that need no escaping in an address. */
public final class Tokens {

    private static final int BYTES = 24;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{32}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private Tokens() {
    }

    public static String make() {
        byte[] bytes = new byte[BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Whether it can be one at all. */
    public static boolean is(String token) {
        return token != null && TOKEN.matcher(token).matches();
    }
}
