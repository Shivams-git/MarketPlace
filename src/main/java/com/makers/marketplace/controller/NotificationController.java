package com.makers.marketplace.controller;

import com.makers.marketplace.dto.NotificationDtos.NotificationResponse;
import com.makers.marketplace.security.AuthenticatedUser;
import com.makers.marketplace.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Notifications", description = "In-app notifications for order fulfilment events")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @Operation(summary = "List in-app notifications for the authenticated user")
    public ResponseEntity<List<NotificationResponse>> list(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return ResponseEntity.ok(notificationService.getNotifications(user.getId(), unreadOnly));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark a single notification as read")
    public ResponseEntity<NotificationResponse> markRead(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long id) {
        return ResponseEntity.ok(notificationService.markAsRead(user.getId(), id));
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all unread notifications as read")
    public ResponseEntity<Map<String, Integer>> markAllRead(@AuthenticationPrincipal AuthenticatedUser user) {
        int updated = notificationService.markAllAsRead(user.getId());
        return ResponseEntity.ok(Map.of("markedRead", updated));
    }
}
