# Publishing Glass Breaker on Google Play

Everything needed for the store is in this folder:

| File | What it's for |
|---|---|
| `listing.md` | App name, descriptions, category, release notes, which graphic goes where |
| `policy-answers.md` | Answers for the content rating, data safety, ads and audience forms |
| `graphics/` | 512 px icon, 1024×500 feature graphic, eight 1080×1920 phone screenshots |
| `../privacy-policy.html` | Privacy policy page (fill in two placeholders, then host it, see step 2) |

The build already meets Play's technical rules: it targets Android 16 (API 36), builds as an app bundle (`.aab`) and has no native code.

---

## Step 1: Create your upload key (once, on your own computer)

You need Java installed (any JDK 17+). Run:

```bash
keytool -genkeypair -v -keystore glassbreaker-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

It asks for a password and your name. **Back up `glassbreaker-upload.jks` and the password somewhere safe**, such as a password manager. You need both for every future update.
If you lose them, Google can reset the upload key, but it takes a support request and some days.

Never commit the `.jks` file. `.gitignore` already blocks `*.jks` and `keystore.properties`.

## Step 2: Host the privacy policy

1. Replace `[DEVELOPER NAME]` and `[CONTACT EMAIL]` with your details in **both** `docs/privacy-policy.html` and
   `app/src/main/java/com/glassbreaker/data/Legal.kt` (the in-app copy), then commit. The name must match the developer
   name on your Play listing.
2. On GitHub: **Settings → Pages → Build and deployment → Deploy from a branch**. Choose the default branch and the `/docs` folder, then save.
3. After a minute the policy is live at
   `https://dheeraj-toolantu.github.io/ShadowPlay/privacy-policy.html`. Open it in a browser to check.

## Step 3: Build and sign the app bundle

Build the unsigned bundle from the project folder:

```bash
gradle :app:bundleRelease
```

The output is `app/build/outputs/bundle/release/app-release.aab`. Sign it with your upload key:

```bash
jarsigner -keystore glassbreaker-upload.jks app/build/outputs/bundle/release/app-release.aab upload
```

**Alternative: let Gradle sign it.** Create `keystore.properties` next to `settings.gradle.kts` (it's git-ignored):

```properties
storeFile=/full/path/to/glassbreaker-upload.jks
storePassword=YOUR_PASSWORD
keyAlias=upload
keyPassword=YOUR_PASSWORD
```

Then `gradle :app:bundleRelease` produces an already-signed bundle.

## Step 4: Create the app in Play Console

1. **Create app**: name *Glass Breaker*, default language English, **Game**, **Free**. Accept the declarations.
2. **App content** (Policy and programs): fill every form using `policy-answers.md`, and paste the privacy policy URL from step 2.
3. **Main store listing**: text and graphics from `listing.md` and `graphics/`.
4. **Play App Signing**: on the first upload, keep the default (Google manages the app signing key). Your `.jks` is only the *upload* key.

## Step 5: Closed test (required for personal accounts)

Personal developer accounts created after November 2023 must run a closed test before releasing publicly:

- At least **12 testers**, opted in for **14 days in a row**.
- **Testing → Closed testing → Create track**. Upload the signed `.aab` and add testers by email list or Google Group.
- Send testers the opt-in link from the track page. They must accept, then install from Play and keep the app installed.
- Open the game now and then over the two weeks, and note any feedback. The production application asks what you learned.
- After 14 days, **Dashboard → Apply for production** and answer the short questionnaire. Google usually replies within about a week.

## Step 6: Release to production

**Production → Create new release**: upload the same signed `.aab` (or a newer one), paste the release notes, set the countries, then **Review → Start rollout**.
First reviews usually take a few days.

---

## Shipping updates later

1. In `app/build.gradle.kts`, increase `versionCode` by 1 (Play rejects a repeated number) and update `versionName`, for example `1.0.1`.
2. Repeat step 3, then upload the bundle to a new release on the same track.
