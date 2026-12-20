package com.payflow.api.service.offline;

import com.payflow.api.dto.offline.OfflineReceiptDto;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Test-only helper simulating an offline ECDSA P-256 device.
 * Replaces the removed payflow-client-android module strictly for backend offline settlement tests.
 */
public class SimulatedOfflineDevice {

    private final String deviceId;
    private final KeyPair keyPair;
    private final OfflineCryptoService cryptoService;

    public SimulatedOfflineDevice(String deviceId, OfflineCryptoService cryptoService) {
        this.deviceId = deviceId;
        this.cryptoService = cryptoService;
        try {
            KeyPairGenerator keyGen = KeyPairGenerator.getInstance("EC");
            keyGen.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
            this.keyPair = keyGen.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to initialize simulated offline device key pair", e);
        }
    }

    public String getDeviceId() {
        return deviceId;
    }

    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
    }

    public PrivateKey getPrivateKey() {
        return keyPair.getPrivate();
    }

    public String signPayload(String canonicalPayload) {
        try {
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initSign(keyPair.getPrivate());
            signature.update(canonicalPayload.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to sign simulated offline payload", e);
        }
    }

    public OfflineReceiptDto createSignedReceipt(UUID txId, UUID allowanceId, UUID senderWalletId,
                                                 UUID receiverWalletId, BigDecimal amount, String currency,
                                                 long counter, String nonce) {
        return createSignedReceipt(txId, allowanceId, senderWalletId, receiverWalletId, amount, currency, counter, nonce, Instant.now());
    }

    public OfflineReceiptDto createSignedReceipt(UUID txId, UUID allowanceId, UUID senderWalletId,
                                                 UUID receiverWalletId, BigDecimal amount, String currency,
                                                 long counter, String nonce, Instant createdAt) {
        String payload = cryptoService.buildTransactionPayload(
                txId, allowanceId, senderWalletId, receiverWalletId, amount, currency, counter, nonce);
        String sig = signPayload(payload);
        return new OfflineReceiptDto(
                txId, allowanceId, senderWalletId, receiverWalletId, amount, currency, counter, nonce, sig, createdAt);
    }
}
