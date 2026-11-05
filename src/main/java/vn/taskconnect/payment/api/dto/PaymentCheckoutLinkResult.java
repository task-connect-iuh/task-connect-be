package vn.taskconnect.payment.api.dto;

/** Ket qua tao 1 payment-request PayOS generic - xem Javadoc PaymentFacade.createGenericCheckoutLink(). */
public record PaymentCheckoutLinkResult(String payosOrderCode, String checkoutUrl) {
}
