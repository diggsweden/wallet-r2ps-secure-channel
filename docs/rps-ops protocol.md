# Remote PAKE-protected Services Operations Protocol (RPS-Ops)

## Abstract

This specification defines the Remote PAKE-protected Services Operations Protocol (RPS-Ops) as a generic protocol for
service data exchange between a client and multiple services in a backend services infrastructure.
RPS-Ops provides end-to-end encryption of service data from the client all the way to the backend service and allows
separate backend services to exchange data with the client under separate security contexts.

## 1 Introduction

The RPS-Ops protocol is designed to allow less capable clients, such as mobile phone apps, to provide critical services
for the client in a secure server environment.

This protocol is generic and can be used to support any client application, but it is developed in particular to support
wallet applications that need to meet the EU eIDAS regulation. The primary challenge for eIDAS wallets is that the
security requirements imposed on eIDAS require the wallet to operate an HSM protected key. As many mobile phones do not
offer this capability, an alternative is to provide this HSM from a remote server.

However, a remote server is also usable for many other purposes such as

- Common data storage to enable the user to operate the same wallet instance from multiple devices
- Private client data storage
- Audit logging

End-to-end encryption offered by RPS-Ops is designed to meet the following security requirements:

- Service data is encrypted by a session key that is unique for each session and provides forward secrecy.
- Separation of security contexts that provide cryptographic separation of context data protection for different
  contexts.
- Implements two-factor authentication to derive the shared secret for a security context. The authentication process
  verifies both the user (PIN) and the device (Context unique key).

## 2 Basic structure

RPS-Ops defines a generic and stateless request/response protocol for client-initiated requests to a server
infrastructure. Each service request and response includes encrypted service data defined by a service_type identifier,
where the format of the service data is defined by the service_type identifier.

A service request also defines a context identifier that specifies the security context for the service data. This
allows the server infrastructure to forward the encrypted data to the backend server that handles this context. The
backend server that handles a particular context would typically both be responsible for negotiating the context session
key and decrypting the request service data and encrypting response service data back to the client.

The following image illustrates a sample deployment of RPS-Ops where HSM operations are dispatched to a separate HSM
server under a unique security context.

```

                                         User
                                          |                             
                                     PIN  |                             
                                          v                             
                             +---------------------------+
                             |          Client           |
                             |                           |
                             |  Context Key Pairs 1..n   |
                             +------------+--------------+
                                          ^
                        RPS-Ops           |
                        Request/Response  |
                                          v
                        +-----------------+-----------------+
                        |      Common Server (BFF)          |
                        |  +----------------------------+   |   context="hsm"
                        |  |        Dispatcher          |--------+
                        |  +----------------------------+   |    |
                        |        |               |          |    |
                        |        V               V          |    |
                        | +------------+  +---------------+ |    |
                        | |  Context   |  |Service Handler| |    |
                        | |PAKE handler|  +---------------+ |    |
                        | +------------+  +---------------+ |    |
                        |                 |Service Handler| |    |
                        |                 +---------------+ |    |
                        +----------+----------+-------------+    |
                                                                 V
                                          +-----------------+-----------------+
                                          |     Backend Server (HSM)          |
                                          |  +----------------------------+   |
                                          |  |        Dispatcher          |   |
                                          |  +----------------------------+   |
                                          |        |               |          |
                                          |        V               V          |
                                          | +------------+  +---------------+ |
                                          | |  Context   |  |Service Handler| |
                                          | |PAKE handler|  +---------------+ |
                  +---------------+       | +------------+  +---------------+ |
                  |      HSM      |<----------------------->|Service Handler| |
                  +---------------+       |                 +---------------+ |
                                          +----------+----------+-------------+

```

Service data under a common security context is dispatched to a suitable service handler for processing based on the
service_type identifier.

The Context PAKE (Password Authenticated Key Exchange) handler is a special case service handler that is responsible for
authenticating the client and its user and for negotiating a shared session key with the client.

The illustration above is only meant to provide guidance and shows one way to utilize the capabilities of the protocol.
It remains an important choice for how this is deployed in practice.

## 3 Protocol

Generic protocol endpoint requirements:

- HTTP POST MUST be supported with Service request bytes as the HTTP request body.
- A successful service responses SHALL be retuned with an HTTP status code of 200. On failure of handling the service
  request, the server SHALL respond with an error response as defined below.

### 3.1 Service Request and Response

Service requests and service responses have the form of a JWS \[RFC7515\] represented by its compact serialization
format. The Payload of the JWS is a JSON object with the defined parameters specified in the following sections.

#### 3.1.1 Common request/response parameters

The following parameters MUST be present in both service requests and service responses:

- `ver` : (**string**) - Holds a version identifier of this protocol. This version of the protocol SHALL be defined by
  the string "1.0"
- `nonce` : (**byte array**) - A random value that MUST be present in the request and returned in the service response
- `iat` : (**integer**) - Seconds since epoch when this service request or response was created
- `enc` : (**string**) - having the value `none` or `pake`, where `none` indicates that no encryption is applied to
  service data and where `pake` indicates that service data is encrypted using a pake negotiated session key
