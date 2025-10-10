package se.digg.wallet.rhsm.commons.pake.opaque.client;

public interface OpaqueClientRegistry {

  void putClientRegistrationRecord(byte[] sessionId, byte[] registrationRecord);

  byte[] getClientRegistrationRecord(byte[] sessionId);

}
