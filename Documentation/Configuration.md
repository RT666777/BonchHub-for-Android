# Configuration

The default build is a demo: `bonch.useMockData` is true, the server address is `https://demo.invalid/` and the application id ends with `.demo`. External links, media and university integrations may still use the network. Avoid entering real credentials into a test build.

Settings are read from the ignored `local.properties`. The example is in [local.properties.example](../local.properties.example).

| Setting | Meaning |
|---|---|
| `bonch.applicationId` | Your own application id |
| `bonch.useMockData` | `false` for real accounts |
| `bonch.baseUrl` | Server address with a slash at the end |
| `bonch.apiKey` | Client key, sent as `X-API-Key` |
| `bonch.keystore.path`, `bonch.keystore.password`, `bonch.key.alias`, `bonch.key.password` | Signing of the release build. Without them the debug key is used |
| `bonch.firebase.projectId`, `.appId`, `.apiKey`, `.senderId` | Your Firebase project for push notifications. Without them there are no pushes |

## Real accounts

All forks use the single service operated by the Bonch Hub project. Request a separate client key and the service address from the project owner. Values are packed into the APK, so anyone can read them. Never put private credentials there.

**Fork authors can read the university passwords that users enter in their builds and are responsible for protecting them.** Do not log passwords or send them to analytics or crash reporting services. Only install builds from authors you trust.

With a configured server, open Profile and sign in with university credentials. Check the server address in section 2 of the terms before submitting. The client posts `login`, `password`, `device_label` and `platform` to `/auth/lk/login`, without a bearer token. A successful response supplies the account id and the session. The app keeps the session and the credentials encrypted with an Android Keystore key and clears them on sign-out. The server must also support `/auth/me`, `/auth/refresh` and `/auth/logout`. A 403 indicates that the server rejected the client key.

## Signing and links

Changing the application id or the signing key makes a different app: Android will not install it over the old one. The app registers the `bonchhub-demo` URL scheme.
