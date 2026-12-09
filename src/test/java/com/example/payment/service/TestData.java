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

import com.example.payment.entity.CardBrand;
import com.example.payment.entity.Customer;
import com.example.payment.entity.Merchant;
import com.example.payment.entity.Payment;
import com.example.payment.entity.PaymentMethod;
import com.example.payment.entity.PaymentMethodType;
import java.lang.reflect.Field;
import java.math.BigDecimal;

/**
 * Builds unsaved entities for Mockito-based unit tests. Ids are set by reflection because, in production,
 * only Hibernate assigns them.
 */
final class TestData {

    private TestData() {
    }

    static Customer customer(long id) {
        return withId(new Customer("Test User", "user" + id + "@example.com", null, "IN"), id);
    }

    static Merchant merchant(long id) {
        return withId(new Merchant("MER-TEST" + id, "Shop " + id, "5411", "IN", "INR", new BigDecimal("0.0100")), id);
    }

    static PaymentMethod card(long id, Customer owner, int expiryYear) {
        PaymentMethod m = withId(new PaymentMethod(PaymentMethodType.CARD, "tok_testcard00000" + id, CardBrand.VISA,
                "4242", 12, expiryYear, "TEST"), id);
        owner.addPaymentMethod(m);
        return m;
    }

    static Payment payment(long id, String amount) {
        Customer c = customer(1);
        return withId(new Payment(c, merchant(1), card(1, c, 2099), new BigDecimal(amount), "INR",
                "key-" + id + "-0000", "test"), id);
    }

    static <T> T withId(T entity, long id) {
        try {
            Field f = entity.getClass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(entity, id);
            return entity;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