- `data` : (**byte array**) - Service data byte array. If `enc` is `none`, this is the unencrypted service data. If
  `enc` is `pake`, this is the bytes of JWE encrypted data represented by compact serialization.

#### 3.1.2 Service Request

The following parameters MUST be present in service requests in addition to the common request/response parameters:

- `client_id` : (**string**) - The identifier of the client entity. A client entity may reside on multiple devices using
  different keys on different devices.
- `kid` : (**string**) - Key identifier for the context key used by the client entity on the current device.
- `context` : (**string**) - The security context under which the request is made
- `type` : (**string**) - An identifier of the type of service that is requested. The service type determines the
  structure of the data byte array
- `pake_session_id` (**string**) - An identifier of the pake authenticated session to be used to support encryption of
  service data. Each pake session holds a unique negotiated session key used to encrypt data.

These parameters collectively give the server the necessary information to successfully route the request to the
appropriate resource, retrieve the correct signature validation key and data encryption key, and to correctly parse the
service request data using the following logical process:

- The `context` identifier is used to route the request to the backend resource that holds the keys necessary to process
  requests under this security context. E.g. a remote HSM server under a HSM security context.
- The `client_id` is used to retrieve all records associated with a client "account" in the server infrastructure, such
  as an EU wallet instance.
- The `kid` identifies the client public key used to establish a PAKE session for the current security context. This is
  by default also the key used to validate the signature on the service request, unless the JWS header specifies another
  `kid`, or validation key.
- the `pake_session_id` is used to locate an active session holding a session key used to extract the session key used
  to decrypt service request data.
- The `type` identifies what data that should be obtained as service data after decryption.

A service request SHOULD include the `typ` header parameter having the value `JOSE` (TBD consider a specific defined typ
parameter).

A service request MUST contain required JWS header parameters as defined in \[RFC7515\]

#### 3.1.3 Service Response

A service response is bound to the service request by providing an identical nonce value. The server MUST ensure that
the nonce value from the service request is non-null and provides at least 64 bits of entropy.

A service response MUST include all the common request/response parameters defined above.

A service response MUST NOT include any of the additional service request parameters. These values are already known by
the client and bound to the request via the signed nonce.

A service response SHOULD include the `typ` header parameter having the value `JOSE` (TBD consider a specific defined
typ parameter).

A service request MUST contain required JWS header parameters as defined in \[RFC7515\]

### 3.2 Error response

If a server for any reason fails to successfully process and respond to a service request, it MUST respond with an
appropriate HTTP error code and a structured error response.

The following error response codes are defined:

| Response code            | HTTP response code |
|--------------------------|--------------------|
| ACCESS_DENIED            | 403                |
| SERVER_ERROR             | 500                |
| TRY_LATER                | 503                |
| UNSUPPORTED_REQUEST_TYPE | 415                |
| ILLEGAL_STATE            | 409                |
| ILLEGAL_REQUEST_DATA     | 400                |

The HTTP body MUST return a JSON data string (UTF-8 encoded) with the following parameters:

- `error_code` : (**string**) - The error code from the table above
- `error_message`: (**string**) - A human readable message with details of the cause of the error response

Example error response JSON:

```json
{
  "error_code" : "ACCESS_DENIED",
  "error_message" : "The service type 'hsm_ecdsa' under context 'test' is not supported by any handler"
}
```

### 3.3 PAKE exchanges

PAKE (Password authenticated key exchange) is used to negotiate session keys based on the client's context key and the
client's PIN.

PAKE processing is handled through the following service type exchanges:

- `pin_registration` : Identifies a service exchange where the client registers a new PIN code for a particular security
  context
- `pin_change` : Identifies a service exchange where the client is changing an old PIN to a new PIN
- `authenticate` : Identifiers a service exchange where the client is creating a PAKE session by authenticating the
  client's PIN and context key.

These service type exchanges are using the following encryption policy (`enc` parameter value).

- `pin_registration` : `none` - Indicating no encryption
- `pin_change` : `pake` - Indicating that all data is encrypted using a PAKE session key negotiated under the old PIN.
- `authenticate` : `none` - Indicating no encryption

PIN registration and authentication MUST use a PAKE that is secure also when the PAKE exchange data is not encrypted.
This data exchange must be allowed unencrypted in as it is the very process that precedes the creation of a session key.
The only exception is a PIN change encrypted under a session key negotiated from the old PIN. This is necessary to
ensure that the client knows the old PIN as a condition to allow PIN change.

#### 3.3.1 PAKE service type data structures

All PAKE service types share common service request and response service data structures. Content requirements and
requirements on mandatory or optional use of defined data parameters is specified by the underlying PAKE protocol

##### 3.3.1.1 PAKE service request data structure

The PAKE request data structure includes a JSON string that holds a JSON object with the following parameters:

- `protocol` : (**string**) - Identifier of the PAKE protocol used
- `state` : (**string**) - Identifier of the state of the PAKE protocol
- `authorization` : (**byte array**) - Authorization data for new PIN registrations
- `req` : (**byte array**) - PAKE request data

##### 3.3.1.2 PAKE service response data structure

