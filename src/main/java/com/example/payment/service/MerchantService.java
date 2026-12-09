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
package com.example.payment.service;

import com.example.payment.dto.MerchantRequest;
import com.example.payment.dto.MerchantResponse;
import com.example.payment.dto.PageResponse;
import com.example.payment.entity.Merchant;
import com.example.payment.entity.MerchantStatus;
import com.example.payment.exception.ConflictException;
import com.example.payment.exception.ResourceNotFoundException;
import com.example.payment.repository.DailyVolumeView;
import com.example.payment.repository.MerchantRepository;
import com.example.payment.repository.MerchantSummaryView;
import com.example.payment.repository.PaymentRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for merchants.
 */
@Service
@Transactional(readOnly = true)
public class MerchantService {

    private final MerchantRepository merchantRepository;
    private final PaymentRepository paymentRepository;

    /**
     * Constructor injection.
     *
     * @param merchantRepository merchant repository
     * @param paymentRepository  payment repository
     */
    public MerchantService(MerchantRepository merchantRepository, PaymentRepository paymentRepository) {
        this.merchantRepository = merchantRepository;
        this.paymentRepository = paymentRepository;
    }

    /**
     * Pages of lightweight summaries (interface projection).
     *
     * @param status   status filter or {@code null}
     * @param pageable page, size and sort
     * @return one page
     */
    public PageResponse<MerchantSummaryView> summaries(MerchantStatus status, Pageable pageable) {
        return PageResponse.from(merchantRepository.findSummaries(status, pageable), v -> v);
    }

    /**
     * Reads one merchant.
     *
     * @param id merchant id
     * @return the merchant
     */
    public MerchantResponse get(Long id) {
        return MerchantResponse.from(find(id));
    }

    /**
     * Reads one merchant by code.
     *
     * @param code merchant code
     * @return the merchant
     */
    public MerchantResponse getByCode(String code) {
        return merchantRepository.findByMerchantCode(code.toUpperCase(Locale.ROOT)).map(MerchantResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant " + code + " not found"));
    }

    /**
     * Active merchants of a country (named query).
     *
     * @param countryCode country code
     * @return merchants by name
     */
    public List<MerchantResponse> activeByCountry(String countryCode) {
        return merchantRepository.findActiveByCountry(countryCode.toUpperCase(Locale.ROOT)).stream()
                .map(MerchantResponse::from).toList();
    }

    /**
     * Creates a merchant.
     *
     * @param request body validated with the Create group
     * @return the new merchant
     */
    @Transactional
    public MerchantResponse create(MerchantRequest request) {
        if (merchantRepository.existsByMerchantCode(request.merchantCode())) {
            throw new ConflictException("Merchant code " + request.merchantCode() + " already exists");
        }
        Merchant saved = merchantRepository.save(new Merchant(request.merchantCode(), request.name(),
                request.categoryCode(), request.countryCode(), request.settlementCurrency(), request.feeRate()));
        return MerchantResponse.from(saved);
    }

    /**
     * Replaces a merchant (PUT).
     *
     * @param id              merchant id
     * @param request         body validated with the Update group
     * @param expectedVersion version from {@code If-Match}, or {@code null}
     * @return the updated merchant
     */
    @Transactional
    public MerchantResponse replace(Long id, MerchantRequest request, Long expectedVersion) {
        Merchant m = find(id);
        VersionCheck.check(expectedVersion, m);
        m.update(request.name(), request.categoryCode(), request.countryCode(), request.settlementCurrency(),
                request.feeRate());
        m.setStatus(request.status());
        merchantRepository.flush();
        return MerchantResponse.from(m);
    }

    /**
     * Deletes a merchant without payments.
     *
     * @param id              merchant id
     * @param expectedVersion version from {@code If-Match}, or {@code null}
     */
    @Transactional
    public void delete(Long id, Long expectedVersion) {
        Merchant m = find(id);
        VersionCheck.check(expectedVersion, m);
        if (paymentRepository.existsByMerchantId(id)) {
            throw new ConflictException("Merchant " + id + " has payments and cannot be deleted; suspend it instead");
        }
        merchantRepository.delete(m);
    }

    /**
     * Daily volume of one merchant (native query).
     *
     * @param id merchant id
     * @return rows per day and currency
     */
    public List<DailyVolumeView> dailyVolume(Long id) {
        find(id);
        return paymentRepository.dailyVolumeByMerchant(id);
    }

    private Merchant find(Long id) {
        return merchantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant " + id + " not found"));
    }
}
