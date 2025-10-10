package se.digg.wallet.rhsm.commons.pake.opaque.server;

import se.digg.crypto.opaque.dto.KE2;

public record EvaluationResponseResult(
    KE2 ke2,
    String pakeSessionId
) {
}
