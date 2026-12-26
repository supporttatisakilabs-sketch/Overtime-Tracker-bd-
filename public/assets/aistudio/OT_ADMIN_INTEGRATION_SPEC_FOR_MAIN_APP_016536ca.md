# OT Admin ↔ Main App (`com.overtime.bd`) চূড়ান্ত ইন্টিগ্রেশন স্পেসিফিকেশন ও পরিকল্পনা

> **নির্দেশনা (মেইন অ্যাপের AI-এর জন্য):**
> এই ফাইলে **OT Admin (`com.overtime.bd.admin`)** অ্যাপের **বর্তমান, লাইভ ও চূড়ান্ত** আর্কিটেকচার, Firestore স্কিমা, ফিল্ডের নাম, ডেটা টাইপ, সিকিউরিটি রুলস ও ঝুঁকি সমাধান দেওয়া হয়েছে।
> **কোনো নতুন প্রস্তাবিত নাম (যেমন `app_config/ad_control` বা `app_config/app_status`) ব্যবহার করবেন না।** নিচে দেওয়া **OT Admin-এর আসল সিস্টেম ও নামগুলোই** ১০০% হুবহু মেইন অ্যাপে ইন্টিগ্রেট করুন।

---

## ১. নিশ্চিত পরিচয় ও প্রোজেক্ট তথ্য (Verified Facts)

- **Firebase Project ID:** `overtime-tracker-bd-76e60`
- **Main App Package Name:** `com.overtime.bd` (বর্তমান ভার্সন: `v1.1.12`, `versionCode 44`)
- **OT Admin Package Name:** `com.overtime.bd.admin` *(একই Firebase প্রোজেক্টে আলাদা Android App হিসেবে ইতিমধ্যেই নিবন্ধিত)*
- **OT Admin Debug SHA-1 (নিবন্ধিত):** `AD:DD:AD:0F:E5:A9:F1:8D:BE:C1:30:F2:D6:88:3A:3B:21:C5:44:56`
- **Admin Firebase Auth UID:** `J51IP26d1kbXst8cf7VFe9SI4xJ2`
- **Admin Verified Email:** `freefiremahmud072@gmail.com` (`email_verified == true`)
- **ফ্রি টিয়ার শর্ত:** **$0 Firebase Spark Free Tier** (কোনো Cloud Functions নেই, কোনো `addSnapshotListener()` নেই)।

---

## ২. Exact Collection ও Document নামসমূহ (একটিও অক্ষর বদলাবেন না)

### ক) মেইন অ্যাপ যেগুলো পড়বে (`app_config/*` — কেবল `allow get`, কোনো `list/write/delete` নয়)
1. `app_config/version_control` *(বিদ্যমান — ভার্সন গেট ও আপডেট ডায়ালগ)*
2. `app_config/remote_flags` *(অ্যাড কন্ট্রোল, কিল-সুইচ, কুলডাউন, মেইনটেন্যান্স ও ফিচার টগল)*
3. `app_config/in_app_notices` *(সর্বোচ্চ ১০টি ইন-অ্যাপ নোটিশ / Known Issue কার্ড)*
4. `app_config/support_links` *(সাপোর্ট, কমিউনিটি ও লিগ্যাল লিংক)*
5. `app_config/domain_presets` *(ডিফল্ট ওভারটাইম মাল্টিপ্লায়ার, কারেন্সি, ব্যাকআপ রিমাইন্ডার, ছুটির নোট)*

### খ) OT Admin-এর নিজস্ব কালেকশনসমূহ *(মেইন অ্যাপ এগুলো পড়বে বা লিখবে না, কিন্তু `firestore.rules`-এ অবশ্যই রাখতে হবে)*
- `admin_announcements/{announcementId}` — FCM ড্রাফট ও হিস্ট্রি
- `admin_metrics_snapshots/{dateId}` — Play Console দৈনিক মেট্রিক্স স্ন্যাপশট
- `admin_config_history/{historyId}` — অপরিবর্তনীয় রোলব্যাক স্ন্যাপশট (append-only)
- `admin_audit_logs/{logId}` — অপরিবর্তনীয় অডিট লগ (append-only)
- `admin_security/{uid}` — OT Admin অ্যাপের PIN/বায়োমেট্রিক লক হ্যাশ (শুধু নিজের UID)
- `users/{userId}` — **মেইন অ্যাপের বিদ্যমান ওনার রুলস অক্ষত থাকবে**; শুধু OT Admin-এর মোট ইউজার গণনার (`AggregateSource.SERVER` count) জন্য `allow list: if isAdmin();` থাকবে। ৯টি প্রাইভেট সাবকালেকশন কেবল `isOwner(userId)` থাকবে।

