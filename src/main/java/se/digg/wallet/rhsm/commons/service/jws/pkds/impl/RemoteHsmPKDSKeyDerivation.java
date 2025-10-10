package se.digg.wallet.rhsm.commons.service.jws.pkds.impl;

import com.nimbusds.jose.JOSEException;
import java.security.interfaces.ECPublicKey;
import se.digg.wallet.rhsm.commons.api.RpsOpsClientApi;
import se.digg.wallet.rhsm.commons.dto.payload.ByteArrayPayload;
import se.digg.wallet.rhsm.commons.dto.payload.DHRequestPayload;
import se.digg.wallet.rhsm.commons.dto.servicetype.ServiceType;
import se.digg.wallet.rhsm.commons.exception.PakeAuthenticationException;
import se.digg.wallet.rhsm.commons.exception.PakeSessionException;
import se.digg.wallet.rhsm.commons.exception.PayloadParsingException;
import se.digg.wallet.rhsm.commons.exception.ServiceRequestException;
import se.digg.wallet.rhsm.commons.exception.ServiceResponseException;
import se.digg.wallet.rhsm.commons.service.jws.pkds.PKDSSuite;

public class RemoteHsmPKDSKeyDerivation extends AbstractEcdhHkdfKeyDerivation {

  private final RpsOpsClientApi clientApi;
  private final String hsmContext;
  private final String hsmKeyIdentifier;
  private final String sessionId;

  public RemoteHsmPKDSKeyDerivation(final RpsOpsClientApi clientApi, final String hsmContext,
      final String hsmKeyIdentifier,
      final String sessionId) {
    this.clientApi = clientApi;
    this.hsmContext = hsmContext;
    this.hsmKeyIdentifier = hsmKeyIdentifier;
    this.sessionId = sessionId;
  }

  @Override
  public boolean supports(final PKDSSuite suite) {
    return PKDSSuite.ECDH_HKDF_SHA256.equals(suite);
  }

  @Override
  protected byte[] diffieHellman(final ECPublicKey recipientPublicKey)
      throws JOSEException {
    try {
      return clientApi.userAuthenticatedService(ServiceType.HSM_ECDH,
          DHRequestPayload.builder()
              .kid(hsmKeyIdentifier)
              .publicKey(recipientPublicKey)
              .build(),
          hsmContext, sessionId).getPayload(ByteArrayPayload.class).getByteArrayValue();
    } catch (PakeAuthenticationException | ServiceRequestException | PakeSessionException |
        PayloadParsingException |
        ServiceResponseException e) {
      throw new JOSEException("Failed to perform Remote HSM Diffie-Hellman", e);
    }
  }
}
