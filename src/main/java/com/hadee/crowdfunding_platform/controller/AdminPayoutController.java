package com.hadee.crowdfunding_platform.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hadee.crowdfunding_platform.dto.PayoutResponse;
import com.hadee.crowdfunding_platform.dto.RejectPayoutRequest;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;
import com.hadee.crowdfunding_platform.security.UserPrincipal;
import com.hadee.crowdfunding_platform.service.PayoutAdminService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/admin/payouts")
@RequiredArgsConstructor
@Tag(name = "Admin: Payouts", description = "Review and release payouts")
public class AdminPayoutController {

    private final PayoutAdminService payoutAdminService;

    // Default = the review queue
    @GetMapping
    public ResponseEntity<List<PayoutResponse>> list(
            @RequestParam(defaultValue = "UNDER_REVIEW") PayoutStatus status) {
        return ResponseEntity.ok(payoutAdminService.list(status));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<PayoutResponse> approve(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                payoutAdminService.approve(principal.id(), id, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<PayoutResponse> reject(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody RejectPayoutRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                payoutAdminService.reject(principal.id(), id, request.reason(),
                        httpRequest.getRemoteAddr()));
    }

    @Operation(summary = "Release an approved payout")
    @PostMapping("/{id}/release")
    public ResponseEntity<PayoutResponse> release(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                payoutAdminService.release(principal.id(), id, httpRequest.getRemoteAddr()));
    }
}