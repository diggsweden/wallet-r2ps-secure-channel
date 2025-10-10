# RPS-Ops API documentation

This documents creation, maintenance and usage of the client API for the RPS-Ops protocol

# Client API

The client API defined by the se.digg.wallet.rhsm.commons.api.RpsOpsClientApi interface provides the core functions for
a client to support management of protected encryption sessions to backend resources as well as using these encrypted
sessions for service requests.

## Creating the client API instance

This implementation provides a client API implementation based on OPAQUE as PAKE protocol through the
se.digg.wallet.rhsm.commons.api.impl.OpaqueRpsOpsClientApi class.

This API is instantiated with a OpaqueRpsOpsClientConfiguration object holding configuration options for the client API
as illustrated in the following example:

```java
    import se.digg.wallet.rhsm.commons.api.impl.OpaqueRpsOpsClientApi;
import se.digg.wallet.rhsm.commons.dto.servicetype.ServiceTypeRegistry;

import java.security.KeyPair;
import java.security.PublicKey;

String clientIdentity = "https://example.com/wallet/1";
String serverIdentity = "https://example.com/oaque/server";
PublicKey serverPublicKey = getServerPublicKey();
String context1Kid = "context1Kid";
KeyPair context1KeyPair = getKeyPair(context1Kid);
String context2Kid = "context2Kid";
KeyPair context2KeyPair = getKeyPair(context2Kid);
ServiceTypeRegistry serviceTypeRegistry = new ServiceTypeRegistry();

OpaqueRpsOpsClientApi clientApi = new OpaqueRpsOpsClientApi(OpaqueRpsOpsConfiguration.builder()
    .clientIdentity(clientIdentity)
    .contextSessionDuration(Duration.ofMinutes(10))
    .serviceExchangeConnector(createTestConnector(OpaqueConfiguration.defaultConfiguration()))
    .serviceTypeRegistry(serviceTypeRegistry)
    .addContext("context1", context1Kid, context1KeyPair, JWSAlgorithm.ES256, serverIdentity,
        serverPublicKey)
    .addContext("context2", context2Kid, context2KeyPair, JWSAlgorithm.ES256, serverIdentity,
        serverPublicKey)
    .build());
```

This setup illustrates a typical setup using builtin defaults. The available parameters are outlined in
the [OpaqueRpsOpsClientConfiguration](../src/main/java/se/digg/wallet/rhsm/commons/api/impl/OpaqueRpsOpsConfiguration.java)
class documentation:

```java
  // Parameters with builder default values
  /** Configuration parameters for the OPAQUE protocol. Default is OpaqueConfiguration.defaultConfiguration() */
  private OpaqueConfiguration opaqueConfiguration;
  /** The client PakeSessionRegistry. Default is the InMemoryPakeSessionRegistry. */
  private PakeSessionRegistry<ClientPakeRecord> clientPakeSessionRegistry;
  
  // Set by builder. No default values
  /** Client identifier */
  private String clientIdentity;
  /** The default session duration for all created sessions. */
  private Duration sessionDuration;
  /** Service type registry, including all supported service types. */
  private ServiceTypeRegistry serviceTypeRegistry;
  /** Service exchange connector, handling HTTP requests and responses to the RPS-Ops server. */
  private ServiceExchangeConnector serviceExchangeConnector;
  /** Security context configuration map, keyed by context identifier. */
  private Map<String, ClientContextConfiguration> contextConfigurationMap;
```

The OpaqueConfiguration options are further elaborated in
the [OpaqueConfiguration](../src/main/java/se/digg/wallet/rhsm/commons/pake/opaque/OpaqueConfiguration.java) class.