The PAKE response data structure includes a JSON string that holds a JSON object with the following parameters:

- `pake_session_id` (**string**) - The session identifier of a created PAKE session
- `resp` (**byte array**) - The PAKE response data for the identified state
- `msg` (**string**) - Message

#### 3.3.2 PIN Hardening

Implementations of this protocol SHOULD use PIN hardening to create strong cryptographic separation between different
security contexts and to increase protection against off-line PIN guessing attacks by the server when using low-entropy
user passwords/PINs. The choice of using PIN hardening remains, however, an implementer's choice based on the security
requirements on the system that implements the protocol.

It should be noted that any attempt to establish a PAKE session using the wrong context key will fail as all PAKE
requests are signed by the context key. This will cause any attempt to establish a PAKE shared key using an unauthorized
context to fail due to signature validation failure. With PIN-hardening, however, the actual PAKE PIN verification is
guaranteed to fail due to PIN mismatch, providing a stronger cryptographic separation.

Any PIN hardening algorithm can be selected without effecting interoperability as long as:

- The PIN hardening algorithm is deterministic and produces the same hardened PIN for a given PIN and context key pair.
- The same PIN hardening algorithm is used for authentication used during PIN registration.
- PIN hardening is influenced by the private context key used in the PAKE process

The following PIN hardening algorithm is recommended:

> Hardened PIN = HKDF (Diffie-Hellman(context private key, hash2Curve(PIN)))

hash2Curve(PIN) is defined in [RFC 9380]. This algorithm guarantees constant time and uniform distribution. However, a
simpler hashing method without these properties could be used to simplify client implementations.

**Note** that hash2Curve is used also in the OPRF [RFC 9497] evaluation process of OPAQUE. It is recommended to use RFC
9380 here, as mandated by the OPAQUE [RFC TBD - Under publication] standard. Other simpler methods could be used, but
this does require careful security analysis to ensure that the end protocol implementation meets necessary security
goals. This is relevant in particular for requirements on constant time execution and requirements on random
distribution of hash result bytes.

#### 3.3.3 OPAQUE as PAKE protocol

OPAQUE [RFC TBD - Under publication] when used as the PAKE protocol is identified by the protocol identifier `opaque`.

OPAQUE uses the following defined state identifiers:

- `evaluate` - Identifies the initial server evaluation state where the server evaluates the blinded OPRF data.
- `finalize` - Identifies the final state where PIN registration or authentication is finalized.

When OPAQUE is used for PIN registration, the `evaluate` state exchanges the registration request and registration
response, while the `finalize` state is used to exchange the registration record as per section 3.2 of OPAQUE [RFC TBD].

When OPAQUE is used for authenticated key exchange (authentication), the `evaluate` state exchanges "AKE message 1"
and "AKE message 2" and the `finalize` state exchanges "AKE message 3" as per section 3.3 of OPAQUE [RFC TBD].

##### 3.3.3.1 OPAQUE PIN registration exchange

WHen OPAQUE is used for PIN registration, the following structured JSON data is sent in the data parameter of the main
protocol:

**Evaluate request:**

- `protocol` : "opaque"
- `state` : "evaluate"
- `req` : Registration request bytes

**Evaluate response:**

- `resp` : The registration response bytes

**Finalize request:**

- `protocol` : "opaque"
- `state` : "finalize"
- `authorization` : Authorization data on initial PIN registration requests, null on PIN change
- `req` : Registration record bytes

**Finalize response:**

- `msg` : The string "OK" if the registration record was accepted

---

The registration process of OPAQUE is stateless in the sense that the server does not store any information from the
`evaluate` exchange. The client just uses this initial exchange to calculate the registration record sent in the
`finalize` state. This is why the authorization parameter MUST be sent under the `finalize` state on initial PIN
registration.

The authorization parameter contains authorization data exchanged between the server and the client by means outside of
this protocol, such as a PIN reset code via mail or QR code.

The authorization code is not sent on PIN change, as the data parameter is sent encrypted under the old PIN session
key (see the section below on PIN change).

**Exchange example:**

Service request - evaluate:

```json
{
  "ver" : "1.0",
  "nonce" : "b013b33a0b1ef1840fdb128d942651e8baa5838380fc0e90c6f1cd77afacd188",
  "iat" : 1750742936,
  "enc" : "none",
  "data" : "eyJwcm90b2NvbCI6Im9wYXF1ZSIsInN0YXRlIjoiZXZhbHVhdGUiLCJyZXEiOiJBNHZ3WGtPbWZlRnBnU1ByMzN0UnNxOWdCWEJkQS9lY3NzS1MxMm0zS2dDdCJ9",
  "client_id" : "https://example.com/wallet/1",
  "kid" : "Ar2IGiWEJnjb57P2V4hLQIaDZuzmt54bN227obY5NSIL",
  "context" : "hsm",
  "type" : "pin_registration"
}
```

Parsed data content

```json
{
  "protocol" : "opaque",
  "state" : "evaluate",
  "req" : "A4vwXkOmfeFpgSPr33tRsq9gBXBdA/ecssKS12m3KgCt"
}
```

Service response - evaluate:

