# Kiss Video app: Backend API

Base URL: `https://aikiss.triviawealth.com` (code: `api/KissApi.kt`, `api/MyTrendApi.kt`)

**Legend:** ✅ = response seen on the live server, 🔶 = shape taken from what the app reads (not seen live: check against the server).

All calls are plain HTTPS; replies are JSON. Most replies carry `"tokens"` (the coin balance on the server); the app copies it into its balance.

## Device id

Every coin call needs a `device_id`: a 32-char hex string = first 32 chars of `SHA-256("kiss:" + ANDROID_ID)`
(fallback: random UUID kept in prefs). It survives clear-data / reinstall. See `KissApi.deviceId()`.

---

## 1. Coins and rewards (per `device_id`)

### POST `/api/register-device` 🔶
Call at app start (`ToolCatalog`). Creates the device and gives the welcome coins once.
```json
// request (application/json)
{ "device_id": "<id>" }
// reply
{ "success": true, "tokens": 50 }
```

### GET `/api/rewards/status?device_id=<id>` ✅
For the Watch & Earn UI (Settings, "no coins" popup).
```json
{ "success": true, "tokens": 50, "reward_tokens": 10, "daily_limit": 5,
  "watched_today": 0, "remaining": 5, "resets_in_seconds": 73562 }
```
- `remaining == 0` → no rewarded ad; show "Next ad in `resets_in_seconds`".
- `reward_tokens` = coins one ad gives, `daily_limit` = ads per day. The app hardcodes neither.

### POST `/api/rewards/claim` 🔶
Call after the rewarded video was watched to the end.
```json
// request (application/json)
{ "device_id": "<id>" }
// 200
{ "success": true, "tokens": 60, "reward_tokens": 10, "remaining": 4,
  "daily_limit": 5, "watched_today": 1, "resets_in_seconds": 73000 }
// 429: daily limit used up
{ "success": false, "error": "...", "tokens": 60 }
```
The app treats HTTP 429 as "limit reached". A network failure shows a Retry dialog (the ad is not shown again).

### GET `/api/images?limit=50` 🔶
Tool catalogue with prices. The app reads `data[]` → `id`, `cost_coins`.
```json
{ "data": [ { "id": "red_lip_gloss", "cost_coins": 10 }, ... ] }
```

---

## 2. AI photo tools (paid in server coins)

`POST <endpoint>`: **multipart/form-data**. The app adds `device_id` to the fields.

| Tool id | Endpoint | Files |
|---|---|---|
| `red_lip_gloss` | `/api/red-lip-gloss` | `image` |
| `waist_slimming` | `/api/waist-slimming` | `image` |
| `try_on_clothes_pro` | `/api/try-on-clothes-pro` | `image` (person) + a second image (clothes) |
| `butt_enhancement` | `/api/butt-enhancement` | `image` |
| `breast_expansion` | `/api/breast-expansion` | `image` |
| `lip_bite_expressions` | `/api/lip-bite-expressions` | `image` |

Reply 🔶:
```json
{ "success": true, "image": "https://.../result.jpg", "tokens": 40 }
// not enough coins
{ "success": false, "code": "INSUFFICIENT_TOKENS", "error": "...", "tokens": 3 }
```
The app treats the codes `INSUFFICIENT_TOKENS`, `INSUFFICIENT_COINS`, `NOT_ENOUGH_TOKENS` as "not enough coins".
(The exact field names for the 2nd image of try-on are in `ToolActivity` / `ToolLauncher`.)

---

## 3. Kissing templates: "mytrend" (free, no `device_id`)

### GET `/api/mytrend/templates` ✅
```json
{ "success": true,
  "templates": { "category": "romance_kissing",
    "templates": [ { "id": "rk_face_kiss", "title": "face_kiss", "faces": 2, "type": "duo",
      "category": "romance_kissing", "duration_s": 9.79, "width": 768, "height": 1344,
      "preview_url": null, "section": "private", "private_category": "kissing",
      "slot_labels": ["Person on the left", "Person on the right"] } ] } }
```
- **`preview_url` is `null` for all 4 templates** (`rk_beach_kiss`, `rk_face_kiss`, `rk_room_kiss`, `rk_sunset_kiss`), so the template screen has no preview video.
  Fill it with an https mp4 link and the app plays it (`OpenTemplateActivity.setupPreviewVideo`),
  or put `res/raw/mytrend_<id>.mp4` in the app.

### POST `/api/mytrend/generate` ✅ (multipart/form-data)
| Field | Type | Notes |
|---|---|---|
| `image` | file | first person (jpg) |
| `image_2` | file | second person, only for `faces: 2` templates |
| `age_confirmed`, `rights_confirmed` | `true` | for `image` |
| `age_confirmed_2`, `rights_confirmed_2` | `true` | for `image_2` |
| `template_id` | text, optional | e.g. `rk_face_kiss` |

```json
{ "success": true, "task_id": "..." }
```

### GET `/api/mytrend/generate/<task_id>` 🔶
Poll until done (the app polls from `ToolRepo.generateTrendVideo`).
```json
{ "success": true, "status": "processing", "progress": 40 }
{ "success": true, "status": "done", "video_url": "https://.../out.mp4" }
{ "success": false, "status": "failed", "error": "..." }
```
The app reads `status|state`, `video_url|video|result_url|output_url|url`, `progress`, `error|message`, and also accepts the whole object nested under `data`.

---

## Where each call is made in the app
| API | Definition | Called from |
|---|---|---|
| register-device | `KissApi.kt` `registerDevice` | `ToolCatalog.kt:30` |
| rewards/status, rewards/claim | `KissApi.kt` `rewardStatus`, `rewardClaim` | `repo/RewardRepo.kt` (via `NoCoinsSheet.watchForCoins`) |
| images | `KissApi.kt` `catalogCosts` | `ToolCatalog.kt:32` |
| photo tools | `KissApi.kt` `generate` | `ToolRepo.kt` |
| mytrend templates / generate / status | `MyTrendApi.kt` | `HomeRepo.kt:59`, `ToolRepo.kt:80,104,107` |

## Not on the server yet
- **Spending coins for mytrend videos (30 coins):** the server does not charge them; the app takes them locally (`CreditsRepo.spendLocal`). Needs an endpoint such as `POST /api/tokens/spend {device_id, amount}` → `{success, tokens}`.
- **Google Play purchases:** coins bought are only added in the app (`CreditsRepo.add`); the server does not know them. Needs a purchase-token verify endpoint.
- **Reward ad proof:** `/rewards/claim` accepts any `device_id` without proof of an ad. Use AdMob server-side verification for real protection.
