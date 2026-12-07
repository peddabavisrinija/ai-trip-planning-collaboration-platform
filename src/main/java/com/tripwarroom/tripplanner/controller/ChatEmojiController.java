package com.tripwarroom.tripplanner.controller;

import com.tripwarroom.tripplanner.service.ChatEmojiCatalog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat/emojis")
public class ChatEmojiController {

    private final ChatEmojiCatalog emojiCatalog;

    public ChatEmojiController(ChatEmojiCatalog emojiCatalog) {
        this.emojiCatalog = emojiCatalog;
    }

    @GetMapping
    public List<ChatEmojiCatalog.EmojiOption> getAllEmojis() {
        return emojiCatalog.getAllEmojis();
    }
}