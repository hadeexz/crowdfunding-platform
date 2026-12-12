package com.hadee.crowdfunding_platform.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hadee.crowdfunding_platform.dto.CampaignModerationResponse;
import com.hadee.crowdfunding_platform.dto.ReasonRequest;
import com.hadee.crowdfunding_platform.dto.UserModerationResponse;
import com.hadee.crowdfunding_platform.security.UserPrincipal;
import com.hadee.crowdfunding_platform.service.ModerationService;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "Admin: Moderation", description = "Suspend campaigns and ban users")
public class AdminModerationController {

    private final ModerationService moderationService;

    @PostMapping("/campaigns/{id}/suspend")
    public ResponseEntity<CampaignModerationResponse> suspendCampaign(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody ReasonRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(moderationService.suspendCampaign(
                principal.id(), id, request.reason(), httpRequest.getRemoteAddr()));
    }

    @PostMapping("/campaigns/{id}/unsuspend")
    public ResponseEntity<CampaignModerationResponse> unsuspendCampaign(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(moderationService.unsuspendCampaign(
                principal.id(), id, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/users/{id}/ban")
    public ResponseEntity<UserModerationResponse> banUser(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody ReasonRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(moderationService.banUser(
                principal.id(), id, request.reason(), httpRequest.getRemoteAddr()));
    }

    @PostMapping("/users/{id}/unban")
    public ResponseEntity<UserModerationResponse> unbanUser(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(moderationService.unbanUser(
                principal.id(), id, httpRequest.getRemoteAddr()));
    }
}