---

## ৩. চূড়ান্ত Firestore Security Rules (`firestore.rules`)

> **গুরুত্বপূর্ণ:** নিচের রুলসটি OT Admin-এর সাথে ১০০% সামঞ্জস্যপূর্ণ এবং UID + verified email দুই স্তরে সুরক্ষিত। কোনো অতিরিক্ত ভ্যালিডেশন যোগ করবেন না যাতে OT Admin-এর optional ফিল্ড (`updated_at`, `updated_by`, খালি না থাকলে বাদ যাওয়া ভাষার ফিল্ড) সেভ করতে গিয়ে `PERMISSION_DENIED` না আসে।

```rules
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {

    function isOwner(userId) {
      return request.auth != null
        && request.auth.uid != null
        && request.auth.uid == userId;
    }

    function isAdmin() {
      return request.auth != null
        && request.auth.uid == 'J51IP26d1kbXst8cf7VFe9SI4xJ2'
        && request.auth.token.email == 'freefiremahmud072@gmail.com'
        && request.auth.token.email_verified == true;
    }

    match /users/{userId} {
      allow get, create, update, delete: if isOwner(userId);
      allow list: if isAdmin();

      match /overtime_records/{recordId} {
        allow read, write: if isOwner(userId);
      }

      match /piece_rate_records/{recordId} {
        allow read, write: if isOwner(userId);
      }

      match /monthly_salary_settings/{yearMonth} {
        allow read, write: if isOwner(userId);
      }

      match /deduction_records/{recordId} {
        allow read, write: if isOwner(userId);
      }

      match /trash_records/{trashId} {
        allow read, write: if isOwner(userId);
      }

      match /festival_bonuses/{yearMonth} {
        allow read, write: if isOwner(userId);
      }

      match /deleted_records/{tombstoneId} {
        allow read, write: if isOwner(userId);
      }

      match /personal_expenses/{expenseId} {
        allow read, write: if isOwner(userId);
      }

      match /cleared_months/{yearMonth} {
        allow read, write: if isOwner(userId);
      }
    }

    match /app_config/{docId} {
      allow get: if docId in ['version_control', 'remote_flags', 'in_app_notices', 'support_links', 'domain_presets'] || isAdmin();
      allow list, create, update: if isAdmin();
      allow delete: if false;
    }

    match /admin_announcements/{announcementId} {
      allow read, write: if isAdmin();
    }

    match /admin_metrics_snapshots/{dateId} {
      allow read, write: if isAdmin();
    }

    match /admin_config_history/{historyId} {
      allow read, create: if isAdmin();
      allow update, delete: if false;
    }

    match /admin_audit_logs/{logId} {
      allow read, create: if isAdmin();
      allow update, delete: if false;
    }

    match /admin_security/{uid} {
      allow read, write: if isAdmin() && request.auth.uid == uid;
    }

    match /{document=**} {
      allow read, write: if false;
    }
  }
}
```

---

## ৪. Exact Field Schema (OT Admin কোড থেকে হুবহু নেওয়া)

> **R8 / ProGuard নিরাপত্তা নিয়ম:** কোনো reflection-based `doc.toObject(...)` ব্যবহার করবেন না। ম্যানুয়ালি `doc.getBoolean(...)`, `doc.getLong(...)`, `doc.getString(...)` বা `(data[key] as? Number)?.toInt()` দিয়ে সেফ ডিফল্টসহ পার্স করবেন।

