package io.github.brodymccoleman.chat.message;

import java.util.regex.Pattern;

public final class Usernames {

    private static final Pattern PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{1,50}$");

    private Usernames() {}

    public static boolean isValid (String username) {
        return username != null && PATTERN.matcher(username).matches();
    }
}
