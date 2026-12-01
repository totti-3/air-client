# Microsoft login

Air Client offers two ways to sign in.

## A. With a link (default, no setup)

1. Accounts → **Login with Microsoft** → **Open Microsoft sign-in**.
2. Sign in on the Microsoft page in your browser.
3. You land on an empty white page. Copy its address (`https://login.live.com/oauth20_desktop.srf?code=…`).
4. Paste it into Air Client (the **Paste** button signs in directly when the clipboard holds that address).

The code in the address works once and only for a few minutes. This method uses the public application id of the
Minecraft launcher together with Microsoft's desktop redirect page, as many third-party launchers do. It is not an
officially supported integration, so Microsoft or Mojang can switch it off; method B is the supported one.

## B. With a code (device code flow, needs your own application id)

Air Client signs players in with the official **Microsoft OAuth 2.0 Device Code Flow**,
then Xbox Live → XSTS → Minecraft Services. The player types their password only on
microsoft.com.

Microsoft does not allow a launcher to reuse another application's identity. You need
your own app registration, and Mojang must approve it for the Minecraft API. Until both
are done, sign-in cannot work - this is a requirement of Microsoft and Mojang, not a
missing feature.

## 1. Register the application

1. Open <https://portal.azure.com> → **Microsoft Entra ID** → **App registrations** → **New registration**.
2. Name: `Air Client` (or your own).
3. Supported account types: **Personal Microsoft accounts only**.
4. No redirect URI is needed for the device code flow.
5. After creating it: **Authentication** → **Allow public client flows** → **Yes** → Save.
6. Copy the **Application (client) ID**.

## 2. Request Minecraft API access

New app registrations are rejected by `api.minecraftservices.com` (HTTP 403) until Mojang
approves them. Request access with Mojang's API review form - search for
"Java Edition Game Service API Review" on <https://help.minecraft.net>.
Approval is done by Mojang and can take a while.

## 3. Configure Air Client

Either paste the id into **Settings → Advanced → Microsoft application (client) ID**, or
set the environment variable `AIR_MS_CLIENT_ID` before starting the launcher.

## What the launcher does

| Step | Endpoint |
|---|---|
| Request device code | `login.microsoftonline.com/consumers/oauth2/v2.0/devicecode` (scope `XboxLive.signin offline_access`) |
| Poll for the token | `…/oauth2/v2.0/token` |
| Xbox Live | `user.auth.xboxlive.com/user/authenticate` |
| XSTS | `xsts.auth.xboxlive.com/xsts/authorize` |
| Minecraft | `api.minecraftservices.com/authentication/login_with_xbox` |
| Profile check | `api.minecraftservices.com/minecraft/profile` |

Tokens are stored in `accounts.json` encrypted with the operating system keystore
(Electron `safeStorage`: DPAPI on Windows). Refresh tokens renew the session before a
launch; an expired or revoked session is shown as "Session expired".

Error messages you may see:

- *No Microsoft application (client) id is configured* - step 3 is missing.
- *Minecraft Services rejected this application* - step 2 has not been approved yet.
- *This Microsoft account does not own Minecraft: Java Edition* - wrong account.
