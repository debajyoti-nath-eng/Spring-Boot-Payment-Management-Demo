Feature: Payment Management API
  The payment API supports idempotent operations, payment lifecycle transitions,
  structured validation errors and reporting over HTTP.

  Background:
    Given the payment API is available

  Scenario: Creating a payment is idempotent
    When I create a payment for "40.00" with idempotency key "cucumber-create"
    Then the response status is 201
    And the response contains a payment id
    When I retry the payment request
    Then the response status is 200
    And the response indicates an idempotent replay
    And the response contains the original payment id

  Scenario: A payment can be authorized captured refunded and settled
    When I create a payment for "40.00" with idempotency key "cucumber-lifecycle"
    Then the response status is 201
    When I authorize the payment
    Then the response status is 200
    And the payment status is "AUTHORIZED"
    When I capture "30.00" from the payment
    Then the response status is 200
    And the payment status is "CAPTURED"
    When I refund "10.00" from the payment
    Then the response status is 201
    When I settle the payment
    Then the response status is 200
    And the payment status is "SETTLED"
    When I read the payment ledger
    Then the response status is 200
    And the ledger contains the complete payment lifecycle

  Scenario: Invalid payment data returns a validation problem
    When I submit a payment with an invalid amount
    Then the response status is 400
    And the response is an RFC 9457 validation problem

  Scenario: Payment status report includes settled payments
    When I request the payment status report
    Then the response status is 200
    And the report includes settled payments