```json
{
  "ver" : "1.0",
  "nonce" : "b013b33a0b1ef1840fdb128d942651e8baa5838380fc0e90c6f1cd77afacd188",
  "iat" : 1750742936,
  "enc" : "none",
  "data" : "eyJyZXNwIjoiQWtMNkllUnVKMjFJMDNqWGFTZFprRjdKUFZibjNJamx1MjBUU3pzZTdQNTRBdHE2ckJkVlhoQ1ZOeTRCVjZsT1RPS2tqVi9Lc2hqVVZoZVVCL2N0bUFBMyJ9"
}
```

Parsed data content

```json
{
  "resp" : "AkL6IeRuJ21I03jXaSdZkF7JPVbn3Ijlu20TSzse7P54Atq6rBdVXhCVNy4BV6lOTOKkjV/KshjUVheUB/ctmAA3"
}
```

Service request - finalize:

```json
{
  "ver" : "1.0",
  "nonce" : "8123373f752360557f053c6a06e699e8df7e2268635b9a66cb3dff395827f470",
  "iat" : 1750742936,
  "enc" : "none",
  "data" : "eyJwcm90b2NvbCI6Im9wYXF1ZSIsInN0YXRlIjoiZmluYWxpemUiLCJhdXRob3JpemF0aW9uIjoiT1RnM05qVTBNekl4IiwicmVxIjoiQXFidXAyQzFhbldVa0JLcTZWb0RWV2tiQkhyWTJ6MkJ6anZ4VWl4V29udWM0bGlCUnV3L2RsNy94T2U0SXdkTFBUbC9NVitkR0RzNjhmOU1LME81bnBmYmcrY21tYWp1YUpLeVE3ZW0vbkxkaTIzbGZSdXpDcHZkbUZ0QndLOVdRS1psbThqZkMyNEF0eEFaTE8rNFUwNGk0L2pubnNJLzhqalB1ZVNkeFVVcyJ9",
  "client_id" : "https://example.com/wallet/1",
  "kid" : "Ar2IGiWEJnjb57P2V4hLQIaDZuzmt54bN227obY5NSIL",
  "context" : "hsm",
  "type" : "pin_registration"
}
```

Parsed data content

```json
{
  "protocol" : "opaque",
  "state" : "finalize",
  "authorization" : "OTg3NjU0MzIx",
  "req" : "Aqbup2C1anWUkBKq6VoDVWkbBHrY2z2BzjvxUixWonuc4liBRuw/dl7/xOe4IwdLPTl/MV+dGDs68f9MK0O5npfbg+cmmajuaJKyQ7em/nLdi23lfRuzCpvdmFtBwK9WQKZlm8jfC24AtxAZLO+4U04i4/jnnsI/8jjPueSdxUUs"
}
```

Service response - finalize:

```json
{
  "ver" : "1.0",
  "nonce" : "8123373f752360557f053c6a06e699e8df7e2268635b9a66cb3dff395827f470",
  "iat" : 1750742936,
  "enc" : "none",
  "data" : "eyJtc2ciOiJPSyJ9"
}
```

Parsed data content

```json
{
  "msg" : "OK"
}
```

##### 3.3.3.2 OPAQUE authentication (Create session with a session key)

WHen OPAQUE is used for authentication, the following structured JSON data is sent in the data parameter of the main
protocol:

**Evaluate request:**

- `protocol` : "opaque"
- `state` : "evaluate"
- `req` : AKE message 1 (KE1) bytes

**Evaluate response:**

- `pake_session_id` : Session identifier of the PAKE session being created
- `resp` : AKE message 2 (KE2) bytes

**Finalize request:**

- `protocol` : "opaque"
- `state` : "finalize"
- `req` : AKE message 3 (KE3) bytes

**Finalize response:**

- `msg` : The string "OK" if authentication was successful

---

The authentication process of OPAQUE has state in the sense that the client and server store data from the `evaluate`
exchange that is used in the `finalize` exchange. This is why the `pake_session_id` is returned already in the
`evaluate` state exchange. This `pake_session_id` MUST then be returned to the server in the `finalize` exchange as a
reference to the associated `evaluate` exchange.

**Exchange example:**

Service request - evaluate:

```json
{
  "ver" : "1.0",
  "nonce" : "f9c4b41c6a2031c7a92d319ce5a4697a6959bb22448c45052d0edf0dfb1b5948",
  "iat" : 1750742936,
  "enc" : "none",
  "data" : "eyJwcm90b2NvbCI6Im9wYXF1ZSIsInN0YXRlIjoiZXZhbHVhdGUiLCJyZXEiOiJBazRDNDNmUEJtTm8wVnM4TVZEeUcvcUtXRUZxU2pYRGMyVWpOeWMwNllnVnIxMXA2NkF0QitwRVptZ2l5YjQvQkhrUG9sZFBYbVlJMTNHMUQzV092ZXNDZW1abFZsMWQ4VGdMc3BrSlY1TXMvTTEzaUEyZE1TenJQOUttSWwyUm15WT0ifQ==",
  "client_id" : "https://example.com/wallet/1",
  "kid" : "Ar2IGiWEJnjb57P2V4hLQIaDZuzmt54bN227obY5NSIL",
  "context" : "hsm",
  "type" : "authenticate"
}
```

