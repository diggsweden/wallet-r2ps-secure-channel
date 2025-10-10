package se.digg.wallet.rhsm.commons.service;

public interface ReplayChecker {

  boolean isReplay(String nonce);
}
