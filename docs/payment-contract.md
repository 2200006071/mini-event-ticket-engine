# Payment integration contract (Quang)

## Order snapshot

The order snapshot is the immutable checkout data captured before payment:

- id
- eventId
- email
- phone
- tier
- quantity
- totalAmount
- status
- createdAt
- expiresAt

## Payment info

Use one DTO as the payment boundary object:

```java
public record PaymentInfo(
    String transactionId,
    long amount,
    String paymentFingerprint,
    Instant paidAt
) {}
```

## Handoff flow

`SePayWebhook -> SePayGateway -> PaymentInfo -> OrderLifecycleService.confirmPayment(orderId, paymentInfo)`

After the payment is verified, the lifecycle service should publish the paid-order event. The Repository owner handles persistence of Order and Event after successful payment.

## Validation requirements

1. Verify the webhook signature/authentication before trusting its payload.
2. Match the paid amount against the snapshot totalAmount.
3. Verify the payment fingerprint and make transactionId idempotent.
4. Reject expired or already-paid orders; repeated webhook delivery must not create duplicate fulfillment.
5. Set paidAt from the verified provider transaction timestamp when available.
6. Never log secrets, full phone numbers, or email addresses.

## Ownership boundary

Quang owns payment configuration, SePay webhook/gateway integration, payment verification and ticket dispatch. Repository persistence for Order and Event remains with the Repository owner.
