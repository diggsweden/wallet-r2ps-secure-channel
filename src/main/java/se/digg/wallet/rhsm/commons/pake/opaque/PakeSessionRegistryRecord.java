package se.digg.wallet.rhsm.commons.pake.opaque;

import java.time.Instant;

public interface PakeSessionRegistryRecord {

  String getPakeSessionId();

  String getClientId();

  String getKid();

  Instant getExpirationTime();

  String getContext();
}