Parsed data content

```json
{
  "protocol" : "opaque",
  "state" : "evaluate",
  "req" : "Ak4C43fPBmNo0Vs8MVDyG/qKWEFqSjXDc2UjNyc06YgVr11p66AtB+pEZmgiyb4/BHkPoldPXmYI13G1D3WOvesCemZlVl1d8TgLspkJV5Ms/M13iA2dMSzrP9KmIl2RmyY="
}
```

Service response - evaluate:

```json
{
  "ver" : "1.0",
  "nonce" : "f9c4b41c6a2031c7a92d319ce5a4697a6959bb22448c45052d0edf0dfb1b5948",
  "iat" : 1750742936,
  "enc" : "none",
  "data" : "eyJwYWtlX3Nlc3Npb25faWQiOiJkZjk4ZmExY2IxZTUyY2EyMGE3N2FmNmM5MTRkMjMyM2UzNGQ2NTE3NzhiYjc3M2RjZjI5ZTc1MTEzOWVmZjVlIiwicmVzcCI6IkE1VVA2c2ZBeGtUYUY0a1NVWjQ1K2p6RWdjN0R5cTNJbTIwbGJpZlZITXVmMW1jMUZpZjkzV2k5d2FTMFhJNGxwd20yamFMUUJKdlFMd2EwWmlQZ3c4WWRBTHRsbitnOS92d3U1b2w3Vm9tQjhydkZSWFpLQjByTEJwTmtZTnA5M2xMbnhxNi9GSHArWk9nZE1yVmQyRGlheU9GdFZ2RUVLRXJmQjFNaDFtZ1djQWRkQ29ybXpUTDA5UUNlZzNyOXhzNVlBWGpXcVUrUjhHazBTZk5wSnF1eGthZDh6LzNaZVBKU1AwVjFmU1dMTVU0OVJnVm9HS3ZyRzdJSDYwd3VYOGdDK25VQkpRTFFTeks4S0FFK20veXZSaFhhZzRKaGdlZTg5Q2lhNjZNNklFQkk5c0JQYy9Wck1raURRSzJLSDRVZm1TTEJWWHAwRTZSLzU3V0JrclRVTEE9PSJ9"
}
```

Parsed data content

```json
{
  "pake_session_id" : "df98fa1cb1e52ca20a77af6c914d2323e34d651778bb773dcf29e751139eff5e",
  "resp" : "A5UP6sfAxkTaF4kSUZ45+jzEgc7Dyq3Im20lbifVHMuf1mc1Fif93Wi9waS0XI4lpwm2jaLQBJvQLwa0ZiPgw8YdALtln+g9/vwu5ol7VomB8rvFRXZKB0rLBpNkYNp93lLnxq6/FHp+ZOgdMrVd2DiayOFtVvEEKErfB1Mh1mgWcAddCormzTL09QCeg3r9xs5YAXjWqU+R8Gk0SfNpJquxkad8z/3ZePJSP0V1fSWLMU49RgVoGKvrG7IH60wuX8gC+nUBJQLQSzK8KAE+m/yvRhXag4Jhgee89Cia66M6IEBI9sBPc/VrMkiDQK2KH4UfmSLBVXp0E6R/57WBkrTULA=="
}
```

Service request - finalize:

```json
{
  "ver" : "1.0",
  "nonce" : "ef7866e9bced8d02af47cc77d43be7cad5a86e67ab813c4d61c28da00cdc7d98",
  "iat" : 1750742936,
  "enc" : "none",
  "data" : "eyJwcm90b2NvbCI6Im9wYXF1ZSIsInN0YXRlIjoiZmluYWxpemUiLCJyZXEiOiJtOGpOS2xtbnczcnUzY3RQbDdWNy9MNkdkY1ROa3lCNVZGMnBZUGh2eHlVPSJ9",
  "client_id" : "https://example.com/wallet/1",
  "kid" : "Ar2IGiWEJnjb57P2V4hLQIaDZuzmt54bN227obY5NSIL",
  "context" : "hsm",
  "type" : "authenticate",
  "pake_session_id" : "df98fa1cb1e52ca20a77af6c914d2323e34d651778bb773dcf29e751139eff5e"
}
```

Parsed data content

```json
{
  "protocol" : "opaque",
  "state" : "finalize",
  "req" : "m8jNKlmnw3ru3ctPl7V7/L6GdcTNkyB5VF2pYPhvxyU="
}
```

Service response - finalize:

```json
{
  "ver" : "1.0",
  "nonce" : "ef7866e9bced8d02af47cc77d43be7cad5a86e67ab813c4d61c28da00cdc7d98",
  "iat" : 1750742936,
  "enc" : "none",
  "data" : "eyJtc2ciOiJPSyJ9"
}
```

Parsed data content

```json
{
  "msg" : "OK"
}
```

##### 3.3.3.3 OPAQUE PIN change

PIN change is done using the following steps:

- A new PAKE session is created under the old PIN
- A PIN change (new PIN registration) exchange is made encrypted under the session key created under the Old PIN.

