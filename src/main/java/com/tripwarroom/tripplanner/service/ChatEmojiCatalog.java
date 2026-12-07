package com.tripwarroom.tripplanner.service;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ChatEmojiCatalog {

    public record EmojiOption(
        String emoji,
        String name,
        String category
    ) {}

    private static final List<EmojiOption> EMOJIS = List.of(
        new EmojiOption("👍", "Thumbs up", "Reactions"),
        new EmojiOption("👎", "Thumbs down", "Reactions"),
        new EmojiOption("❤️", "Red heart", "Reactions"),
        new EmojiOption("🔥", "Fire", "Reactions"),
        new EmojiOption("👏", "Clapping", "Reactions"),
        new EmojiOption("🙌", "Raised hands", "Reactions"),
        new EmojiOption("🎉", "Party popper", "Celebration"),
        new EmojiOption("🥳", "Partying face", "Celebration"),
        new EmojiOption("🎊", "Confetti ball", "Celebration"),
        new EmojiOption("😀", "Grinning face", "Faces"),
        new EmojiOption("😂", "Laughing", "Faces"),
        new EmojiOption("🤣", "Rolling laughing", "Faces"),
        new EmojiOption("😍", "Heart eyes", "Faces"),
        new EmojiOption("🥰", "Smiling with hearts", "Faces"),
        new EmojiOption("😊", "Smiling face", "Faces"),
        new EmojiOption("😎", "Cool face", "Faces"),
        new EmojiOption("🤔", "Thinking", "Faces"),
        new EmojiOption("😮", "Surprised", "Faces"),
        new EmojiOption("😢", "Crying", "Faces"),
        new EmojiOption("😭", "Loudly crying", "Faces"),
        new EmojiOption("😡", "Angry", "Faces"),
        new EmojiOption("🙏", "Thank you", "Gestures"),
        new EmojiOption("💯", "Hundred points", "Gestures"),
        new EmojiOption("✨", "Sparkles", "Gestures"),
        new EmojiOption("❤️‍🔥", "Heart on fire", "Gestures"),
        new EmojiOption("✈️", "Airplane", "Travel"),
        new EmojiOption("🏖️", "Beach", "Travel"),
        new EmojiOption("🏔️", "Mountain", "Travel"),
        new EmojiOption("🗺️", "World map", "Travel"),
        new EmojiOption("📍", "Location pin", "Travel"),
        new EmojiOption("🍕", "Pizza", "Food"),
        new EmojiOption("☕", "Coffee", "Food")
    );

    public List<EmojiOption> getAllEmojis() {
        return EMOJIS;
    }

    public boolean isSupported(String emoji) {
        return EMOJIS.stream()
            .anyMatch(option -> option.emoji().equals(emoji));
    }
}