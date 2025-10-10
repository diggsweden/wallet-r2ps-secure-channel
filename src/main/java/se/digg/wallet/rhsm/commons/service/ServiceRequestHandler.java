package se.digg.wallet.rhsm.commons.service;

import se.digg.wallet.rhsm.commons.exception.ServiceRequestHandlingException;

public interface ServiceRequestHandler {
  String handleServiceRequest(String serviceRequest) throws ServiceRequestHandlingException;
}
