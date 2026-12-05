package com.viethanh.backend.ai;

import com.viethanh.backend.account.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/ai")
public class ChatController {
    private final ChatService service;
    private final AccountService accounts;
    private final AiRequestGate gate;
    private final boolean requireAuthentication;

    ChatController(ChatService service, AccountService accounts, AiRequestGate gate,
                   @Value("${viethanh.ai.require-auth}") boolean requireAuthentication) {
        this.service = service;
        this.accounts = accounts;
        this.gate = gate;
        this.requireAuthentication = requireAuthentication;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@RequestBody ChatRequest request, HttpServletRequest http) {
        String client = http.getRemoteAddr();
        if (requireAuthentication) {
            try {
                client = accounts.authorize(http.getHeader("Authorization"));
            } catch (ResponseStatusException error) {
                if (error.getStatusCode() != HttpStatus.UNAUTHORIZED) throw error;
                throw new AiException(HttpStatus.UNAUTHORIZED, "AI_AUTH_REQUIRED",
                        "Hãy đăng nhập tài khoản máy chủ Việt Hành để dùng trợ lý AI.", false, 0);
            }
        }
        gate.allow(client);
        return service.chat(request);
    }
}
