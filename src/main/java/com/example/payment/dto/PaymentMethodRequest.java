/*
 * Copyright 2026 Debajyoti Nath
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.example.payment.dto;

import com.example.payment.entity.CardBrand;
import com.example.payment.entity.PaymentMethodType;
import com.example.payment.validation.ValidCardDetails;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/customers/{customerId}/payment-methods}.
 *
 * <p><b>No card number, no CVV.</b> The client sends the opaque {@code token} it received from a
 * PCI-certified card vault, plus the display details. The token pattern ({@code tok_} + letters and
 * digits) can never match a card number, and {@code last4} is limited to four digits.</p>
 *
 * <p>{@link ValidCardDetails} is a custom class-level constraint for the cross-field rules.</p>
 *
 * @param type        CARD, BANK_ACCOUNT or WALLET
 * @param token       vault token
 * @param brand       card brand (CARD only)
 * @param last4       last four digits
 * @param expiryMonth expiry month 1-12 (CARD only)
 * @param expiryYear  expiry year (CARD only)
 * @param holderName  name on the card or account
 * @param makeDefault make this the customer's default method
 */
@ValidCardDetails
@Schema(description = "Tokenised payment method. Never send a card number: only a vault token and display details.")
public record PaymentMethodRequest(
        @Schema(example = "CARD") @NotNull PaymentMethodType type,
        @Schema(example = "tok_demoN3wCard0000001", description = "Opaque vault token: tok_ followed by 12-64 letters/digits")
        @NotBlank @Pattern(regexp = "^tok_[A-Za-z0-9]{12,64}$", message = "must be a vault token such as tok_ab12cd34ef56")
        String token,
        @Schema(example = "VISA") CardBrand brand,
        @Schema(example = "1881") @NotBlank @Pattern(regexp = "^\\d{4}$", message = "must be exactly 4 digits") String last4,
        @Schema(example = "11") @Min(1) @Max(12) Integer expiryMonth,
        @Schema(example = "2030") @Min(2000) @Max(2100) Integer expiryYear,
        @Schema(example = "AARAV SHARMA") @Size(max = 120) String holderName,
        @Schema(example = "false") Boolean makeDefault) {
}
