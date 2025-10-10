package se.digg.wallet.rhsm.commons.service;

import se.digg.wallet.rhsm.commons.api.HttpResponse;
import se.digg.wallet.rhsm.commons.exception.ServiceRequestHandlingException;

public interface ServiceRequestDispatcher {

  HttpResponse dispatchServiceRequest(String serviceRequest, String context)
      throws ServiceRequestHandlingException;

  boolean supports(String context);

}