Once this is complete, a normal operation would then be to invalidate the session under the old PIN and to create a new
session under the new PIN. This is not illustrated in the example below.

**Example of a complete PIN change exchange:**

Authenticate with old PIN - evaluate request

```json
{
  "ver" : "1.0",
  "nonce" : "5c4dad7c84bd11c58765be4cc49d70d5652b2954594963410a09f30f780f27f3",
  "iat" : 1750745569,
  "enc" : "none",
  "data" : "eyJwcm90b2NvbCI6Im9wYXF1ZSIsInN0YXRlIjoiZXZhbHVhdGUiLCJyZXEiOiJBa0Eybk1yRFNmQkxNUHc5WC9HNTQrM2tsSUppUVRQdVZqTTE5YVFvaXA2Mi9kZ2ZLdW5HcFAvNVRoaGI0OFMxT0lrcHp1NksvaVBuNHdoTmdDK1FYU1FEOEVoc0k5MSt3ajJ5M20zZWxueDdydGI3QThBenllRUsyRnRpaVgxdVpzVT0ifQ==",
  "client_id" : "https://example.com/wallet/1",
  "kid" : "Ar2IGiWEJnjb57P2V4hLQIaDZuzmt54bN227obY5NSIL",
  "context" : "hsm",
  "type" : "authenticate"
}
```

Parsed data content

```json
{
  "protocol" : "opaque",
  "state" : "evaluate",
  "req" : "AkA2nMrDSfBLMPw9X/G54+3klIJiQTPuVjM19aQoip62/dgfKunGpP/5Thhb48S1OIkpzu6K/iPn4whNgC+QXSQD8EhsI91+wj2y3m3elnx7rtb7A8AzyeEK2FtiiX1uZsU="
}
```

Authenticate with old PIN - evaluate response

```json
{
  "ver" : "1.0",
  "nonce" : "5c4dad7c84bd11c58765be4cc49d70d5652b2954594963410a09f30f780f27f3",
  "iat" : 1750745569,
  "enc" : "none",
  "data" : "eyJwYWtlX3Nlc3Npb25faWQiOiIwODc3MWU5Y2E1Mjg4NDk3ZGJjOGMwOGE4ZjQ4Mjg3YzRjZmZjNmE0ZmRiOWFhNjFkZWZmY2RhNWY0NDNhNDVjIiwicmVzcCI6IkFybDN5OC9hQkdqeXNVNnpuVU92d09Td1NxNkFOaDF3RHRQWDJmZGZDZnNFZnJGMCtreUFkVjcyUndFOC9HTkhGdDBHdGFyZVkydllCSHA0cnhwZG9hQVdWN3IxR2VKaW9oa1l6RFQyRm4wWGdGS3diZmRaWGRVeWYxV3ZzdU1hWEhuTVdvNHNOUWl4eUNBZ2pPblloaTBxMTc0SGNXZzFwVlhxVjBBVHRhTTEzMzJMNE01N3grQmFsMGFEQzlUYk9OeWdZZkt4K0Q4alFSZURoeDZXWGlPbXRiRDYvSkp1cGhBamxuQXNOeVNXMXIvdStaTHRWbVRuTHFZaHJDY2NIcEVDdkV2dUhubGQyZXNvcVB1b21MS1FFT3FTTVB2cGl1LzNQR0kyLzh4cmcxOGFtY3JPSEhtcFhjSmkydkpRcEU5cnd3ZDNQVjVPaU8zaHlNVlJYNHR5R3c9PSJ9"
}
```

Parsed data content

```json
{
  "pake_session_id" : "08771e9ca5288497dbc8c08a8f48287c4cffc6a4fdb9aa61deffcda5f443a45c",
  "resp" : "Arl3y8/aBGjysU6znUOvwOSwSq6ANh1wDtPX2fdfCfsEfrF0+kyAdV72RwE8/GNHFt0GtareY2vYBHp4rxpdoaAWV7r1GeJiohkYzDT2Fn0XgFKwbfdZXdUyf1WvsuMaXHnMWo4sNQixyCAgjOnYhi0q174HcWg1pVXqV0ATtaM1332L4M57x+Bal0aDC9TbONygYfKx+D8jQReDhx6WXiOmtbD6/JJuphAjlnAsNySW1r/u+ZLtVmTnLqYhrCccHpECvEvuHnld2esoqPuomLKQEOqSMPvpiu/3PGI2/8xrg18amcrOHHmpXcJi2vJQpE9rwwd3PV5OiO3hyMVRX4tyGw=="
}
```

Authenticate with old PIN - finalize request

```json
{
  "ver" : "1.0",
  "nonce" : "cebec7e1e2c73d4b8863fa4d8e47d84f82fa161ffba8df568b5eaba3af7a937f",
  "iat" : 1750745569,
  "enc" : "none",
  "data" : "eyJwcm90b2NvbCI6Im9wYXF1ZSIsInN0YXRlIjoiZmluYWxpemUiLCJyZXEiOiJTL1ZzblF3WEhWUFFVanFWZkgxUE1lNG9hOHdYNUxPNy9rYTE5dUlxTlBVPSJ9",
  "client_id" : "https://example.com/wallet/1",
  "kid" : "Ar2IGiWEJnjb57P2V4hLQIaDZuzmt54bN227obY5NSIL",
  "context" : "hsm",
  "type" : "authenticate",
  "pake_session_id" : "08771e9ca5288497dbc8c08a8f48287c4cffc6a4fdb9aa61deffcda5f443a45c"
}
```

