# CropCompass account API

Development API for account creation and profile sync. It stores email, a bcrypt password hash, name, district, and preferred crop in SQLite. It does not store plain-text passwords or browsing activity.

## Run locally

Requires Node.js 20 or newer.

```sh
npm install
npm start
```

The server listens on `0.0.0.0:8000`. Android emulator builds use `http://10.0.2.2:8000/` by default. Set `CROP_COMPASS_BACKEND_URL` in root `local.properties` for a different API base URL. `/health` returns a small status response.

## Routes

- `POST /v1/auth/signup` with `{ "email", "password", "name", "district", "preferredCrop" }`
- `POST /v1/auth/login` with `{ "email", "password" }`
- `GET /v1/me` with `Authorization: Bearer <accessToken>`
- `PATCH /v1/me` with the same bearer token and `{ "name", "district", "preferredCrop" }`

Authentication returns an access token valid for seven days and the profile object. The SQLite file and locally generated signing key are ignored by version control.

## Deployment

This server is a development backend. Deploy behind HTTPS, set `JWT_SECRET` to a stable random secret, attach persistent managed storage, and add rate limiting, monitoring, backups, and a privacy policy before public release. Do not expose it over plain HTTP on a public network.
