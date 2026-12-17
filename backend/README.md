# CropCompass account API

Development API for account creation and profile sync. It stores email, a bcrypt password hash, optional name, district, mandi, and preferred crop in SQLite. It does not store plain-text passwords or browsing activity.

## Run locally

Requires Node.js 20 or newer.

```sh
npm install
npm start
```

The server listens on `127.0.0.1:8000 by default (override with HOST)`. Android emulator builds use `http://10.0.2.2:8000/` by default. Set `CROP_COMPASS_BACKEND_URL` in root `local.properties` for a different API base URL. `/health` returns a small status response.

## Routes

- `POST /v1/auth/signup` with `{ "email", "password", "name?", "district", "mandi?", "preferredCrop" }`
- `POST /v1/auth/login` with `{ "email", "password" }`
- `GET /v1/me` with `Authorization: Bearer <accessToken>`
- `PATCH /v1/me` with the same bearer token and `{ "name?", "district", "mandi?", "preferredCrop" }`

Authentication returns an access token valid for seven days and the profile object. The SQLite file and locally generated signing key are ignored by version control.

Existing SQLite databases are upgraded at startup to add the `mandi` profile field; older account rows receive an empty mandi until the profile is next saved.

## Deployment

This server is a development backend. Deploy behind HTTPS, set `JWT_SECRET` to a stable random secret, attach persistent managed storage, and add rate limiting, monitoring, backups, and a privacy policy before public release. Do not expose it over plain HTTP on a public network.

## Physical Android phone (development)

With dependencies installed, connect one phone, authorize USB debugging and run
`./scripts/connect-phone.sh` from the repository root. It updates the debug APK
without clearing data and forwards the phone’s loopback port 8000 to this Mac.
Keep the USB cable and server connected; repeat after reconnecting. Use only
test credentials with a local debug build. For standalone use set
`CROP_COMPASS_BACKEND_URL=https://your-api-host/` in local.properties and rebuild.
A working HTTPS deployment with persistent storage is required for remote sync.

Guest choices are private app preferences on the device. Signed-in saves update
the server first, then the device cache. Logging out restores the guest choices.
Only the active seven-day session is remembered, not a list of passwords.
