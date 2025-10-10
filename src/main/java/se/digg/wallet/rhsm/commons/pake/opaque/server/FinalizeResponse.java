package se.digg.wallet.rhsm.commons.pake.opaque.server;

import java.time.Instant;

public record FinalizeResponse(String pakeSessionId, Instant sessionExpirationTime) {
}
