package io.github.brodymccoleman.chat.message;

public final class ConversationIds {

    private ConversationIds () {}

    public static String directMessage (String userA, String userB) {
        if (userA.compareTo(userB) <= 0) {
            return "dm:" + userA + ":" + userB;
        }

        return "dm:" + userB + ":" + userA;
    }
}
