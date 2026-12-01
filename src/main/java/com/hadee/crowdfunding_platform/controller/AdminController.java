package com.hadee.crowdfunding_platform.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import com.hadee.crowdfunding_platform.service.RefundService;

import lombok.RequiredArgsConstructor;

import com.hadee.crowdfunding_platform.security.UserPrincipal;


@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final RefundService refundService;

    
    // Temporary test endpoint. Real admin APIs (KYC approval, bans, payout
    // review) will be added to this controller in later phases.
    @GetMapping("/ping")
        // Runs (or retries) the refund of one payment. "NOT_REFUNDABLE" covers: not found,
    // wrong state, already refunded, or the campaign's money is not refundable.
    @PostMapping("/refunds/{transactionId}/retry")
    public ResponseEntity<Map<String, Object>> retryRefund(@PathVariable Long transactionId) {
        RefundService.Outcome outcome = refundService.refundPayment(transactionId);
        return ResponseEntity.ok(Map.of(
                "transactionId", transactionId,
                "outcome", outcome.name()));
    }
    public ResponseEntity<Map<String, Object>> ping(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(Map.of(
                "message", "Admin access granted",
                "adminId", principal.id(),
                "email", principal.email()));
    }
}