package com.example.api.notification;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.api.security.AuthenticatedUser;
import com.example.api.notification.NotificationPreferenceService.NotificationPreferencesRequest;
import com.example.api.notification.NotificationPreferenceService.NotificationPreferencesResponse;

/** In-app inbox, preferences, delivery status and unsubscribe links. */
@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationPreferenceService preferenceService;
    private final UnsubscribeService unsubscribeService;

    public NotificationController(NotificationService notificationService,
            NotificationPreferenceService preferenceService,
            UnsubscribeService unsubscribeService) {
        this.notificationService = notificationService;
        this.preferenceService = preferenceService;
        this.unsubscribeService = unsubscribeService;
    }

    @GetMapping
    public List<NotificationResponse> list(@AuthenticationPrincipal AuthenticatedUser principal) {
        return notificationService.listForUser(principal);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal AuthenticatedUser principal) {
        return Map.of("count", notificationService.unreadCount(principal));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        notificationService.markRead(principal, id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@AuthenticationPrincipal AuthenticatedUser principal) {
        notificationService.markAllRead(principal);
    }

    @GetMapping("/preferences")
    public NotificationPreferencesResponse preferences(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return preferenceService.getPreferences(principal);
    }

    @PutMapping("/preferences")
    public NotificationPreferencesResponse updatePreferences(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestBody NotificationPreferencesRequest request) {
        return preferenceService.updatePreferences(principal, request);
    }

    @GetMapping("/deliveries")
    @PreAuthorize("hasRole('ADMIN')")
    public List<NotificationDeliveryResponse> deliveries(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return notificationService.listDeliveries(principal);
    }

    /** Public link from email; turns EMAIL off for the linked event type. */
    @GetMapping(value = "/unsubscribe", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> unsubscribeLink(
            @RequestParam(required = false) String token,
            @RequestParam(required = false) String eventType) {
        return unsubscribe(token, eventType);
    }

    /** RFC 8058 one-click unsubscribe. */
    @PostMapping(value = "/unsubscribe", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> unsubscribeOneClick(
            @RequestParam(required = false) String token,
            @RequestParam(required = false) String eventType) {
        return unsubscribe(token, eventType);
    }

    private ResponseEntity<String> unsubscribe(String token, String eventType) {
        Optional<UUID> userId = unsubscribeService.unsubscribe(token, eventType);
        if (userId.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.TEXT_HTML)
                    .body(page("Unsubscribe link is not valid",
                            "This unsubscribe link is invalid or has expired."));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(page("You are unsubscribed",
                        "You will no longer receive these email notifications. "
                                + "You can change this in your notification settings."));
    }

    private static String page(String title, String message) {
        return "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + title + "</title></head>"
                + "<body style=\"font-family:system-ui,sans-serif;max-width:520px;"
                + "margin:64px auto;padding:0 20px;color:#111\">"
                + "<h1 style=\"font-size:20px\">" + title + "</h1>"
                + "<p style=\"color:#444;line-height:1.5\">" + message + "</p>"
                + "</body></html>";
    }
}
