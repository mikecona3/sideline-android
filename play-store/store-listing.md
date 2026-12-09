# Sideline: Google Play store listing

Everything to paste into the Play Console, in the order the Console asks for it.
Graphics are in this folder: `icon-512.png`, `feature-graphic.jpg`, `screenshots/`.
The upload file is `sideline-1.0-1.aab`.

---

## Main store listing (Grow > Store presence > Main store listing)

**App name** (30 characters max)

    Sideline

**Short description** (80 characters max, this one is 77)

    Live scores you can watch: every play acted out on the field, court and rink.

**Full description** (4,000 characters max)

    Sideline turns live scores into something you can watch. Every live game gets a drawn field, court or rink where the players act out each play as it happens. The ball flies on a deep pass, shooters rise for a three, skaters crash the net. When your team scores, a TOUCHDOWN or GOAL banner rolls across the top in their colors, and fireworks go off.

    PRO AND COLLEGE FOOTBALL, BASKETBALL AND HOCKEY
    Follow pro and college football, pro and college basketball, and pro hockey, all in one place. Swipe between sports, and between weeks or days, with one smooth motion.

    THE BEST GAMES FIRST
    Close games, late comebacks and overtime move to the front on their own, so you never miss the finish. A flame marks the hottest games and a clock marks overtime.

    EVERY PLAY, AS IT HAPPENS
    • A live play-by-play feed on every game card
    • Down and distance, the line of scrimmage and the line to gain on the field
    • Key Moments: the plays that swung the game, with how much each one moved the odds
    • Lineups, injuries, team stats and full box scores

    FEEL THE GAME
    • Stadium Mode: your phone rumbles for touchdowns, thuds on turnovers and keeps a heartbeat in the red zone
    • Listen to the Game: tap the speaker on any live game to hear its new plays read out loud. On phones that support Gemini Nano, the calls are written on your phone like a radio announcer.
    • Pick your team and choose how its scores are celebrated: fireworks, confetti, a shockwave or a spotlight

    YOUR TEAMS
    Follow your favorite teams across every sport, browse rosters and open any player for their details.

    SIMPLE AND PRIVATE
    No account, no sign-in and no ads. Your teams and settings stay on your phone.

    Sideline is an independent app. It is not affiliated with, endorsed by or sponsored by any league, team or broadcaster. Team names and logos belong to their respective owners.

**App icon:** `icon-512.png`
**Feature graphic:** `feature-graphic.jpg`
**Phone screenshots** (in this order):
1. `screenshots/01-live-games.jpg`: the live games list with a TOUCHDOWN banner
2. `screenshots/02-game-page.jpg`: a live game page
3. `screenshots/03-basketball.jpg`: the live basketball court
4. `screenshots/04-hockey.jpg`: the live hockey rink with a GOAL banner

## Store settings (Grow > Store presence > Store settings)

- **App category:** Sports
- **Tags:** pick up to 5 from Google's list, e.g. Sports scores, Football, Basketball, Hockey, Sports news
- **Contact email:** mikecona2@gmail.com (shown publicly on the store page)
- **Website:** optional (leave blank, or use https://privacy.mikeconaway.xyz/sideline/ if you want one)

---

## App content (Policy > App content)

**Privacy policy:** https://privacy.mikeconaway.xyz/sideline/ (add the Android section in `privacy-policy-android-section.md` to that page first)

**Ads:** No, my app does not contain ads.

**App access:** All functionality is available without any access restrictions. (There's no login.)

**Content rating** (the IARC questionnaire):
- Category: Reference, News, or Educational
- Answer **No** to every content question (violence, sexuality, language, controlled substances, gambling, user interaction or chat, sharing location, purchases, and so on). The "share a play" option uses Android's share sheet, which isn't in-app communication.
- Expected result: Everyone / PEGI 3

**Target audience:** 13–15, 16–17 and 18+. (Selecting any under-13 group puts the app under Google's Families policy, which adds requirements.)

**News app:** No. (Live scores and play-by-play aren't a news publication.)

**Government app / Financial features / Health:** No / None / None

**Advertising ID:** No. (Checked: the app doesn't use or request the advertising ID.)

**Data safety:**
The app itself sends nothing about the user anywhere. Scores come from ESPN's public feed and helmet images from GitHub; those requests carry only team and game IDs. But Google's ML Kit library (the on-device Gemini Nano voice for Listen to the Game) sends Google diagnostics and usage statistics. Google's ML Kit data disclosure page lists device model and OS, app package and version, install or device identifiers, performance metrics and error codes, all "used for diagnostics and usage analytics", encrypted with HTTPS and not transferred to third parties.

Answers:
- Does your app collect or share any of the required user data types? **Yes**
- Is all of the user data collected by your app encrypted in transit? **Yes**
- Do you provide a way for users to request that their data is deleted? **No**
- Data types collected:
  - **App info and performance:** Diagnostics; Other app performance data
  - **Device or other IDs:** Device or other IDs
- For each data type:
  - Collected: **Yes**. Shared: **No**
  - Processed ephemerally: **No**
  - Required or optional: **Required** (the safest answer, since it comes from a library)
  - Purpose: **Analytics**

---

## Privacy policy

Google's requirements for the privacy policy link:
- A public web page (not a PDF, no login, not blocked in any country) that names the app or you as the developer.
- Contact information for privacy questions.
- It must accurately describe what the **Android** app collects. It has to agree with the Data safety answers above, which means it must mention Google's ML Kit diagnostics.

Your policy at https://privacy.mikeconaway.xyz/sideline/ (checked 2026-12-07) is public HTML, names the app and you, and has contact details, so it can be reused. But it describes only the iOS app, and its "no third-party analytics" statement isn't true of the Android app (Google's ML Kit diagnostics). Add the section in `privacy-policy-android-section.md` to the page and update its "Last updated" date before entering the link in the Play Console.
