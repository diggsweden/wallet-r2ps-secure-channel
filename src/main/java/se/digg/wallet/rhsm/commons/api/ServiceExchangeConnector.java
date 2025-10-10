package se.digg.wallet.rhsm.commons.api;

public interface ServiceExchangeConnector {

  HttpResponse requestService(String serviceRequest);
}
