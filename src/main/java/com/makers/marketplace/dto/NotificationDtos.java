package com.makers.marketplace.dto;

import com.makers.marketplace.domain.NotificationType;

import java.time.Instant;

public class NotificationDtos {

    public record NotificationResponse(
            Long id,
            Long orderId,
            NotificationType type,
            String message,
            boolean read,
            Instant createdAt
    ) {}
}
