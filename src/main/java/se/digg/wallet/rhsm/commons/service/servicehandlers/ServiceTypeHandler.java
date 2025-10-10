package se.digg.wallet.rhsm.commons.service.servicehandlers;

import se.digg.wallet.rhsm.commons.dto.ServiceRequest;
import se.digg.wallet.rhsm.commons.dto.payload.ExchangePayload;
import se.digg.wallet.rhsm.commons.dto.servicetype.ServiceType;
import se.digg.wallet.rhsm.commons.exception.ServiceRequestHandlingException;
import se.digg.wallet.rhsm.commons.pake.opaque.server.ServerPakeRecord;
import se.digg.wallet.rhsm.commons.service.ClientPublicKeyRecord;

public interface ServiceTypeHandler {

  boolean supports(final ServiceType serviceType, final String context);

  ExchangePayload<?> processServiceRequest(ServiceRequest serviceRequest,
      ServerPakeRecord pakeSession, byte[] decryptedPayload,
      ClientPublicKeyRecord clientPublicKeyRecord, ServiceType serviceType)
      throws ServiceRequestHandlingException;

}
