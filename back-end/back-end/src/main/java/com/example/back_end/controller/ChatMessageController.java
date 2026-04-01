package com.example.back_end.controller;

import com.example.back_end.model.ChatMessage;
import com.example.back_end.service.ChatMessageService;
import com.example.back_end.service.ChatMessageService.Interlocutor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
@CrossOrigin("*")
public class ChatMessageController {

    private final ChatMessageService chatMessageService;

    public ChatMessageController(ChatMessageService chatMessageService) {
        this.chatMessageService = chatMessageService;
    }

    @PostMapping("/send")
    public ChatMessage sendMessage(@RequestBody ChatMessage message) {
        return chatMessageService.sendMessage(message);
    }

    @GetMapping("/conversation/{userId}/{partnerId}")
    public List<ChatMessage> getConversation(@PathVariable String userId, @PathVariable String partnerId) {
        return chatMessageService.getMessages(userId, partnerId);
    }

    @GetMapping("/interlocutors/{userId}/{role}")
    public List<Interlocutor> getInterlocutors(@PathVariable String userId, @PathVariable String role) {
        return chatMessageService.getInterlocutors(userId, role);
    }

    @GetMapping("/all-my-messages/{userId}")
    public List<ChatMessage> getAllMyMessages(@PathVariable String userId) {
        return chatMessageService.getAllMyMessages(userId);
    }
}
