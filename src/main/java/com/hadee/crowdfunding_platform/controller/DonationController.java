package com.hadee.crowdfunding_platform.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hadee.crowdfunding_platform.dto.CreateDonationRequest;
import com.hadee.crowdfunding_platform.dto.DonationOrderResponse;
import com.hadee.crowdfunding_platform.dto.MyDonationResponse;
import com.hadee.crowdfunding_platform.dto.PageResponse;
import com.hadee.crowdfunding_platform.dto.PaymentVerificationResponse;
import com.hadee.crowdfunding_platform.dto.VerifyPaymentRequest;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.security.UserPrincipal;
import com.hadee.crowdfunding_platform.service.DonationQueryService;
import com.hadee.crowdfunding_platform.service.DonationService;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/donations")
@Tag(name = "Donations", description = "Donate and view your donations")
public class DonationController {

    private final DonationService donationService;
    private final DonationQueryService donationQueryService;

    public DonationController(DonationService donationService,
                              DonationQueryService donationQueryService) {
        this.donationService = donationService;
        this.donationQueryService = donationQueryService;
    }

    @Operation(summary = "Start a donation and get a payment order")
    @PostMapping
    public ResponseEntity<DonationOrderResponse> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateDonationRequest request) {
        DonationOrderResponse response = donationService.createDonation(principal.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify")
    public ResponseEntity<PaymentVerificationResponse> verify(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody VerifyPaymentRequest request) {
        return ResponseEntity.ok(donationService.verifyPayment(principal.id(), request));
    }

    // Private: only the logged-in donor's own donations
    @GetMapping("/my")
    public ResponseEntity<PageResponse<MyDonationResponse>> myDonations(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) DonationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return ResponseEntity.ok(PageResponse.from(
                donationQueryService.listMine(principal.id(), status, page, size)));
    }
}