Parsed data content

```json
{
  "protocol" : "opaque",
  "state" : "finalize",
  "req" : "S/VsnQwXHVPQUjqVfH1PMe4oa8wX5LO7/ka19uIqNPU="
}
```

Authenticate with old PIN - finalize response

```json
{
  "ver" : "1.0",
  "nonce" : "cebec7e1e2c73d4b8863fa4d8e47d84f82fa161ffba8df568b5eaba3af7a937f",
  "iat" : 1750745569,
  "enc" : "none",
  "data" : "eyJtc2ciOiJPSyJ9"
}
```

Parsed data content

```json
{
  "msg" : "OK"
}
```

---

Change PIN - evaluate request

```json
{
  "ver" : "1.0",
  "nonce" : "bd59e0a9091bb5a46282ae4c4949107629e1c3643a746542b753c2b720657ae6",
  "iat" : 1750745569,
  "enc" : "pake",
  "data" : "ZXlKbGJtTWlPaUpCTWpVMlIwTk5JaXdpWVd4bklqb2laR2x5SW4wLi5TejhSanZYcERoUk1TUWNYLmt4dDAzVmFyMWhtd3gwSFlWWldGalRtaXF3SjUydVliM2tJQkEzSDVKVDJaWWRiSUF1Q2RxTXFtY1R4c3ZacnV4V3RQZjRROXhmN29CTm9ObTJzU1FJeGhJRHBYOTN5dVoyMHJCdC1BTGY0SnFxQVJIUEdjb2VSR3dOeGUuVXFJa3lGSl9vd0pmTnRmS0ViV3ZLQQ==",
  "client_id" : "https://example.com/wallet/1",
  "kid" : "Ar2IGiWEJnjb57P2V4hLQIaDZuzmt54bN227obY5NSIL",
  "context" : "hsm",
  "type" : "pin_change",
  "pake_session_id" : "08771e9ca5288497dbc8c08a8f48287c4cffc6a4fdb9aa61deffcda5f443a45c"
}
```

Decrypted JWE data payload

```json
{
  "protocol" : "opaque",
  "state" : "evaluate",
  "req" : "A8j1ux9KlmKxwOpz41POZIYgBquEX2nnBxMC8fDk239T"
}
```

Change PIN - evaluate response

```json
{
  "ver" : "1.0",
  "nonce" : "bd59e0a9091bb5a46282ae4c4949107629e1c3643a746542b753c2b720657ae6",
  "iat" : 1750745569,
  "enc" : "pake",
  "data" : "ZXlKbGJtTWlPaUpCTWpVMlIwTk5JaXdpWVd4bklqb2laR2x5SW4wLi5nQzdhdXkzTUtIYkNyQ0x4LjVWRldjcHhCSmtTOFg3NlN6U041cm1KLXVySVYwamc2OEdtX3lUcmYxakcyQ0t3WmU0T0ZmaGZOUmc5cnR5bGR6UlBvNjNEWnZPVDNmZmdYckcweUtfWmV3dFY5TjhCVEV4bE1GREpwQjhCVUlzN0pVQWJEVXRRTFM0Ml84TXVJdXJUQy5JVHZ5QUI2U18zV2Fwcjl3UlBJa3V3"
}
```

Decrypted JWE data payload

```json
{
  "resp" : "AuASCWVd3b4bEksiLTGeLyIS5g804kt42fnwAijFZwYRAtq6rBdVXhCVNy4BV6lOTOKkjV/KshjUVheUB/ctmAA3"
}
```

Change PIN - finalize request

```json
{
  "ver" : "1.0",
  "nonce" : "83b10521221fc2693e22b29086f838d965763a025f1346cad66672bf61bb2ff9",
  "iat" : 1750745569,
  "enc" : "pake",
  "data" : "ZXlKbGJtTWlPaUpCTWpVMlIwTk5JaXdpWVd4bklqb2laR2x5SW4wLi5RcTJZOWdkYjhNRlJjWlVSLlI0RUZubG5LRHlYSnJiemh5MHZrblZHdVBzWXp4MmRZNVhmRTY5OW1YU0ZyMWJXVF9XUThqUmxKWTJaWTBBMDFFZXB5RnJBTkNyVFZmbndNdFJxRTZqWG5NeW9zak9DS0FidlVIV09MemE1aFRUb2owcnA1cWg3bFZNc3ZGUVBqNTN1YlItcFNnWjQwQktwbFhzVExXYkJWUTM2bHNaV3REblgzNFIxbk0xYU41NEVMUnN3cHFOZHJKWTBkQW84WFVHb3paVWtNRXlFQkNIaVZfV2pHbUxsc1BuV0N4Mkxad3ZZMmVnTXplSi0yTTF2dFlVTXB6Vy1XaE9UTFE3UWNjYUNZNlpRSWxnSXRHQjYyU2EwUjExcjd5TFFLb18wXzU4Z0lxUnMuTlhpY3VBSVJxY2pjdU44ajlaOEF5Zw==",
  "client_id" : "https://example.com/wallet/1",
  "kid" : "Ar2IGiWEJnjb57P2V4hLQIaDZuzmt54bN227obY5NSIL",
  "context" : "hsm",
  "type" : "pin_change",
  "pake_session_id" : "08771e9ca5288497dbc8c08a8f48287c4cffc6a4fdb9aa61deffcda5f443a45c"
}
```