### ক) `app_config/version_control` *(বিদ্যমান `AppUpdateChecker.kt` ১০০% অক্ষত থাকবে)*
| ফিল্ড নাম | টাইপ | ডিফল্ট | বিবরণ |
|---|---|---|---|
| `min_version_code` | Number (Int) | `44` | ন্যূনতম সমর্থিত ভার্সন |
| `latest_version_code` | Number (Int) | `44` | সর্বশেষ প্রকাশিত ভার্সন |
| `recommended_version_code` | Number (Int) | `44` | ঐচ্ছিক সুপারিশকৃত ভার্সন |
| `force_update` | Boolean | `false` | বাধ্যতামূলক আপডেট (dismiss বাটন সরাবে) |
| `update_url` | String | Play Store URL | শুধু `https://` বা `market://` গ্রহণ করুন |
| `play_store_url` | String | Play Store URL | শুধু `https://` বা `market://` গ্রহণ করুন |
| `review_prompt_min_sessions` | Number (Int) | `5` | ইন-অ্যাপ রিভিউ প্রম্পট ন্যূনতম সেশন |
| `review_prompt_cooldown_days` | Number (Int) | `30` | রিভিউ প্রম্পট কুলডাউন (দিন) |
| `update_title_<lang>` | String (optional) | ডিফল্ট টেক্সট | `<lang>` = `en`, `bn`, `hi`, `ta`, `ar` |
| `update_desc_<lang>` | String (optional) | ডিফল্ট টেক্সট | `<lang>` = `en`, `bn`, `hi`, `ta`, `ar` |
| `update_btn_text_<lang>` | String (optional) | ডিফল্ট টেক্সট | `<lang>` = `en`, `bn`, `hi`, `ta`, `ar` |
| `dismiss_btn_text_<lang>` | String (optional) | ডিফল্ট টেক্সট | `<lang>` = `en`, `bn`, `hi`, `ta`, `ar` |
| `updated_at`, `updated_by` | Timestamp, String | অডিট | OT Admin স্বয়ংক্রিয়ভাবে লেখে |

### খ) `app_config/remote_flags` *(অ্যাড কন্ট্রোল, কিল-সুইচ, মেইনটেন্যান্স ও ফিচার টগল)*
| ফিল্ড নাম | টাইপ | ডিফল্ট | সীমা / নিয়ম |
|---|---|---|---|
| `ads_enabled` | Boolean | `true` | মাস্টার অ্যাড সুইচ |
| `banner_ads_enabled` | Boolean | `true` | Banner অ্যাড চালু/বন্ধ |
| `interstitial_enabled` | Boolean | `true` | Interstitial অ্যাড চালু/বন্ধ |
| `native_ads_enabled` | Boolean | `false` | Native অ্যাড চালু/বন্ধ |
| `app_open_ads_enabled` | Boolean | `false` | App Open অ্যাড চালু/বন্ধ |
| `rewarded_ads_enabled` | Boolean | `false` | Rewarded অ্যাড চালু/বন্ধ |
| `ad_crisis_kill_switch` | Boolean | `false` | `true` হলে **সব ধরনের অ্যাড তাৎক্ষণিক বন্ধ** |
| `interstitial_cooldown_sec` | Number (Int) | `60` | মেইন অ্যাপে হার্ড ক্যাপ: `coerceIn(30, 3600)` |
| `max_interstitials_per_day` | Number (Int) | `6` | `coerceIn(0, 100)` (লোকাল তারিখ অনুযায়ী গুনুন) |
| `app_open_cooldown_hours` | Number (Int) | `4` | `coerceIn(1, 72)` |
| `new_user_ad_grace_days` | Number (Int) | `2` | `coerceIn(0, 30)` (`firstInstallTime` থেকে হিসাব) |
| `maintenance_mode_enabled` | Boolean | `false` | ক্লাউড মেইনটেন্যান্স অবস্থা *(লোকাল এন্ট্রি কখনো ব্লক করবেন না)* |
| `maintenance_banner_enabled` | Boolean | `false` | সফট মেইনটেন্যান্স ব্যানার দেখানো |
| `maintenance_start_utc` | String (optional) | `""` | ISO UTC সময় (খালি হলে ইগনোর করুন) |
| `maintenance_end_utc` | String (optional) | `""` | ISO UTC সময় (খালি হলে ইগনোর করুন) |
| `maintenance_banner_text_<lang>` | String (optional) | `""` | `en`, `bn`, `hi`, `ta`, `ar` (না থাকলে `en` ফলব্যাক; `ar`-এ RTL) |
| `feature_cloud_sync_enabled` | Boolean | `true` | `false` হলে নতুন সিঙ্ক ট্রিগার পজ করুন; লোকাল ডেটা নিরাপদ থাকবে |
| `feature_pdf_export_enabled` | Boolean | `true` | `false` হলে PDF এক্সপোর্ট বাটনে সাময়িক বন্ধ বার্তা |
| `feature_piece_rate_enabled` | Boolean | `true` | `false` হলে নতুন piece-rate এন্ট্রি বন্ধ; পুরোনো রেকর্ড দেখা যাবে |
| `updated_at`, `updated_by` | Timestamp, String | অডিট | OT Admin স্বয়ংক্রিয়ভাবে লেখে |