```java
  /** The Bouncycastle registered OPAQUE curve name. Default is P-256. */
  private String curveName;
  /** The Bouncycastle registered OPAQUE digest algorithm. Default is SHA-256. */
  private Digest opaqueDigestAlgorithm;
  /** The OPAQUE HashToCurveProfile. Default is P256_XMD_SHA_256_SSWU_RO_. */
  private HashToCurveProfile hashToCurveProfile;
  /** The OPAQUE stretch profile. Default is ARGON_PROFILE_DEFAULT. */
  private String stretchProfile;
  /** The OPAQUE DST context. Default is P256_SHA256. */
  private String opaqueDstContext;
  /** The application context DST. Default is RPS-Ops. */
  private String applicationContextDst;
```

Note: The applicationContextDst is a Domain Separation Tag (DST) that makes this OPAQUE profile unique and
cryptographically separated from other usages of the OPAQUE protocol using a different DST. For use with the RPS-Ops
protocol, the DST is defined to be "RPS-Ops". Any DST can be used and will work as long as all clients and servers agree
on the same DST.

Where a default configuration is available as:

```java
  public static OpaqueConfiguration defaultConfiguration() {
    return OpaqueConfiguration.builder()
        .curveName("P-256")
        .opaqueDigestAlgorithm(new SHA256Digest())
        .hashToCurveProfile(HashToCurveProfile.P256_XMD_SHA_256_SSWU_RO_)
        .stretchProfile(ArgonStretch.ARGON_PROFILE_DEFAULT)
        .opaqueDstContext(DstContext.IDENTIFIER_P256_SHA256)
        .applicationContextDst("RPS-Ops")
        .build();
  }
```

## Using the client API

The clientAPI provides a basic set of key functions used to communicate with backend resources using the RPS-Ops
protocol. Basic documentation of the functions are provided
in [RpsOpsClientApi](../src/main/java/se/digg/wallet/rhsm/commons/api/RpsOpsClientApi.java).

### Session management

A session is a time-restricted session for encrypted service exchange that is created based on 2-factor user
authentication.The 2 factors that are authentication on all session creations are:

- The user's PIN (knowlege factor)
- A client key bound to a defined security context

As PIN's must never be stored in memory, this means that all session creations require user PIN entry.

Each session is bound to a security context, using a key as the second factor bound to that context. Contexts are used
to cryptographically separate service exchanges that need to be isolated from each other or even be handled in different
server environments.

For example. Client operations using a server-operated HSM could be one context, separated from a general services
context for general services such as logging or access to remote storage.

#### PIN registration

Before a user can be authenticated, the two authentication factors must be registered at the service.
This is handled by the function:

```java
void registerPin(String pin, String context, byte[] authorization);
```

**Note:** that the context key bound to `context` is assigned during the setup of the clientApi and does not have to be
provided in the function call.

The `authorization` parameter is a unique one-time key provided by the server that must be presented for the server to
accept a new PIN registration.

#### Create session

Once a PIN is registered together with its context key, new sessions can be created using the function:

```java
String createSession(String pin, String context);
```

This creates a session based on the `pin` and the `context` and returns a session identifier that must be provided when
requesting protected services under this session.

#### Change PIN

A user can be allowed to change from an old registered PIN to a new PIN using the function:

```java
void changePin(String pin, String context, String oldPin);
```

This function performs a sequence of operations in order to validate the old PIN, register the new PIN and then deletes
all active sessions under the old PIN as follows:

- A new session is created using the Old PIN
- The new session is used to send a request to register a new PIN
- The new session is terminated together with any existing session under the old PIN.

**Note:** that the user needs to be re-authenticated after PIN change. It's an implementer's choice if this is done
automatically after PIN change before the PIN is deleted from the memory, or whether this requires renewed PIN entry
from the user. The latter could be a good practice to ensure that the user correctly remembers the new PIN.

#### Listing and removing sessions

As sessions are time-restricted, it can be good practice to check if a valid session is available before sending a
service request. This can be done using the function:

```java
List<ServerSessionData> listContextSessions(String context);
```

This function synchronizes the local session registry with the sessions supported by the server and returns a list of
all active sessions available under the specified context.

ServerSessionData contains the following session properties:

