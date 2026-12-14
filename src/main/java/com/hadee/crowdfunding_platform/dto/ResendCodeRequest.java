package com.hadee.crowdfunding_platform.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record ResendCodeRequest(

        @NotBlank(message = "Email is required")
        @Email(message = "Email format is invalid")
        String email
) {}
