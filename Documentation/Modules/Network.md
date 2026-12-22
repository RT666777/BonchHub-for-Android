# Network

Retrofit over OkHttp. Each feature declares its own API interface and a remote data source with a `Mock…` and a `Retrofit…` implementation.

- **There are two clients.** `@AuthClient` sends only the client key and is used for signing in and refreshing. `@SessionClient` adds the access token. A 401 from the sign-in means a wrong password, so that request must not try to refresh the session.
- **Session refresh must stay single.** Refresh tokens are single use, and the server treats a repeated one as stolen. `TokenRefresher` holds a lock and reads the stored session again inside it. `TokenRefresherTest` covers this.
- **The access token goes only to the service host.** Never attach it to university or media URLs.
- **Honour the server's wait time.** `ApiErrorInterceptor` turns every 429 into a rate limit message for the whole app. A screen checks `isShownAsRateLimitAlert` and does not show its own error as well. Do not add immediate retries.
- **Never log** passwords, tokens or request bodies. `RequestLoggingInterceptor` prints only the method, path and result, and only in debug builds.
- **`core/lkdirect` reads the university account from the phone.** `LkAccess` chooses between the server and the phone. An action that must not happen twice, such as a message to a teacher, is repeated only if the server certainly did not reach the university.
- **Credentials are encrypted** with an Android Keystore key. Data that cannot be decrypted counts as signed out.