> **অ্যাড ইউনিট ID সংক্রান্ত গুরুত্বপূর্ণ তথ্য:** বর্তমানে OT Admin-এ `banner_ad_unit_id`, `interstitial_ad_unit_id` বা `interstitial_load_timeout_sec` ফিল্ড **নেই**। তাই মেইন অ্যাপে Debug বিল্ডে Google Test Ad ID এবং Release বিল্ডে বর্তমান হার্ডকোডেড নিরাপদ Release Ad Unit ID-ই (`Banner`/`Interstitial`) অপরিবর্তিত রাখুন।

### গ) `app_config/in_app_notices` *(নোটিশ ও Known Issues কার্ড)*
| ফিল্ড নাম | টাইপ | বিবরণ |
|---|---|---|
| `notices_json` | String (JSON Array) | সর্বোচ্চ ১০টি অবজেক্টের JSON array স্ট্রিং |
| `active_count` | Number (Int) | সক্রিয় নোটিশের সংখ্যা |
| `updated_at`, `updated_by` | Timestamp, String | অডিট ফিল্ড |

`notices_json`-এর প্রতিটি আইটেমের exact ফিল্ড:
```json
{
  "id": "notice_1735100000000",
  "severity": "info",
  "enabled": true,
  "dismissible": true,
  "target_min_version": 1,
  "target_max_version": 999,
  "start_utc": "",
  "end_utc": "",
  "titles": { "en": "", "bn": "", "hi": "", "ta": "", "ar": "" },
  "bodies": { "en": "", "bn": "", "hi": "", "ta": "", "ar": "" },
  "cta_label": "",
  "cta_url": ""
}
```
*(নিয়ম: `severity` = `"info" | "warning" | "critical"`; ইউজার `dismissible == true` নোটিশ ক্লোজ করলে লোকাল স্টোরেজে সেই `id` সেভ রাখুন যাতে নতুন `id` না আসা পর্যন্ত আবার না দেখায়; `cta_url` অবশ্যই `https://` দিয়ে শুরু হলে তবেই ওপেন করুন।)*

### ঘ) `app_config/support_links` *(সাপোর্ট, কমিউনিটি ও লিগ্যাল লিংক)*
- `support_whatsapp_url`, `support_telegram_url`, `facebook_page_url`, `youtube_tutorial_url`, `privacy_policy_url`, `terms_url`, `faq_url`, `support_email` (সব `String`)
- `updated_at` (`Timestamp`), `updated_by` (`String`)
- *(নিয়ম: শুধু নন-এম্পটি ও `https://` যুক্ত URL হলে মেইন অ্যাপের ডিফল্ট লিংকের বদলে ব্যবহার করুন; খালি/অফলাইন হলে আগের হার্ডকোডেড ডিফল্ট থাকবে।)*

### ঙ) `app_config/domain_presets` *(নন-PII ডিফল্ট সাজেশন)*
- `default_overtime_multipliers_csv` (`String`, default `"1.5, 2.0, 2.5"`)
- `default_backup_reminder_days` (`Number / Int`, default `7`, `1..90`)
- `currency_defaults_csv` (`String`, default `"BDT, INR, SAR, AED, MYR"`)
- `holiday_notes_json` (`String`, JSON object)
- `updated_at` (`Timestamp`), `updated_by` (`String`)
- *(নিয়ম: শুধু নতুন এন্ট্রির ডিফল্ট সাজেশন হিসেবে ব্যবহার করুন; পুরোনো রেকর্ড বা হিসাবের ফর্মুলা কখনো বদলাবেন না।)*

### চ) FCM পুশ নোটিফিকেশন কনস্ট্যান্টস ($0 Spark Console Flow)
- **Notification Channel ID:** `fcm_announcements_channel`
- **Supported Topics:** `all_users`, `lang_en`, `lang_bn`, `lang_hi`, `lang_ta`, `lang_ar`
- **Deep-Link Targets:** `home`, `overtime_log`, `monthly_report`, `backup_settings`, `play_store`

---

## ৫. মেইন অ্যাপে ঠিক যা যা ইন্টিগ্রেট করতে হবে

1. **`RemoteAppConfigManager` + `DataStore` (অথবা বিদ্যমান ক্যাশ স্টোর):**
   - কোনো `addSnapshotListener()` ব্যবহার করবেন না।
   - ক্যাশের বয়স **৪ ঘণ্টা (বা ২–৬ ঘণ্টা TTL)** পার হলেই শুধু একবার `.get()` কল করবে (ইন-ফ্লাইট গার্ডসহ)।
   - ফেচ ফেইল, অফলাইন বা `PERMISSION_DENIED` হলে নীরবে সর্বশেষ ক্যাশ বা সেফ ডিফল্ট দিয়ে চলবে—কোনো ক্র্যাশ বা লোডিং ব্লকার থাকবে না।
   - **অফলাইন-ফার্স্ট অগ্রাধিকার:** অ্যাপ ওপেনের সাথে সাথেই ক্যাশ/ডিফল্ট দিয়ে চালু হবে।
