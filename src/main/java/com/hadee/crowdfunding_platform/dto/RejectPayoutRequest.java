package com.hadee.crowdfunding_platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectPayoutRequest(

        @NotBlank(message = "A reason is required when rejecting a payout")
        @Size(max = 500, message = "Reason must be at most 500 characters")
        String reason
) {}