package com.ecommerce.authuser.kyc.exception;

public class KycStorageUnavailableException extends RuntimeException {
    public KycStorageUnavailableException(Throwable cause) {
        super("KYC object storage unavailable", cause);
    }
}
