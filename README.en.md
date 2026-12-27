<p align="center">
  <img src="docs/www/app-icon.png" width="112" alt="Ogneliss Dialer icon">
</p>

<h1 align="center">Ogneliss Dialer</h1>

<p align="center">
  Calls, contacts and SMS for Android — no internet access, no ads
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.ogneliss.dialer"><b>Google Play</b></a> ·
  <a href="https://www.rustore.ru/catalog/app/com.ogneliss.dialer"><b>RuStore</b></a> ·
  <a href="https://github.com/oedante/OgnelissDialer/releases/latest"><b>APK</b></a> ·
  <a href="https://ogneliss.ru/dialer/">Website</a> ·
  <a href="https://ogneliss.ru/dialer/faq">FAQ</a>
</p>

<p align="center">
  <a href="README.md">Русский</a> · <b>English</b>
</p>

Ogneliss Dialer replaces the stock Phone app and, if you like, the Messages
app too. **It has no internet permission,** so it cannot send your call log,
contacts, messages or notes over the network. There are no ads, subscriptions, analytics
or crash reports. The code is open under the [Apache License 2.0](LICENSE).

<table>
  <tr>
    <td align="center" valign="top" width="25%"><img src="docs/readme/en/1_journal.webp" alt="Call log"><br><sub>Call log</sub></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/en/2_dialpad.webp" alt="Keypad and search"><br><sub>Keypad and search</sub></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/en/3_contact.webp" alt="Contact card"><br><sub>Contact card</sub></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/en/4_call.webp" alt="Incoming call"><br><sub>Incoming call</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top" width="25%"><img src="docs/readme/en/5_talk.webp" alt="Calls and SMS together"><br><sub>Calls and SMS together</sub></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/en/6_group.webp" alt="SMS group"><br><sub>SMS group</sub></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/en/7_rules.webp" alt="Number rules"><br><sub>Number rules</sub></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/en/8_dark.webp" alt="Dark theme"><br><sub>Dark theme</sub></td>
  </tr>
</table>

<sub>The people, numbers and messages in the screenshots are fictional.</sub>

## Download

| Source | Good to know |
|---|---|
| [Google Play](https://play.google.com/store/apps/details?id=com.ogneliss.dialer) | updates itself; 44 machine-translated languages on top of English, Russian, German and French |
| [RuStore](https://www.rustore.ru/catalog/app/com.ogneliss.dialer) | Russian app store |
| [GitHub Releases](https://github.com/oedante/OgnelissDialer/releases) | APK for manual installation, with a checksum |

Requires Android 8.0 or later. Update the app from the source you installed it
from: the Google Play and GitHub versions are signed with different keys, so
one will not install over the other. Before switching, save your notes and
lists: Settings → Data → Export notes and lists.

## Features

**Dialing and search**
- T9 in Cyrillic and Latin at once; first and last name in any order.
- Speed dial on keys 2–9, pause and wait for voice menus.

**Call log**
- Days as separate cards, pinned people on top, a green call button in every row.
- Carrier and region of unknown numbers from the official numbering plan,
  offline (Russian numbers for now).
- Swipes with actions of your choice and filters; pinch the list to see only
  the missed calls you have not returned.
- Optional messenger-style log: a person's calls and SMS in one thread.

**SMS**
- Use it as the default SMS app or just text from the dialer: SMS and MMS,
  scheduled sending, one-tap copying of codes.
- Groups: messages from several people in one thread, and you choose who gets the reply.

**Contacts**
- Built-in editor with photos, import from `.vcf` files, a marked primary number.
- Messengers of a contact right on the card, for each of their numbers.
- Notes and call-back reminders for any number, even one not in your contacts.

**Spam protection**
- Block and allow lists, masks such as `8800*`, rules for one SIM or for certain
  hours, and calls from your own region only (Russia).
- Quiet hours for unknown numbers: silent at night, but a second call within
  15 minutes rings.
- Emergency numbers are never blocked.

**Call screen**
- A living background in your wallpaper colours or a full-screen photo; answer
  with a tap or a swipe.
- Reply with a message, take a note during the call, pick a headset.
- Auto redial when the line is busy, company names sent by the carrier, a fraud
  reminder in long calls with unknown numbers.
- Fake call: the phone “rings” so you can step away from an awkward conversation.

**Two SIM cards and appearance**
- Your own names and colours for the cards; long-press a call or SMS button to pick one.
- Light, dark and black themes, system colours, your own font, text up to 200%.
- Landscape, foldables and tablets: the list next to the card or the conversation.

To find out how to turn something on, open Menu → Questions and answers in the
app or the [FAQ on the website](https://ogneliss.ru/dialer/faq).

## Privacy you can verify

“Your data stays on the device” rests on one fact: the app does not have the
`android.permission.INTERNET` permission. CI checks this on every build
([`android.yml`](.github/workflows/android.yml)): if a dependency ever brings
the permission into the merged manifest, the build fails. Numbers and names in
the diagnostic log are masked, and a unit test covers that. SMS and MMS are sent
by the phone itself through your carrier.

## Building

You need a recent Android Studio and JDK 17 (bundled with Studio). The Gradle
wrapper is in the repository.

```bash
./gradlew assembleDebug          # debug build
./gradlew testDebugUnitTest      # unit tests
./gradlew lintDebug              # Android Lint
python3 scripts/prebuild_check.py   # quick checks before compiling
python3 scripts/audit.py            # strings, resources, dead code
```

Test on a **real phone** if you can: an emulator does not fully cover the
default phone app role and telephony.

Signing keys are never committed; see
[`keystore.properties.example`](keystore.properties.example) for the template.
The documents in `docs/` and the code comments are in Russian.

## Contributing

Bugs and ideas are welcome in
[Issues](https://github.com/oedante/OgnelissDialer/issues), in English or Russian,
or at oedante@gmail.com. Before a pull request, run `scripts/prebuild_check.py`,
`scripts/audit.py` and the unit tests. There are no interface strings in the code,
only resources (`app/src/main/res/values*/strings.xml`).

## License

The code is released under the [Apache License 2.0](LICENSE): you may use, change
and distribute it, including commercially. If you distribute it or a version based
on it, include the license text, keep the copyright notices and the [NOTICE](NOTICE)
text (“Uses the open source project Ogneliss Dialer by Oleg Ermishin”), and mark
the files you changed.

The name “Ogneliss” and the app icon are not covered by the license: please give
modified versions your own name and icon ([TRADEMARKS.md](TRADEMARKS.md)).

Third-party libraries come under their own terms: [legal/LICENSE.md](legal/LICENSE.md).