```java
  /** The session identifier for this session */
  private String pakeSessionId;
  /** The context for this session */
  private String context;
  /** The time when this session was created */
  private Instant creationTime;
  /** The time when the server will terminate this session unless it is terminated by a policy event or termination
   * request */
  private Instant expirationTime;
```

Sessions can be removed from the client and the server using the following two functions:

```java
  void deleteSession(String sessionId);
```

and

```java
void deleteContextSessions(String context);
```

The deleteSession function deletes one specific session based on a session ID, while the deleteContextSessions function
deletes all sessions for a specified context.

### Service requests

Service requests can be executed either as user-authenticated service requests or as device-authenticated service
requests. A user-authenticated service request encrypts all service data under a specified session key derived from
authenticating the user PIN and context key using an agreed PAKE (Password Authenticated Key Exchange) protocol.

The device-authenticated service request does not require an established session but still encrypts all data under the
specified context key.

device-authenticated requests are necessary for:

- Services required before a session has been established (e.g. PIN registration, and session creation)
- Services that require authentication but do not require encryption protection.

Each defined service type must specify whether they are exchanged using a user- or device-authenticated service
exchange.

#### User-authenticated service exchange

A user-authenticated service request is executed using the function:

```java
ServiceResult userAuthenticatedService(String serviceType, ExchangePayload<?> payload, String context, String sessionId);
```

The function arguments are:

- `serviceType` : The identifier of the type of service being requested
- `payload` : The service request data as specified by the `serviceType`
- `context` : The security context under which the service request is made
- `sessionId` : The identifier of the session used to encrypt the payload

**Note:** All payloads must extend the ExchangePayload<?> interface, which requires each payload to also contain
functions for serialization and deserialization of payload data to and from a byte array.

#### Device-authenticated service request

A device-authenticated service request is executed using one of the following functions:

```java
ServiceResult deviceAuthenticatedService(String serviceType, ExchangePayload<?> payload, String context);
```

Or

```java
ServiceResult deviceAuthenticatedService(String serviceType, String context);
```

This is a simplified service request that may be used when no service data is exchanged. This function is equivalent to
requesting `unencryptedService(serviceType, null, context)`.

## Example

The following example demonstrates the use of the client API:

```java
import se.digg.wallet.rhsm.commons.api.RpsOpsClientApi;

RpsOpsClientApi clientApi;
String hsmSessionId = clientApi.createSession("4321", "hsm");

// Generate HSM key from EC curve P-256
clientApi.

protectedService(ServiceType.HSM_KEYGEN, 
    JsonPayload.builder().add(HSMParams.CURVE, "P-256").build(), 
    "hsm",
    hsmSessionId);

// List available HSM keys
final List<ListKeysResponsePayload.KeyInfo> keyInfo =
    clientApi.userAuthenticatedService(ServiceType.HSM_LIST_KEYS, JsonPayload.builder()
            .add(HSMParams.CURVE, List.of())
            .build(),
        "hsm", hsmSessionId).getPayload(ListKeysResponsePayload.class).getKeyInfo();

// Get HSM key identifier
String hsmKidP256 = keyInfo.getFirst().getKid();

// Execute Diffie-Hellman with HSM key
byte[] sharedSecret =
    clientApi.userAuthenticatedService(ServiceType.HSM_ECDH,
        DHRequestPayload.builder()
            .kid(hsmKidP256)
            .publicKey(TestCredentials.p256keyPair.getPublic())
            .build(),
        "hsm", hsmSessionId).getPayload(ByteArrayPayload.class).getByteArrayValue();

// Sign message using HSM key
byte[] message = "This message will be signed".getBytes();
byte[] signatureValue =
    clientApi.userAuthenticatedService(ServiceType.HSM_ECDSA,
        SignRequestPayload.builder()
            .kid(hsmKidP256)
            .tbsHash(message, "SHA-256")
            .build(), "hsm", hsmSessionId).getPayload(ByteArrayPayload.class).getByteArrayValue();

```


