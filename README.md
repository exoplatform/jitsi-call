# jitsi-call

The call service of eXo Platform for Jitsi: it serves the call page, gives the tokens that open a Jitsi room, and provides the upload link of a recording.
It is a standalone Spring Boot application, set by environment variables.

## Environment variables

The service does not start until `EXO_JWT_SECRET` and `JWT_APP_SECRET` are set, and `SIGNATURE_ALGORITHM`, when set, is `HS256`, `HS384` or `HS512`.

Give each of the two secrets a new random value, generated with:

```
openssl rand -base64 48
```

Then set the same value on the other side:

- `EXO_JWT_SECRET`: in `webconferencing.jitsi.external.secret` of the platform, and sign the `EXO_JWT_TOKEN` of the recording script again with it;
- `JWT_APP_SECRET`: in the secret of the Jitsi server.

### Service

| Variable | What it is for | Required or default | Who holds the same value |
|---|---|---|---|
| `EXO_JWT_SECRET` | Verifies the tokens of the platform and of the recording script, signs the upload links | Required, at least 32 characters | The platform: `webconferencing.jitsi.external.secret` |
| `JWT_APP_SECRET` | Signs the tokens that open a Jitsi room | Required, at least 32 characters (48 with `HS384`, 64 with `HS512`) | The Jitsi server |
| `JWT_APP_ID` | Application id written in those tokens | `exo-jitsi` | The Jitsi server |
| `SIGNATURE_ALGORITHM` | Algorithm of those tokens: `HS256`, `HS384` or `HS512` | `HS256` | The Jitsi server |
| `PUBLIC_URL` | URL of the Jitsi server, used by the call page | Set it: the default is a development server | |
| `EXO_FILE_UPLOAD_URL` | Full address of the platform's upload service for the recordings, used as it is: `https://<platform>/portal/rest/jitsi/upload` | Set it: the default is a development server | |

### `finalize.sh` (run by Jibri to upload a recording)

| Variable | What it is for | Required or default | Who holds the same value |
|---|---|---|---|
| `CALL_APP_URL` | URL of this service | Required | |
| `EXO_JWT_TOKEN` | Token the script presents to this service and to the platform: a JWT signed with `EXO_JWT_SECRET`, with the claim `action` set to `external_auth` | Required | Signed again when `EXO_JWT_SECRET` changes |

### `post-config.sh` (sets the logo of the Jitsi web interface)

| Variable | What it is for | Required or default | Who holds the same value |
|---|---|---|---|
| `CONFIG_FOLDER` | Jitsi configuration folder to update | Required | |
| `CALL_APP_URL` | URL of this service, which serves the logo | Required when `EXO_URL` is not set | |
| `EXO_URL` | URL of the platform, to use its branding logo | Optional | |
