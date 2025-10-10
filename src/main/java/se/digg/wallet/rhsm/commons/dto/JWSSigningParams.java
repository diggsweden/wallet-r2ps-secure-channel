package se.digg.wallet.rhsm.commons.dto;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSSigner;

public record JWSSigningParams(
    JWSSigner signer,
    JWSAlgorithm algorithm
) {
}