Decrypted JWE data payload

```json
{
  "protocol" : "opaque",
  "state" : "finalize",
  "req" : "ArK4WlPlVVL+nX71I1NbqLtWrip4BP87WKcmAWWXxlnrHf3MBX9iS5AvUYE6Q62h1XgJO4lBP6rslBWyVcFF3LMSNGXRRAfpp6tVXUdYMMDpM5oRNgoStkAYKPyaGi/l83Zypy/Uc2ivRLnd46OoQh1ZFL0E1iK8slwYqoi/x31I"
}
```

Change PIN - finalize response

```json
{
  "ver" : "1.0",
  "nonce" : "83b10521221fc2693e22b29086f838d965763a025f1346cad66672bf61bb2ff9",
  "iat" : 1750745569,
  "enc" : "pake",
  "data" : "ZXlKbGJtTWlPaUpCTWpVMlIwTk5JaXdpWVd4bklqb2laR2x5SW4wLi5uaUJubGF1ajdoNGFKZ3B0Lm44NTU5QlBJS05kTUNDVWMuWW44X01HU29oTEp1a3JCb05HSXNyUQ=="
}
```

Decrypted JWE data payload

```json
{
  "msg" : "OK"
}
```

## 4 Service type definitions

This base profile only defines service types for PIN registration, PIN change, and PAKE authentication, providing the
basic platform for creating encrypted session exchange.

Profiles of this document can define any number of service types and the data structures that are communicated under
within each service type exchange.

Each service type MUST define the following:

- The identifier of the service type
- The data structures that are exchanged (requests and responses)
- Whether the data structure is encrypted under a PAKE session key or sent in clear text, or whether it is encoded or
  encrypted in any other way.

# Appendix A: Guidance on security context usage

Informational

## A.1 Separation of security context

The security context as defined in this specification is a versatile tool that presents options for the deployment
infrastructure. How this tool is used is entirely up to the implementer. This section offers some guidance on the
rationale for this design and for what purpose it was intended.

A typical use case for security context separation is if a particular process is:

1) Subject to separate security evaluation and/or certification
2) Requires separate PIN verification (such as a signing process)

**Use-case: Remote HSM**

When a wallet application needs certification against requirements to use an HSM protected key, then it would be
suitable to execute all HSM operations under a separate security context. This enforces that only the client application
resource that has access to the "HSM" client context key can create a secure session under that context and successfully
request operations on the HSM protected keys.

**Use-case: Signing process with separate PIN validation**

This is applicable when the usage of a dedicated signing key requires PIN validation for each instance of usage. This
can be achieved by a unique security context in combination with a service handler policy that imposes restrictions on
services handled in a session under that context. Such a context-dependent service handler policy could be:

1) This context restricts usage of a particular key
2) A service request must be received at a maximum time after session creation
3) A context session is deleted after one service operation (with the designated key).

## A.2 Cryptographic separation between security contexts

A security context, when implemented as intended, offers cryptographic separation between services that are offered
under different contexts. It remains an implementer's choice whether each context uses separate context keys or separate
user PINs or both. The design is intended to allow usage of the same PIN, for the best user experience, while using
separate context keys as the means to achieve cryptographic separation of session keys.

Whether cryptographic separation is achieved is ultimately decided by the choice of PIN hardening and the choice of PAKE
protocol. The design goal above is met when OPAQUE is used and further reinforced by PIN hardening.

## A.3 Supporting multiple devices for a common client ID

The protocol supports when a client is made available on multiple devices under a common client ID. This could be the
case if the same wallet instance is made available to a user on multiple devices but still shares the same data,
attestations, and history.

This is enabled by allowing a common context to use more than one context key, where each device can generate and
register its own unique context key on each device, thus avoiding distribution of private keys between devices.

This feature is enabled by the `kid` parameter in service requests, informing the server of which key that will be used
under this context to negotiate a PAKE session.

However, sharing the same context key may also be desired, in particular when OPAQUE is used as the PAKE protocol.
OPAQUE also outputs a static client storage key. The client can use this key across multiple sessions to encrypt data to
be stored on the server in a way that ensures that the server can never decrypt or access this data. However, in this
case, we do want multiple devices to extract the same storage key, which requires a context key that is shared among the
devices.

This is another reason why it is desired to have separate security contexts. While secure services, e.g. HSM key
operations, use separate per-device context keys; user storage can be handled by another separate security context using
a device-shared context key.
