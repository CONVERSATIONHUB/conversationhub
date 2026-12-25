package com.example.conversationHub.web.controller;

import com.example.conversationHub.service.AccountService;
import com.example.conversationHub.service.CurrentUserService;
import com.example.conversationHub.service.AuditService;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@Validated
public class InitialPasswordController {

    private final AccountService accountService;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public InitialPasswordController(AccountService accountService,
                                     CurrentUserService currentUserService,
                                     AuditService auditService) {
        this.accountService = accountService;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @GetMapping("/account/change-password")
    public String changePasswordForm(Authentication authentication) {
        if (!currentUserService.require(authentication.getName()).isMustChangePassword()) {
            return "redirect:/dashboard";
        }
        return "auth/change-password";
    }

    @PostMapping("/account/change-password")
    public String changePassword(Authentication authentication,
                                 @RequestParam @Size(min = 8, max = 100) String newPassword,
                                 @RequestParam String confirmPassword,
                                 RedirectAttributes redirectAttributes,
                                 Model model) {
        if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("error", "The passwords do not match.");
            return "auth/change-password";
        }
        try {
            accountService.completeRequiredPasswordChange(authentication.getName(), newPassword);
            auditService.record(currentUserService.require(authentication.getName()),
                    "TEMPORARY_PASSWORD_CHANGED", "APP_USER",
                    currentUserService.require(authentication.getName()).getId());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            model.addAttribute("error", ex.getMessage());
            return "auth/change-password";
        }
        redirectAttributes.addFlashAttribute("success", "Your password has been updated.");
        return "redirect:/dashboard";
    }
}