2. **Ad Guard সংযোগ (বিদ্যমান `AdmobBanner` / `InterstitialAdManager` ও অন্যান্য অ্যাডে):**
   - `ad_crisis_kill_switch == true` বা `ads_enabled == false` হলে **সব ধরনের অ্যাড লোড/শো সঙ্গে সঙ্গে স্কিপ** করবে।
   - আলাদা ফরম্যাট টগল (`banner_ads_enabled`, `interstitial_enabled`, `native_ads_enabled`, `app_open_ads_enabled`, `rewarded_ads_enabled`) মানবে।
   - `new_user_ad_grace_days`, `interstitial_cooldown_sec` (min `30s`, max `3600s`), `max_interstitials_per_day`, এবং `app_open_cooldown_hours` প্রয়োগ করবে।
   - Debug বিল্ডে Google Test Ad ID ও Release বিল্ডে বর্তমান নিরাপদ Release Ad Unit ID অক্ষত থাকবে।
3. **Maintenance Banner ও Notice Banner UI:**
   - হোমের উপরে স্ক্রলের ভেতরে / টপবারের নিচে আলাদা প্যাডিংয়ে দেখাবে—নিচের `AdmobBanner` বা কোনো বাটন কখনোই ঢাকবে না।
   - আরবি (`ar`) ভাষায় সঠিক `LayoutDirection.Rtl` সমর্থন থাকবে।
   - **`maintenance_mode_enabled == true` হলেও ইউজারদের লোকাল ওভারটাইম ডেটা দেখা ও নতুন লোকাল এন্ট্রি করা কখনো ব্লক করা হবে না।**
4. **Feature Toggle গার্ড (ডেটা কখনো ডিলিট/হাইড হবে না):**
   - `feature_cloud_sync_enabled == false`: সিঙ্ক ট্রিগার পজ করে ছোট বার্তা দেখাবে।
   - `feature_pdf_export_enabled == false`: PDF এক্সপোর্ট বাটনে সাময়িক বন্ধ বার্তা দেখাবে।
   - `feature_piece_rate_enabled == false`: নতুন piece-rate এন্ট্রি বন্ধ রাখবে, কিন্তু পুরোনো রেকর্ড দেখা যাবে।
5. **Support Links ও Domain Presets:**
   - শুধু নন-এম্পটি ভ্যালু থাকলে প্রয়োগ করবে; খালি হলে মেইন অ্যাপের বর্তমান ডিফল্ট চালু থাকবে।
6. **প্রাইভেসি ও বিদ্যমান ডেটা সুরক্ষা:**
   - Room DB, DAO, মাইগ্রেশন, স্যালারি/OT হিসাব ফর্মুলা ও ৯টি `users/{userId}` সাবকালেকশনে **কোনো পরিবর্তনই করবেন না।**

---

## ৬. সম্পূর্ণ ঝুঁকি বিশ্লেষণ ও ১০০% সমাধান (Risk Register)

