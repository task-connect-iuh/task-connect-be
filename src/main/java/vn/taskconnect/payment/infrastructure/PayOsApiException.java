package vn.taskconnect.payment.infrastructure;

/** PayOS tra ve response hop le nhung code khac "00" (that bai nghiep vu), hoac goi HTTP loi ky thuat - xem PayOsClient.unwrap(). */
public class PayOsApiException extends RuntimeException {

    public PayOsApiException(String operation, String payOsCode, String payOsDesc) {
        super("PayOS " + operation + " that bai: code=" + payOsCode + ", desc=" + payOsDesc);
    }

    public PayOsApiException(String operation, Throwable cause) {
        super("PayOS " + operation + " loi ky thuat: " + cause.getMessage(), cause);
    }
}
