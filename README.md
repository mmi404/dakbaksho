# ডাকবাক্স · Dakbaksho

A post box for letters to yourself. Write one now, choose the day it should open, and seal it.
On that day, at 9 in the morning, it pops up on your phone. Write your name and it opens.

Made for the new year: tell the person you'll be next January what you hope to have done by then.

**[Website](https://dakbaksho.mmi404.com)** · **[Download the APK](https://github.com/mmi404/dakbaksho/releases/latest/download/dakbaksho.apk)** · Android 8.0 or newer · under 1 MB · free, no ads, no account

| Write | It arrives | Your letters | Read |
| --- | --- | --- | --- |
| <img src="docs/write.png" width="200" alt="Writing a letter on ruled paper"> | <img src="docs/arrive.png" width="200" alt="A letter on the lock screen, asking for a name"> | <img src="docs/list.png" width="200" alt="Home screen listing letters that have arrived"> | <img src="docs/read.png" width="200" alt="An opened letter in handwriting"> |

বাংলায়: নিজেকে একটা চিঠি লিখুন, তারিখ ঠিক করুন, খামে ভরে দিন। সেই দিন সকাল ৯টায় চিঠিটা ফোনে হাজির হবে।
নিজের নাম লিখলেই খুলবে। চিঠি থাকে শুধু আপনার ফোনেই।

## How it works

1. Tap **+** and write. Choose from four English and four Bangla fonts, mostly handwriting.
2. Sign it with a name and tap **Seal**. Then choose when it opens: New Year, in a month, six months, a year, or any day
   on the calendar. You can't read, change or delete it until that day.
3. At 9 am on the day, the letter fills the lock screen. There's no need to open the app.
4. Write the name you signed with. The envelope opens, and the letter stays in your list.

## Install

1. Download [`dakbaksho.apk`](https://github.com/mmi404/dakbaksho/releases/latest/download/dakbaksho.apk) and open it.
2. Android asks whether to allow installs from your browser or file manager. Allow it.
3. Seal your first letter. The app then lists what your phone needs to allow, with a button for each:

| Access | Why |
| --- | --- |
| Notifications | Without this, letters can't reach you. |
| Show on the lock screen | The letter fills the screen when the phone is locked. Android 14+. |
| Open over other apps | The letter opens by itself while you're using the phone. Otherwise you get a banner. |
| Wait for months | Android 12+ puts apps you haven't opened for a few months to sleep and cancels their alarms. Turn this off, or a letter for next year may not come. |
| Run in the background | Keeps battery saving from stopping the letter. |
| Autostart | Only on Xiaomi, Oppo, Vivo, Realme and similar phones, which stop apps in the background. |

If the switch for "Open over other apps" is greyed out, open App info for Dakbaksho, tap ⋮, then *Allow restricted settings*.

## Good to know

- The app opens clean. A sealed letter stays out of sight until its day, then appears on the home screen.
- The name is there for the feeling of opening your own letter. It isn't a password, so don't write secrets.
- The app follows the phone's language, Bangla or English. On Android 13+ you can choose one just for this app
  in its App info, under Language.
- Letters live only on your phone. **Uninstalling the app or changing phones loses them.**
- If the phone is off at 9, the letter arrives when it's next switched on.
- After a **Force stop** in Settings, Android holds letters back until you open the app again.
- The app has no account, no ads and no trackers. It sends two counts, "one more user" and "one more letter",
  with no id and nothing from the letter. See [`Count.java`](app/src/main/java/app/dakbaksho/Count.java)
  and [`server/worker.js`](server/worker.js).

## Build

Needs JDK 17+ and the Android SDK. There are no library dependencies.

    ./gradlew assembleRelease      # app/build/outputs/apk/release/

Release builds are signed when `keystore.properties` exists (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
Keep that file and the key safe and out of git: updates must be signed with the same key.

The counter is a small Cloudflare Worker. It also serves the landing page in
`server/public`, and the totals are public at <https://dakbaksho.mmi404.com/count>.
Your own builds don't add to them: `countUrl` in `gradle.properties` is empty, and while it is, the app never uses
the network. To run your own counter, set your domain in `server/wrangler.jsonc`, run `cd server && npx wrangler deploy`,
and put the address in `countUrl`.

To change the handwriting fonts, edit and run `python tools/fonts.py`.

## Licence

GPL-3.0-or-later. Fonts, in [`tools/fonts-src`](tools/fonts-src), keep their own licences:

| Font | Author | Licence |
| --- | --- | --- |
| Ekushey Sharifa, Ekushey Puja | ekushey.org contributors | GPL-2.0-or-later with font exception |
| BenSen Handwriting | Subrata Sen | GPL-2.0-or-later with font exception |
| Galada | Black Foundry, Pablo Impallari | OFL-1.1 |
| Caveat | The Caveat Project Authors | OFL-1.1 |
| La Belle Aurore | Kimberly Geswein | OFL-1.1 |
| Reenie Beanie | James Grieshaber | OFL-1.1 |
| Homemade Apple | Font Diner | Apache-2.0 |
