package com.hadee.crowdfunding_platform.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hadee.crowdfunding_platform.service.RefundService;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor

@Tag(name = "Admin: Refund retry", description = "Retry a failed refund")
public class AdminController {

    private final RefundService refundService;

    // Runs (or retries) the refund of one payment. "NOT_REFUNDABLE" covers: not found,
    // wrong state, already refunded, or the campaign's money is not refundable.
    @PostMapping("/refunds/{transactionId}/retry")
    public ResponseEntity<Map<String, Object>> retryRefund(@PathVariable Long transactionId) {
        RefundService.Outcome outcome = refundService.refundPayment(transactionId);
        return ResponseEntity.ok(Map.of(
                "transactionId", transactionId,
                "outcome", outcome.name()));
    }
}