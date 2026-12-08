package com.hadee.crowdfunding_platform.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hadee.crowdfunding_platform.dto.ReasonRequest;
import com.hadee.crowdfunding_platform.dto.RefundApprovalResponse;
import com.hadee.crowdfunding_platform.dto.SuspendedCampaignResponse;
import com.hadee.crowdfunding_platform.security.UserPrincipal;
import com.hadee.crowdfunding_platform.service.CampaignRefundApprovalService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/campaigns")
@RequiredArgsConstructor
public class AdminRefundController {

    private final CampaignRefundApprovalService refundApprovalService;

    // The review list: every suspended campaign, oldest first
    @GetMapping("/suspended")
    public ResponseEntity<List<SuspendedCampaignResponse>> listSuspended() {
        return ResponseEntity.ok(refundApprovalService.listSuspended());
    }

    @PostMapping("/{id}/approve-refund")
    public ResponseEntity<RefundApprovalResponse> approveRefund(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody ReasonRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(refundApprovalService.approveRefund(
                principal.id(), id, request.reason(), httpRequest.getRemoteAddr()));
    }
}