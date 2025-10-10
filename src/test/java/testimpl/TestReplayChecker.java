package testimpl;

import se.digg.wallet.rhsm.commons.service.ReplayChecker;

public class TestReplayChecker implements ReplayChecker {
  @Override
  public boolean isReplay(String nonce) {
    return false;
  }
}
