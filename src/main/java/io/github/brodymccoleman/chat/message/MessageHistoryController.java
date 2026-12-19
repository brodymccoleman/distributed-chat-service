package io.github.brodymccoleman.chat.message;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/messages")
public class MessageHistoryController {

    private static final int MAX_LIMIT = 100;

    private final MessageService messageService;

    public MessageHistoryController(MessageService messageService) {
        this.messageService = messageService;
    }

    @GetMapping
    public MessagePage history(@RequestParam String user,
                               @RequestParam String with,
                               @RequestParam(required = false) UUID after,
                               @RequestParam(defaultValue = "50") int limit) {
        requireValidUsername(user);
        requireValidUsername(with);
        requireValidLimit(limit);
        return messageService.history(user, with, after, limit);
    }

    @GetMapping("/sync")
    public MessagePage sync(@RequestParam String user,
                            @RequestParam UUID after,
                            @RequestParam(defaultValue = "100") int limit) {
        requireValidUsername(user);
        requireValidLimit(limit);
        return messageService.missedMessages(user, after, limit);
    }

    private static void requireValidUsername(String username) {
        if (!Usernames.isValid(username)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid username");
        }
    }

    private static void requireValidLimit(int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be between 1 and " + MAX_LIMIT);
        }
    }
}