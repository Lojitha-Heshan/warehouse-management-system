package com.scwms.procurement.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateSupplierRequest(
        @NotBlank(message = "Supplier code is required")
        @Size(max = 32, message = "Supplier code must not exceed 32 characters")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Supplier code may only contain letters, numbers, hyphens, and underscores")
        String code,

        @NotBlank(message = "Supplier name is required")
        @Size(max = 150, message = "Supplier name must not exceed 150 characters")
        String name,

        @NotBlank(message = "Contact email is required")
        @Email(message = "Contact email must be a valid email address")
        @Size(max = 150, message = "Contact email must not exceed 150 characters")
        String contactEmail,

        @Size(max = 40, message = "Phone number must not exceed 40 characters")
        String phone,

        @Size(max = 1000, message = "Address must not exceed 1000 characters")
        String address
) {
}