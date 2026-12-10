# Answers for the Play Console "App content" forms

Play Console → **Policy and programs → App content**. These answers match what the game actually does. In the code, the only permission is `VIBRATE`, there's no internet permission, no ads SDK and no billing.

## Privacy policy

URL of `docs/privacy-policy.html` once it's hosted (see README step 2), for example
`https://dheeraj-toolantu.github.io/ShadowPlay/privacy-policy.html`.

Checklist against Google Play's [User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311):

- [x] Titled "Privacy Policy", and names the app (Glass Breaker, `com.glassbreaker.game`).
- [ ] Names the developer shown on the Play listing, with a privacy contact email (fill the placeholders).
- [x] Lists the data the app accesses, collects, uses and shares (none), and says no third parties receive data.
- [x] Explains secure handling (no data leaves the device; app-private storage).
- [x] States the retention and deletion policy (nothing retained; Reset progress or uninstall deletes it).
- [x] Hosted as a public, non-geofenced HTML page (not a PDF) that players can't edit: GitHub Pages.
- [x] Also available inside the app: **Settings → Privacy Policy**, with a **Full policy** button that opens the URL.
- [x] Matches the Data safety answers below (no data collected or shared).
- [x] No accounts, so the account-deletion requirement doesn't apply.

## App access

**All functionality is available without special access.** There's no login.

## Ads

**No, my app does not contain ads.**

## Content rating (IARC questionnaire)

- **Category:** Game
- **Violence:** No. Obstacles block the runner and a run ends; no characters are hurt and there's no blood.
- **Fear / horror:** No
- **Sexuality / nudity:** No
- **Language (profanity, crude humour):** No
- **Controlled substances (drugs, alcohol, tobacco):** No
- **Gambling:**
  - Real-money gambling: No
  - Simulated gambling: No. Mystery glass gives a random in-game reward, but nothing is bought and there are no casino mechanics.
- **User interaction (chat, user content):** No
- **Shares user's location:** No
- **Digital purchases:** No
- **Unrestricted internet / web browser:** No

Expected result: **Everyone / PEGI 3 / USK 0**, or similar in each region.

## Target audience and content

- **Target age groups:** tick **13–15, 16–17 and 18 and over**. Don't tick any under-13 group.
- **Could the app unintentionally appeal to children?** Answer honestly. If asked, explain that it's an arcade runner for teens and adults with no data collection.

Because no under-13 groups are ticked, the Families policy doesn't apply.

## Data safety

- **Does your app collect or share any of the required user data types?** **No**
  - Android's own device backup is handled by Google on the user's behalf and doesn't count as the developer collecting data.
- Play then shows **"No data collected"** and **"No data shared"** on the listing.

## Government apps, financial features, health, news

**No** to each.

## Advertising ID

**No**, the app doesn't use the advertising ID.