| # | সম্ভাব্য ঝুঁকি | প্রভাব | ১০০% সমাধান |
|---|---|---|---|
| ১ | **Unauthorized Write / হ্যাকিং ঝুঁকি** | অননুমোদিত কেউ কনফিগ বা আপডেট লিংক বদলে দিতে পারে | `firestore.rules`-এ `isAdmin()` = নির্দিষ্ট `UID` (`J51IP26d1kbXst8cf7VFe9SI4xJ2`) + `email == 'freefiremahmud072@gmail.com'` + `email_verified == true` এবং `allow delete: if false;`। |
| ২ | **OT Admin বনাম Main App স্কিমা অমিল** | রিমোট কনফিগ কাজ করবে না | কোনো নতুন নাম নয়—OT Admin-এর আসল `remote_flags`, `in_app_notices`, `support_links`, `domain_presets` এবং হুবহু ফিল্ড নাম বাধ্যতামূলক। |
| ৩ | **অতিরিক্ত Strict Rules-এ OT Admin সেভ ফেইল** | `updated_at`/`updated_by` বা optional ফিল্ড লেখার সময় `PERMISSION_DENIED` | ধারা ৩-এর হুবহু `firestore.rules` ব্যবহার করুন; অতিরিক্ত regex/allowlist যোগ করবেন না। |
| ৪ | **Test Ad ID রিলিজে যাওয়া / অ্যাড পলিসি লঙ্ঘন** | আয় বন্ধ বা AdMob অ্যাকাউন্ট সাসপেনশন | রিমোট Ad Unit ID ফিল্ড নেই, তাই Release-এ হার্ডকোডেড নিরাপদ ID ও Debug-এ Test ID লক থাকবে + `interstitial_cooldown_sec` সর্বনিম্ন `30` সেকেন্ড ও ডেইলি ক্যাপ + `ad_crisis_kill_switch`। |
| ৫ | **মেইনটেন্যান্স বা `force_update` ভুল করে চালু থাকা** | শ্রমিকরা বেতন/ওভারটাইম হিসাব দেখতে পারবেন না | অফলাইন/লোকাল রিড ও এন্ট্রি কখনো ব্লক হবে না; OT Admin-এ Safe Mode + হাই-রিস্ক কনফার্মেশন + Diff Confirm + ১-ট্যাপ Rollback সক্রিয় আছে। |
| ৬ | **Spark $0 রিড কোটা শেষ হওয়া** | দৈনিক ৫০,০০০ রিড সীমা ছাড়িয়ে যাওয়া | শূন্য `addSnapshotListener()`, ৪ ঘণ্টার TTL ক্যাশ + `in-flight` গার্ড (১,০০০ DAU-তে মাত্র ~৪,০০০ রিড/দিন)। |
| ৭ | **কনফিগ ডকুমেন্ট ডিলিট বা ভুল টাইপ** | অ্যাপ ক্র্যাশ করতে পারে | `allow delete: if false;` + ম্যানুয়াল defensive parsing (`as? Boolean ?: default`, `as? Number`) + `try/catch` ফলব্যাক। |
| ৮ | **ফিশিং বা `http://` লিংক** | Play Store পলিসি ঝুঁকি | `update_url`, `cta_url`, ও `support_*_url`-এ মেইন অ্যাপ শুধু `https://` (বা আপডেট লিংকে `market://`) ওপেন করবে। |
| ৯ | **নোটিশ ব্যানার `AdmobBanner` ঢেকে ফেলা** | অ্যাক্সিডেন্টাল অ্যাড ক্লিক ঝুঁকি | ব্যানার শুধু স্ক্রলের ভেতরে / টপবারের নিচে রেন্ডার হবে; বটম ব্যানারের সাথে ওভারল্যাপ করবে না। |
| ১০ | **R8 / Release Minification ক্র্যাশ** | রিলিজ APK-তে ফিল্ড হারানো | কোনো `toObject()` নয়—ম্যানুয়াল `doc.get(...)` / `doc.getString(...)` ব্যবহার। |
| ১১ | **পুরোনো ইউজার ডেটা লস** | ওয়ার্কারদের হিসাব হারানোর ঝুঁকি | Room DB, স্যালারি ক্যালকুলেশন ও `users/{userId}`-এর ৯টি সাবকালেকশন ১০০% অপরিবর্তিত। |
| ১২ | **Release Keystore সাইনিং (OT Admin)** | পরে Release APK বানালে Google Sign-In ফেইল করতে পারে | Debug APK-র SHA-1 ইতিমধ্যেই যুক্ত আছে; ভবিষ্যতে Release keystore ব্যবহার করলে তার SHA-1/SHA-256 Firebase Console → `com.overtime.bd.admin`-এ যুক্ত করতে হবে। |

---

## ৭. বাস্তবায়ন ও টেস্ট ক্রম (Main App)
1. আগে ধারা ৩-এর `firestore.rules` Firebase Console-এ **Publish** করুন।
2. মেইন অ্যাপে `RemoteAppConfigManager` + ক্যাশ + `Ad Guard` + `Maintenance/Notice Banner` + `Feature Toggles` + `Support Links/Presets` যুক্ত করুন।
3. নিশ্চিত করুন প্রোজেক্টে কোনো `addSnapshotListener()` নেই এবং বিল্ড/ইউনিট টেস্ট পাস করছে।
4. টেস্ট ফোনে `maintenance_banner_enabled = true` ও `ad_crisis_kill_switch = true` পরীক্ষা করে, **দুটিই আবার `false` করে** Play Store-এ Staged Rollout (১০%–২০%) দিন।
