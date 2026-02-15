package com.ipn.escom.fintech.auth;

import com.google.gson.Gson;
import com.ipn.escom.fintech.common.model.User;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class JwtGenerator {

    private static final String HMAC_ALG = "HmacSHA256";
    private static final Gson gson = new Gson();

    private final byte[] secretKeyBytes;
    private final long tokenTtlMillis;

    public JwtGenerator(String secretKey, long tokenTtlMillis) {
        if (secretKey == null || secretKey.length() < 16) {
            throw new IllegalArgumentException(
                    "La llave secreta debe tener al menos 16 caracteres");
        }
        this.secretKeyBytes = secretKey.getBytes(StandardCharsets.UTF_8);
        this.tokenTtlMillis = tokenTtlMillis;
    }

    /** Genera un JWT con header/payload JSON y firma HS256. */
    public String generateToken(User user) {
        long nowSeconds = System.currentTimeMillis() / 1000L;
        long expSeconds = nowSeconds + tokenTtlMillis / 1000L;

        // Header
        Header header = new Header();
        header.alg = "HS256";
        header.typ = "JWT";

        // Payload
        Payload payload = new Payload();
        payload.sub = user.getCurp();
        payload.iat = nowSeconds;
        payload.exp = expSeconds;

        String headerJson = gson.toJson(header);
        String payloadJson = gson.toJson(payload);

        String headerB64 = base64UrlEncode(headerJson);
        String payloadB64 = base64UrlEncode(payloadJson);

        String unsignedToken = headerB64 + "." + payloadB64;
        String signature = sign(unsignedToken);   // <-- ya no lanza checked

        return unsignedToken + "." + signature;
    }

    /** Valida formato, firma y expiración. */
    public boolean isValid(String token) {
        try {
            ParsedToken parsed = parse(token);
            long nowSec = System.currentTimeMillis() / 1000L;
            return parsed.exp >= nowSec;
        } catch (Exception e) {
            return false;
        }
    }

    /** Regresa la CURP (subject) contenida en el token. */
    public String getCurpFromToken(String token) {
        try {
            ParsedToken parsed = parse(token);
            return parsed.sub;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- Lógica interna ---------- //

    private ParsedToken parse(String token) throws Exception {
        if (token == null) {
            throw new IllegalArgumentException("Token null");
        }

        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Formato de token inválido");
        }

        String headerB64 = parts[0];
        String payloadB64 = parts[1];
        String signature  = parts[2];

        String unsigned = headerB64 + "." + payloadB64;

        // Verificar firma
        String expectedSig = sign(unsigned);  // <-- tampoco lanza checked
        if (!constantTimeEquals(expectedSig, signature)) {
            throw new IllegalArgumentException("Firma inválida");
        }

        // Decodificar payload
        String payloadJson = base64UrlDecode(payloadB64);
        Payload payload = gson.fromJson(payloadJson, Payload.class);
        if (payload == null || payload.sub == null) {
            throw new IllegalArgumentException("Payload inválido");
        }

        return new ParsedToken(payload.sub, payload.exp);
    }

    /** Firma HS256, cualquier error se convierte en IllegalStateException. */
    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            SecretKeySpec keySpec = new SecretKeySpec(secretKeyBytes, HMAC_ALG);
            mac.init(keySpec);
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("Error al firmar JWT", e);
        }
    }

    private String base64UrlEncode(String json) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private String base64UrlDecode(String b64) {
        byte[] decoded = Base64.getUrlDecoder().decode(b64);
        return new String(decoded, StandardCharsets.UTF_8);
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        if (a.length() != b.length()) return false;
        int result = 0;
        for (int i = 0; i < a.length(); i++) {
            result |= a.charAt(i) ^ b.charAt(i);
        }
        return result == 0;
    }

    // ---- modelitos internos ----
    private static class Header {
        String alg;
        String typ;
    }

    private static class Payload {
        String sub;
        long iat;
        long exp;
    }

    private static class ParsedToken {
        final String sub;
        final long exp;
        ParsedToken(String sub, long exp) {
            this.sub = sub;
            this.exp = exp;
        }
    }
}
