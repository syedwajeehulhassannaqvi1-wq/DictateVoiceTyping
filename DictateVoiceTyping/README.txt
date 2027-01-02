v10.20 (versionCode 103): Gesture controls is its own page. Not built or tested on a phone.
  - The button no longer expands in place. The page is left with its Back button or the phone's Back button.

v10.19 (versionCode 102): check box "Busy Gemini model: try the next model". Not built or tested on a phone.
  - Off by default. In the keyboard's AI page and in the app's Settings under Google Gemini.
  - On: on 404, 429 or a server error (500 and above) the next Gemini model is asked at once, with the same key;
    after the last model, the next key. Off: one model per key for each dictation, as before.

v10.18 (versionCode 101): two finger swipe left, and the Punjabi Pakistan name. Not built or tested on a phone.
  - Two fingers left now turns AI emoji on or off (it no longer opens the emoji panel; the Emoji button does that).
    Turning it on also turns AI on. The saved gesture check box is kept.
  - The keyboard Punjabi Shahmukhi is now named Punjabi Pakistan.

v10.17 (versionCode 100): spoken names in the long press lists. Not built or tested on a phone.
  - Russian, Ukrainian, Bengali, Persian, Marathi and Punjabi Gurmukhi: punctuation in the lists now has a spoken
    name (before, only Sindhi and Shahmukhi had it).
  - The straight quote ' is announced as single quote, so it differs from the apostrophe on the Ukrainian keyboard.

v10.16 (versionCode 99): the service is declared as an accessibility tool (for blind and low vision users).
  - Play Store text and declaration answers are in PLAY_STORE.txt. Not built or tested on a phone.

v10.15 (versionCode 98): Swipe up moves the screen reader focus to the edit box; the keyboard stays open.
  - New optional accessibility service "Dictate: edit box focus", with an in-app disclosure and consent screen.
  - Google Play also needs the accessibility declaration in Play Console. Not built or tested on a phone.

v10.14 (versionCode 97): Swipe up now closes the keyboard (not while recording). Text and cursor are not changed.
  - Where the screen reader focus lands is decided by the phone and the reader. Not built or tested on a phone.

v10.13 (versionCode 96): the Send button helper (accessibility service) is removed.
  - Removed with it: swipe right on a key going to the Send button.
  - Swipe up keeps the cursor in the edit box; it cannot move the screen reader focus there. Not built or tested on a phone.

v10.12 (versionCode 95): swipe gestures inside the keyboard (Settings > Gesture controls, all off by default).
  Two fingers right: Translation. Two fingers left: Emoji. Swipe up: cursor to the edit box. Swipe down: nothing.
  - Screen reader focus moves to the edit box only with the optional Send button helper on.
  - A gesture the screen reader takes for itself never reaches the keyboard. Not built or tested on a phone.

v10.11 (versionCode 94): lift to type with TalkBack and Jieshuo. Compiled with javac only; not tested on a phone.
  - Character keys are marked as typing keys (Android 10+) when double touch is unchecked.
  - A screen reader's own lift and the keyboard's lift cannot both type the same letter.

v10.10 (versionCode 93): single touch typing. Compiled with javac only; not tested on a phone.
  - Sliding from a key to Backspace, symbols, language, a top button or a gap and lifting types nothing.

v10.9 (versionCode 92): new settings layout. Compiled with javac only; APK not built, not tested on a phone.
  - App Settings: pages for AI typing, Typing without AI, Voice Typing, Keyboard, Backup, Logs.
  - Cards and new look on the app, Settings and Voice Typing screens; headings in the keyboard settings panel.
  - Fixed a compile error of v10.8 in SettingsActivity (the name b was used twice).

v10.8 (versionCode 91): dictated text is not thrown away. Not built or tested on a phone.
  - Dictate waits while the last recording is still being typed.
  - If the keyboard or screen closes, the text is saved in the keyboard Clipboard (kept one hour). Lost if the AI request fails or the app is killed.

v10.7 (versionCode 90): AI typing has no recording time limit (was 120 seconds). Not built or tested on a phone.
  - A long recording goes to the AI in parts of about 2 minutes while recording; the text is typed once, after it ends.
  - The screen stays on while recording.

v10.6 (versionCode 89): AI typing, stop after silence. Not built or tested on a phone.
  - Remove noise off: a steady background noise no longer keeps the recording open.
  - Remove noise on: the silence time starts when the voice stops, without the extra half second.
  - Before the first words there are at least 5 seconds to start speaking.

v10.5 (versionCode 88): Noise removal level, Soft (as before) or Hard (phone near the mouth). AI typing only.
  - Hard uses SpeechGate.NEAR_RMS = 700, an estimate. Not built or tested on a phone.

v10.4 (versionCode 87): screen reader names on the Sindhi and Punjabi Shahmukhi keyboards. Not built or tested on a phone.
  - Shahmukhi yeh and kaf keys are no longer announced as Persian yeh / Persian kaf.
  - Digits are announced as Sindhi digit / Urdu digit, not Persian digit.
  - Punctuation in the long press lists of these two keyboards now has a spoken name.

v10.3 (versionCode 86): Sindhi and Punjabi Shahmukhi keyboards (off until switched on). Not tested on a phone.
  - Sindhi was also added to the language lists (voice, AI, translation). Whether the phone's own speech
    recognition (without AI) understands Sindhi or Punjabi depends on the phone.

v10.2 (versionCode 85): six new keyboards. Not tested on a phone.
  - Russian, Ukrainian, Bengali, Persian, Marathi, Punjabi Gurmukhi. All are OFF until switched on in
    Settings > General settings > My keyboards. The older keyboards are not changed.
  - Long press: one alternative is typed at once, several open a list. No digits under any letter key.
  - Digits of Bengali, Persian, Marathi and Gurmukhi are the first row of the symbols page of that keyboard.
  - Files: NewKeyboards.java (new); DictateIME, Keyboards, VoiceEngine, Cfg (small additions).

v10.0 (versionCode 83): fixes for voice typing without AI. Not tested on a phone.
  - Without AI the open keyboard decides the language: Urdu + English, Hindi + English, English (USA), Arabic.
  - English speech code is en-US by default (AI typing keeps its own). "police stop" no longer types a full stop.
  - English full stop without AI is "." (was the Hindi one). No double full stop after . ? ! given by the speech engine.
  - Full stop setting off: a space follows the text, so two dictations do not join.
  - Dictionary keeps commas and question marks, line breaks, and does not join words across them.
  - Arabic, Persian and other languages: correction dictionaries and letter changes are not applied (emoji file only).
  - Translation: nothing is typed after the keyboard is closed; full stop added; voice commands work.
  - Words already heard are kept if the engine ends without a final result; busy engine is tried again.
  - Typing box: the chosen language is the language that is listened for.

v9.9 (versionCode 82): all damaged emoji lines filled in; faster dictionary loading. The 200/50 limits are only for changes made in the app, not for the asset files.

v9.8 (versionCode 81): limits of 200 added and 50 deleted words; more emoji lines restored; cut off lines fixed; faster loading.

v9.7 (versionCode 80): dictionary words are released from RAM 10 seconds after the last use and read again when needed.

v9.6 (versionCode 79): deleting or editing a word you added now removes or rewrites it in app storage itself.

v9.5 (versionCode 78): DICTIONARIES ARE INSIDE THE APK
  - The five dictionaries are in app/src/main/assets/dictionaries and are always used. No dictionary file is
    read from, or created in, Documents. Notes about dictionary files in older sections below no longer apply.
  - Add / edit / delete word still works: only the changes are kept in private app storage (they are in the settings backup).
  - Import buttons, file and folder choosers for dictionaries, and the storage permissions WRITE_EXTERNAL_STORAGE and
    MANAGE_EXTERNAL_STORAGE were removed. Backup and logs still use Documents where Android allows it.
  - Emoji_Dictionary.txt had a damaged text encoding and was repaired; the original is in tools/original_dictionaries.

v9.4 Privacy disclosure is English only; it is shown again on every Dictate press until the person agrees. versionCode 77.

v9.3 A privacy disclosure with "I agree" is shown before the microphone permission; new Privacy button. Voice typing code unchanged. versionCode 76.

v9.2 Grammar and mixed language check boxes now have a real effect. versionCode 75.
  - Fix spelling, grammar: checked (the default now) proofreads fully; unchecked types your grammar and words as said.
  - Mixed language and the other language count with the keyboard rule too; more other languages to choose from.
  - Not tested with real speech or on a phone.

v9.1 AI settings as a page of its own (keyboard and app Settings), left with Back. versionCode 74.
  - Keyboard: every AI check box and combo box is on the AI page, also those that were only in the app before.
  - Translation, I speak and Type in moved from the first page of the keyboard settings to the AI page.
  - App Settings: AI emoji and AI symbols added to the AI page. Not tested on a phone.

v9.0 AI typing improvements (no new request, button or setting). versionCode 73.
  - Mixed typing: stricter word by word rule; more English words are put back into English letters (Urdu and Hindi).
  - Translation, grammar, sentence flow, emoji and symbol instructions improved.
  - Keyboards added later: spoken language follows the keyboard, own prompt names the right language, script is checked.
  - Gradle wrapper 8.11.1 added so that the build does not depend on the Gradle of the build service.
  - Not tested with real speech or on a phone.

v7.6 AI typing and Translation rules (AI mode). versionCode 59.
  - Hindi and Arabic keyboards have their own strict rule, like Urdu and English: own script + English letters, also in mixed sentences.
  - Translation on: the chosen language is mandatory on every AI, also with "My own AI prompt". A wrong script is not typed.
  - Groq (Whisper) translates only into English (whisper-large-v3, one request). For other languages it is not asked.
  - Translation switched off: the dictated language follows the keyboard again.

v7.5 Strict AI typing rules (AI mode only):
  - One dictation = one request on each API asked. The extra script-repair, emoji/symbol and Groq rewrite requests are removed.
  - Urdu keyboard: Urdu in Urdu script, English in English letters. English keyboard: Urdu in Roman Urdu, English in English.
    (Translation on, or another language under "I speak", works as before.)
  - When one API cannot answer, the next is used: Gemini keys, OpenRouter, Groq. A model that failed is left out for a while.
  - Groq (Whisper) only writes down words; with writing rules it is used last. versionCode 58 / versionName 7.5.

v7.4 One character under a key, typed directly by long press (the lists of v7.3 are removed). No digits under the Urdu top row.

v7.3 Long press can offer several characters (Urdu, Hindi, Arabic). Added Hindi visarga and gya. Not tested on a phone.

v7.2 Smaller drawn gap between the character keys of the letter layouts (all languages). Nothing else is changed.

v7.1 The extra "repair" request of v7.0 is removed: mixed typing adds no API request of its own.

v7.0 AI mixed language typing (AI mode only; dictionaries and non-AI typing not changed)
  - New MixedText.java: a strict per word language rule inside the normal AI request.
  - Settings > AI: "Mixed language recognition" check box (on) and "The other language I mix in" combo box.
  - Not used with Translation, Roman Urdu output or your own prompt. Not tested on a phone with real speech.

v6.9 (Clipboard and Favorites polish)
  - Favorites: new "New" button in the favorites row: write or paste a text and Save adds it as a favorite (FavEditActivity with id -1).
  - Clipboard and Favorites rows: the reader's place inside a row name is forgotten when the focus arrives / leaves, so Jieshuo
    character by character does not skip rows (same fix as the keys, PanelA11y.java).

v6.8 CLIPBOARD FAVORITES (new). Nothing of the existing clipboard is changed (same buttons, same one hour for the history, same encryption).
  - New "Favorites" button in the top row of the Clipboard panel. It opens the favorites list inside the same panel; "Clipboard" goes back.
  - Add: long press a clipboard item > Add to favorites (also in the screen reader actions menu), or Select items > Add to favorites.
    The same text is not added twice.
  - Permanent: favorites never expire and are deleted only when the person deletes them. They are kept in ONE plain TXT file in the app's
    private folder: files/favorites.txt (FavStore.java). No outside folder, no permission. Written at every change through a temporary
    file that is then renamed. Format: id TAB time TAB sensitive TAB text, with \n \r \t \\ escaped so a many-line favorite is one line.
    The file is NOT encrypted (as asked); a sensitive item is only hidden on the screen.
  - Search: Search button > FavSearchActivity; the list then shows only favorites that contain every word. Clear search shows all.
  - Edit: favorite options > Edit > FavEditActivity (full edit box, Select all / Cut / Copy / Paste, Save, Cancel). Save writes the TXT file.
  - Delete: asks first (Yes, delete it / No, keep it).
  - Paste: tap a favorite = its whole text goes into the open text box. Long press = Paste, Edit, Copy, Delete, Show / Hide text, Mark as sensitive.
  - Accessibility: every button has an English name; each favorite is ONE node ("Favorite 2 of 5 ..."), swipe moves item to item, actions
    menu has Edit, Copy, Delete ... (Jieshuo, TalkBack).
  - New files: FavStore.java, FavEditActivity.java, FavSearchActivity.java. Changed: ClipPanel.java, DictateIME.java (two host methods),
    AndroidManifest.xml (two activities). versionName 6.8.

v6.7 SETTINGS LAYOUT (no feature changed)
  - Keyboard settings panel: AI, AI emoji, AI symbols, Remove noise and My own AI prompt are inside one folded "AI" button.
  - App Settings: everything about the AI (AI on/off, AI to type with, keys and models, voice sent to the AI, translation and writing
    style, own prompt, usage and credits) is inside one folded "AI" button; everything that works without AI (keyboards, silence time,
    symbols, full stop, sound and vibration, backup, dictionary and emoji files, language codes) is inside "General settings (without AI)".
    Folded controls are still saved by the Save button as before.

v6.6 FIXES (nothing else changed)
  - Space: resting a finger on Space (screen reader exploring) no longer opens the keyboards / languages list. The list opens only by a real
    long press (hold the finger, or double tap and hold with a screen reader, or the actions menu).
  - AI emoji and AI beautify with symbols: the rules are now mandatory (every sentence gets an emoji / a symbol), and if the AI answer has none
    the text is sent back once or twice to add them (AiClient.ensureExtras). Ticking one of the two boxes also turns AI on, because they work only with AI.
  - Character by character reading (Jieshuo): after reading or selecting text in the edit box by word or line, the keys are no longer skipped.
    The reader's place inside a key name is now reset when the focus reaches / leaves a key and when the selection of the text field changes.

v6.1: CLIPBOARD HISTORY and RECENT SCREENSHOTS (new). Nothing else of the keyboard is changed.
  - Two new buttons in the top bar, right after Stickers (order: Emoji, Stickers, Clipboard, Screenshots, Dictate, Stop Recording, Settings).
    The weights of the bar were made a little smaller to give them room. Dictate, Stop Recording, Settings, Emoji and Stickers work as before.
    Opening one panel (Emoji, Stickers, Clipboard, Screenshots) closes the others; the ABC button of a panel or the same toolbar button goes
    back to the keys and the screen reader focus returns to that toolbar button.

  CLIPBOARD
  - Saves what the person copies with their own Copy action (text, code, links, e-mail, user names, passwords, one time codes ...), each item
    separately, newest first. Each item lives exactly ONE HOUR from ITS OWN copy time, then it is deleted by itself (see "Expiry").
  - Android only lets the keyboard that is IN USE read the clipboard in the background. So items are saved while Dictate Voice Typing is the
    active keyboard. Copies made while another keyboard is active are not seen (this is an Android rule, not a choice of the app).
  - The same text copied again while it is still in the history is not added twice and keeps its ORIGINAL time. The Copy of the panel itself
    puts a clip with its own label on the clipboard; that clip is never saved again. Editing never changes the time either.
  - Tap an item = it is pasted into the open text box exactly as saved (same characters, same line breaks, no format). The panel stays open.
  - Long press an item (or the actions menu of the screen reader) = options: Paste, Edit, Copy, Delete, Select, Show text / Hide text,
    Mark as sensitive / Remove sensitive mark.
  - Top row: ABC (close), Select, Clear all (asks first), Pause / Resume (stops saving new copies). Select mode: Done, Select all / Select
    none, Delete selected. A deleted item leaves the list at once.
  - Edit opens ClipEditActivity: a full edit box with Select all, Cut, Copy, Paste, Save and Cancel (Back asks before discarding changes). Save
    writes the text back to the SAME item (same copy time, same end time). The text is saved exactly as written (no trimming).
  - Sensitive items: an item is shown as dots (and the screen reader says "Sensitive text, hidden") when the source app marked the copy as
    sensitive (Android 13+), when it is a 4 to 8 digit code, when it looks like a password (one word, 8 to 64 characters, at least three kinds
    of characters), or when the person marks it. Tap still pastes it, Edit and Copy still work; "Show text" shows it until the panel is closed.
    A password cannot always be recognised by the phone, so "Mark as sensitive" is there. When a sensitive item is copied again from the
    panel, the clip is marked sensitive for Android 13+ (no preview of the text). The edit box of a sensitive item blocks screenshots.
  - Encryption: the whole history is ONE file in the app's private folder (files/clip_history.enc), encrypted with AES-256-GCM. The key is made
    by the Android Keystore and never leaves it. It works by itself: no password, no extra step. If a phone cannot encrypt (broken Keystore),
    nothing is written to the disk: the items stay in memory only, and the panel says so.
  - Local only: no server, no cloud, no network use, not part of the settings backup file (its switch is in its own preferences "clip_state").

  EXPIRY (clipboard and temporary pictures)
  - Every read and write removes what has ended; a timer in the open panel does it too; and ClipExpiryReceiver (an ordinary inexact alarm,
    not exported, no special permission) removes ended items and temporary picture files even when the keyboard is not on the screen.
    If the phone was off at the time, they are removed at the next start of the keyboard (and are never shown before that).

  RECENT SCREENSHOTS
  - The panel lists the screenshots that appeared in the last hour (MediaStore query: file name or folder contains "screenshot", "screen shot",
    "screencap"), newest first, with small thumbnails (only in memory; dropped when the panel closes). Each is available for one hour from
    the time it appeared.
  - Permission: the normal Android question for pictures (READ_MEDIA_IMAGES on Android 13+, READ_EXTERNAL_STORAGE before) only when the person
    taps "Allow access". Without it, "Choose photo" opens the Android photo picker (Android 13+ ACTION_PICK_IMAGES, which needs no permission;
    older phones: the system picture chooser). A picked picture is copied for one hour and then shows in the same panel. No screen recording,
    no watching in the background, no screenshot detection service.
  - Sending: a tap makes ONE temporary copy in cache/shots and sends it with InputConnection.commitContent (Android 7.1 / API 25 and newer),
    through ShotProvider (not exported, read only, one picture at a time through the permission that the keyboard grants). If the open app does
    not take pictures from a keyboard, the Android Share sheet opens instead (also available by hand: long press, or the action "Share with
    another app"). Nothing is uploaded or backed up.
  - The temporary copies are deleted when their hour is over. The original screenshots in the Gallery are NEVER touched or deleted.

  ACCESSIBILITY (Jieshuo and TalkBack)
  - Every clipboard item and every picture is ONE node with a spoken name; swipe right / left goes to the next / previous one; double tap pastes /
    sends; long press and the actions menu offer Edit, Copy, Delete, Select, Show / Hide text, Mark as sensitive, Share. In select mode an item
    is a check box that says "selected" or "not selected". Movement by character and word over the name works. Every action is announced
    (Pasted, Copied, Deleted, 3 items deleted, Picture sent ...). The Edit screen has labelled Select all, Cut, Copy, Paste, Save, Cancel.
  - New files: ClipStore.java, ClipPanel.java, ClipEditActivity.java, ClipExpiryReceiver.java, ShotStore.java, ShotPanel.java, ShotProvider.java,
    ShotPickActivity.java, PanelA11y.java. DictateIME.java got: the two toolbar buttons, the two panels, the clipboard listener
    (startClipboardHistory / saveCopiedText) and small open/close hooks. AndroidManifest.xml got: READ_MEDIA_IMAGES, ClipEditActivity,
    ShotPickActivity, ClipExpiryReceiver, ShotProvider (authority com.wajeeh.dictate.shots). Package name, signing key and every other
    feature are unchanged. versionCode 43 / versionName 6.1.

  GOOGLE PLAY (to be answered in the Play Console, nothing here replaces reading the current policies)
  - Data Safety: clipboard text and the pictures are processed only on the phone; collected: none; shared: none (the existing voice typing /
    AI / translation features keep their own answers). Say in the privacy policy that the clipboard history is kept encrypted for one hour
    on the phone, and that the keyboard reads the clipboard only to build this history.
  - Photo and video permissions policy: READ_MEDIA_IMAGES must be a core function and asked only when needed; the "Allow access" button and
    the permission-free photo picker are built for that. MANAGE_EXTERNAL_STORAGE was already in the manifest before v6.1 (not added here);
    it is a restricted permission that Play reviews separately.
  - targetSdk is still 34 and compileSdk 34 (not changed, so that nothing else changes). Google Play asks for a newer target for updates;
    raising it can change the behaviour of other features, so do it as its own step and test again.

v6.0: STICKERS (new). Nothing else of the keyboard is changed.
  - A new Stickers button in the top bar, right NEXT TO the Emoji button (order: Emoji, Stickers, Dictate, Stop Recording, Settings).
    Dictate, Stop Recording, Settings and Emoji stay as they were.
  - Double tap (or tap) on Stickers opens the sticker panel in place of the letter keys; the same button, or the ABC button of the panel
    ("Close stickers"), goes back to the keys and the screen reader focus returns to the Stickers button. Opening Emoji closes Stickers and
    the other way round; Settings can still be opened over both.
  - Panel: top row ABC (close), Search stickers, Clear search (only with a search), Backspace. Under it the category tabs: Recent, Happy, Sad,
    Love, Angry, Laughing, Congratulations, Greetings (Salaam, Assalamu Alaikum, Hello, Good Morning ...), Animals, Funny, Everyday.
    Under the tabs the stickers, row after row. Recent shows the stickers you used followed by the popular ones, so it is full from the start.
    124 stickers in all.
  - Screen reader (Jieshuo / TalkBack): every sticker is ONE node with its English name ("Happy Face sticker"); the tabs say "Happy stickers,
    tab 2 of 11, selected". Swipe right = next sticker, swipe left = previous sticker, row after row, over the tabs and buttons of the panel;
    the list scrolls to follow the focus. Movement by character / word over the name works as for the emoji. Double tap = "Insert sticker".
    The custom action "Insert as emoji text" (or a long press) writes the emoji of the sticker as text instead.
  - Sending: the sticker goes to the open text box or chat as a picture (InputConnection.commitContent, PNG, through StickerProvider). The
    panel and the keyboard STAY OPEN, so more stickers can be chosen. If the open app does not take pictures from a keyboard, the emoji of
    the sticker is written as text and the user is told so ("This app does not take sticker pictures ... emoji written instead").
    The picture needs Android 7.1 (API 25) or newer; on Android 7.0 the emoji text is written.
  - Search: double tap Search stickers; the letter keyboard opens under the results and the keys write into the search words. Backspace edits
    the search words, Enter (called Search) shows all the results, Clear search goes back to the categories. Dictate during a search closes
    the keys. English names and English search words only.
  - Own TXT file: assets/sticker_data.txt holds the stickers, their categories, their English names and English search words
    (line:  id | Name | search words | fallback emoji | popular).  A line "## Category" starts a category. English only, no Urdu or Hindi.
  - Offline: the pictures (assets/stickers/<id>.png), the names and the search are inside the APK. No internet and no server.
  - Original: all 124 pictures are drawn by tools/build_stickers.py (simple round characters, faces, animals, props). No code, design,
    sticker pack or picture of Gboard or any other keyboard or app is used. To change or add stickers: edit the list in
    tools/build_stickers.py and run   python3 tools/build_stickers.py   (needs Pillow); it rewrites assets/stickers and sticker_data.txt.
  - New files: StickerPanel.java (panel), StickerData.java (list, search, recent), StickerProvider.java (hands the picture to the chat;
    registered in AndroidManifest.xml, not exported), assets/sticker_data.txt, assets/stickers/*.png, tools/build_stickers.py.
    DictateIME.java got: the toolbar button, the panel in the layout, and small hooks (typeKey, deleteOne, pressEnter and the Enter label ask
    the sticker panel too, only while the sticker search is being typed). EmojiPanel, EmojiData and everything else are unchanged.

v5.9: EMOJI PANEL: English names only, own TXT file. Nothing else of the keyboard is changed.
  - The emoji list, their categories and their English names are now in ONE own file of the app: assets/emoji_data.txt.
    Line format:  <emoji> - <English name> | <English keywords>   (example:  <grinning face emoji> - Grinning Face | happy, laugh, smile). A line "## Category" starts a
    category (the tabs of the panel); lines that start with "# " are comments. The file holds all 1,923 emoji.
  - The emoji panel, the emoji search and the names that the screen reader speaks ALL read from this file (EmojiData.java).
    Nothing depends on another app, on the typing of another keyboard, or on the emoji font of the phone.
  - Urdu and Hindi names are gone: the panel names, the category names and the spoken names are English only, whatever the phone
    language is. The search works only with English words: the words of the name and the English keywords of each emoji in
    emoji_data.txt (heart, smile, happy, laugh, pakistan ...). The screen reader speaks only the name. Urdu, Arabic and Hindi
    search words are no longer used. The file is part of the app (packaged inside the APK); it is not made on the phone.
  - The check "leave out the emoji that the phone's emoji font can not draw" is REMOVED. Every emoji of emoji_data.txt is shown and
    named. (On a very old phone an emoji that is too new for its font can show as an empty box; its name is still read.)
  - Skin tones (long press / "Skin tone" action) are kept: the variants are in assets/emoji_skin_tones.txt, their spoken name is
    "<name>: <tone>" in English.
  - Screen reader: each emoji is one node that speaks its English name; swipe right / left moves one emoji at a time (unchanged).
  - assets/emoji_data.tsv is replaced by emoji_data.txt + emoji_skin_tones.txt. tools/build_emoji_data.py now makes these two files
    (English only). The voice-typing emoji dictionary (Emoji_Dictionary.txt, "smile emoji=...") is a different feature and is unchanged.

v5.8: EMOJI PANEL (new). Nothing else of the keyboard is changed.
  - A new Emoji button in the top bar, to the LEFT of Dictate. Dictate, Stop Recording and Settings stay where they were.
  - Double tap (or tap) on it opens the emoji panel in place of the letter keys; the same button (or the ABC button of the panel)
    goes back to the keys. Settings can still be opened over it.
  - Panel top row: ABC, Search emoji, Clear search (only with a search), Backspace. Under it the category tabs: Recent, Smileys and
    emotion, People and body, Animals and nature, Food and drink, Travel and places, Activities, Objects, Symbols, Flags. Under
    the tabs the emoji, row after row. Recent shows the emoji you used (newest first) followed by about 80 common emoji, so it is
    full from the very first start (the common list is the file assets/emoji_common.txt, our own choice).
  - A double tap (a tap without a screen reader) on an emoji writes it at once into the text box that is open (commitText): no
    copy, no paste. Long press (with a screen reader: double tap and hold, or the "Skin tone" action) on an emoji that has skin
    tones opens the list of tones. Used emoji are remembered for the Recent tab (file emoji_panel in the app's private storage).
  - Search: double tap Search emoji; the letter keyboard (the current typing language) opens under the results and the keys write
    into the search words, not into the text box. (Since v5.9 the search uses the English names of assets/emoji_data.txt only, so "heart" finds the hearts.) Backspace edits the search words, Enter (now called Search) closes the keys and shows
    all the results, Clear search goes back to the categories. Dictate during a search closes the keys; the dictated text goes to
    the text box as always.
  - Screen reader: every emoji is one node with its English name (from emoji_data.txt; skin tones say their tone). Swipe right / swipe left inside the panel moves to the next / the previous
    emoji, row after row, left to right, over the panel's own buttons and tabs, and the list scrolls to follow the focus. This
    is only the ordinary order of the panel's own views; no key of the letter keyboard, ABC, numbers, space or Enter is touched,
    and the optional Send button jump is not used by the emoji.
  - (v5.9: the "emoji font can not draw" filter was removed, see above.)
  - New files: EmojiPanel.java (panel), EmojiData.java (list, search, recent), assets/emoji_data.txt (Unicode emoji and English CLDR names,
    made by tools/build_emoji_data.py), assets/emoji_common.txt, assets/emoji_data_LICENSE.txt (Unicode License v3 and MIT notices).
    DictateIME.java got: the toolbar button, the panel in the layout, and four small hooks (typeKey, deleteOne, pressEnter and the
    Enter label ask the panel first, only while the emoji search is being typed).
  - Copyright: no code, design, picture or data of Gboard or of any other keyboard or app is used. The panel, its look, the search
    and the lists are written for this app. The emoji pictures are drawn by the phone's own emoji font. Only open Unicode emoji data
    (emojibase-data, MIT; Unicode CLDR annotations, Unicode License v3) is used, with its notices in assets/emoji_data_LICENSE.txt.

v5.7: Swipe right on a character key goes to the Send button of the open chat or group (the app's own button). A keyboard cannot
  name a button of another app, so this uses a small OPTIONAL accessibility service, SendFocusService (own code, off until it is
  turned on in Android Settings > Accessibility, "Dictate Voice Typing: Send button finder"). It only finds the Send button under
  the keyboard and puts the screen reader focus on it; it reads no text and clicks nothing. With it on, and only when the open app
  has a Send button, a swipe right from a character key lands on Send (double touch check box checked or not). Without it, or without
  a Send button, nothing changes. It is NOT done in Jieshuo's Character by Character mode (movement by character is detected and the
  jump stays off). The v5.6 Enter-key jump is replaced by this.

v5.6: (1) replaced by v5.7 above.
  (2) Long press on Space (finger held for the long press time, double tap and hold, or the long click action of the screen
  reader) opens one list: the languages of this keyboard, the other keyboards that are turned on in Android (Gboard, Samsung
  Keyboard ...) and "Turn on more keyboards". Choosing one switches to it. Nothing else is changed.

v5.5: The Enter key follows the field, like the standard keyboards. It shows and speaks New line (field with several lines, or an
  app that asks for no action), Next, Previous, Search, Go (also in a web address field), Send or Done, and does that action. It is
  renewed every time a field opens or the app changes the field. The name is a real text of the key's node, so TalkBack and Jieshuo
  (all browsing modes) read it. Nothing else is changed.

v5.4: Jieshuo "Character by Character" browsing mode: the keys were drawn but not found or not spoken. Cause: a reader in that mode
  asks a node for its text and then moves over it character by character. The keys' nodes were not complete for that (the drawn text
  of a key is only a mark such as a dotted circle, the real name was only in the description, and the movement by character and word
  was not offered by every key). Fix, in DictateIME.java only (KeyA11y): every key, button and check box now gives one complete
  node: the spoken name as text and as description, click / long click / screen reader focus actions, and movement by character and
  by word over the name (answered with the standard traversal event). TalkBack and the other Jieshuo modes read the same names as
  before. Layout, design, typing and every other feature are unchanged.

Dictate Voice Typing v4.8 - Android project
(the Lua plugin "Talk & Type Pro" as a real app: 3 modes, same dictionary files, same logic)

v4.8: Single touch typing with a screen reader, checked and repaired. Found: when the finger moved from a key onto the gap
  between keys (or onto a button that needs a double tap, or out of the keyboard) the key it had left was typed in the middle of
  the slide. Now a key is typed only when the finger is LIFTED inside it (the screen reader reports a lift as an exit inside the key
  and a move-away as an exit outside it). The keys also fill their cells completely (the gap is only drawn), so there is no spot
  between two keys. AI unchecked: the phone's own recognition path was read through and is unchanged; no AI is called.

v4.7:
  1. Finger slide on the keys: put a finger on a key and slide over other keys: nothing is typed on the way. Only the key under the
     finger when it is lifted is typed (A to Z slid over: only Z). A finger lifted outside the keys types nothing. Keeping the finger
     on a key for the long press time types the character under that key (sliding to another key starts the time again for that
     key). Works with several fingers. With a screen reader and single touch typing the same rule already holds (the lift types).
  2. AI: the combo box of the AI chosen shows only that AI's model, its Fetch online models button and its API key boxes. Other
     AIs' boxes are hidden (their keys stay saved). Fetch online models asks the provider: Gemini (models/ list of Google, with
     your key; models that can take a voice), Groq (speech to text models), OpenRouter (every model that takes audio and gives
     text, free ones first). The list is kept on the phone and is renewed by itself when it is older than 12 hours and the key is
     there. The chosen model is saved at once and stays after the app is closed; so do the chosen AI and the keys.

v4.6:
  1. Single touch typing (the double touch check box unchecked) now works only for the normal keys: characters, space, backspace,
     enter, shift. Dictate, Stop, Settings, the language (next keyboard) key, 123 / ABC, More symbols and everything inside the
     Settings panel always need a double tap.
  2. Dictate and Stop never type anything. Probable cause of the typed words "Dictate" / "Stop": the screen reader read the button
     aloud while the microphone was open and the phone wrote down what it heard. Now: the words on the Dictate button never change
     (only its colour), nothing is announced while the microphone is open, with a screen reader the microphone opens 0.45 s later,
     Stop stops the microphone at once but the buttons stay 0.7 s so that the reader's focus does not jump, and a text made only
     of the words Dictate, Stop, Recording, Listening, Settings (also in Urdu and Hindi) is thrown away; "stop recording" at the end
     of a text is cut off (UiEcho.java).
  3. Add keyboard button (keyboard Settings panel and the app's Settings, top): opens Android's keyboard list. Choose keyboard
     opens the picker.
  4. The chosen typing language is never changed by opening the keyboard any more (before, opening the keyboard set the language
     from the keyboard layout). It changes only when you press the keyboard's language key or choose it. Saved at once (commit), the
     app shows the saved language when it comes back, and the Settings screen no longer saves an old language over a new one.
  5. AI usage and credits (Settings, "AI usage and credits"): for every Gemini key, the Groq key and the OpenRouter key: requests
     (answered / limit finished / errors), seconds of audio and tokens, today and since counting began, counted on this phone.
     What is left is shown where the AI company tells it: OpenRouter (live: used money, key limit and what is left, free-model
     requests), Groq (requests left today and tokens left this minute, from the last answer). Google does not tell what is left for
     Gemini, so you can write the daily limit of one key and the report counts what is left. A new key in the same place starts
     from zero. Buttons: Refresh, Reset counters.

v4.5: Two more check boxes in the keyboard Settings panel (both remembered).
  - "Type with double touch (unchecked: single touch)", checked by default. With a screen reader: checked = touch a key to hear it,
    double touch to type it (as before). Unchecked = single touch typing: touch a key to hear it, lift the finger to type it; keeping
    the finger on a key for the long press time types the character under it (the milliseconds control and the long press check box
    apply here). This works for every key and button of the keyboard. If the screen reader's own touch typing is also on, a second
    click right after a lift is ignored. Without a screen reader a touch always types on lift.
  - "Show the character under each key (small)", checked by default: draws the long press character small in the corner of the key
    (only while the long press check box is on). Unchecked: nothing small is drawn.

v4.4: Long press types ONE character. Holding a key types the single character that belongs under it, straight into the text
  field (nothing is pasted), for example alif gives alif madda in Urdu. The character is drawn small in the corner of the key.
  Urdu: alif/aa, waw/hamza waw, yeh/hamza yeh, bari ye/hamza bari ye, heh goal/teh marbuta goal; the top row (ta-ttah ... ) gives
  the digits 1-0. Arabic: alif, waw, yeh and alef maksura forms, peh, cheh, jeh, gaf, lam alif; the top row gives the digits.
  Hindi: kssa, nukta letters (khha, ghha, za, rra, rha, fa), tra, shra, vocalic ri, candra o, chandrabindu and two signs.
  Hindi also got the missing letter NYA (on the Shift page). The old strip with many characters is gone.
  The keyboard Settings panel has a new check box "Long press types the character under the key" (on by default; off: a touch
  types the character and holding does nothing more) and a Long press time control in milliseconds (100 to 1500, minus / plus
  buttons and a slider). Both are remembered. With a screen reader on, double tap types and double tap and hold (or the long
  press action) types the character under the key.

v4.3: Keyboard update.
  - English keyboard replaced by English (USA): number row (1-0, with ! @ # $ % ^ & * ( ) on Shift), QWERTY letters, comma and
    full stop. Typing and dictation are US English (en-US). Without Translation the "Type in" list has two kinds of English:
    Roman Urdu and English (USA). In the Translation list the language is just "English" and Roman Urdu is not there.
  - Character keys are no longer Buttons for the screen reader: TalkBack / Jieshuo say only the name of the character (A, B, comma...).
  - Long press (or the screen reader's long press action) on a key shows its extra characters in a strip above the keys, each one
    an accessible key, with a Close key. Urdu (alif gives alif madda, hamza forms, Arabic yeh, ...), Hindi (nukta letters, conjuncts
    like kssa tra shra gya, chandrabindu, visarga, signs), Arabic (hamza forms of alif, Persian-Arabic letters, lam-alif forms).
    The first row of a keyboard without a number row also gives the digits (and the local digits) when held. Comma, full stop and
    many symbols give punctuation and currency signs.
  - Urdu: every letter of the alphabet is on the first page (an extra top row); Shift shows hamza forms, marks and punctuation.
  - Symbols: the 123 key opens page one; the =\< key opens More symbols (and ?123 goes back); ABC returns to the letters.

v4.2: The keyboard's Settings panel holds the check boxes Translation, AI, Remove noise, My own AI prompt and Show keyboard
  (Remove noise and My own prompt are also in the app's Settings, with the prompt text box). Show keyboard unchecked: the letter
  keys are hidden and only the bar with Dictate, Stop Recording and Settings stays. Checked: the keys show as before.

(v4.1, replaced by v4.2 above) The Remove noise and My own prompt check boxes are only in the app's Settings (opened by the keyboard's Settings buttons),
  no longer in the keyboard. The keyboard's Settings panel keeps Translation, AI, the languages and the two buttons.
  Gemini model list checked against Google's model page: gemini-2.5-flash is retired (Google reroutes it), so the list is now
  gemini-3.5-flash-lite, gemini-3.6-flash, gemini-3.5-flash, gemini-3.7-flash. Groq endpoint, model names and parameters checked
  against Groq's documentation.

v4.0: Remove noise check box (Settings). Checked: only the human voice goes to the AI (the filter now also
  accepts softer voices). Unchecked: everything the microphone hears goes to the AI, the faintest and slowest speech too, made
  louder before sending (phone automatic gain on). My own prompt check box + a big text box in Settings (check box also in the
  keyboard panel): when on, that text is THE prompt of the AI (Gemini, OpenRouter, and the Groq text step after Whisper) and the
  other writing options are not used; only a short technical line is added so the answer can be typed as it is.
  Groq: every request now sends a proper User-Agent (the default Java one can be refused by Groq's firewall) and Whisper
  temperature 0.

v3.9: AI typing repaired.
  - SpeechGate (the filter that keeps only human speech before the audio goes to the AI): the noise level of the place used to
    follow the loudness of the voice, so when you started to speak right away it rose so high that no speech was ever found and
    nothing was sent ("no speech heard"). The noise level now follows only the quiet parts. Quiet voices are accepted better.
  - Gemini: a model whose limit is finished (429) or that is busy (5xx) is skipped and the next model is tried before the next
    key; a dropped connection is tried once more; a code block or quotation marks around the answer are removed.

v3.8: The keyboard language is also the dictation language (English, Urdu, Hindi, Arabic), with AI on and with AI off.
  Arabic is recognised as Arabic and typed in Arabic script. With Translation ON the language I speak stays as chosen in
  Settings / the keyboard Settings panel (any of the 12 languages), so you can speak one language and type another.
  The language I speak chosen in Settings now also decides what the phone's own recognition listens for.

v3.7: Keyboard redesigned (all code and the look are original). Four letter keyboards: English, Urdu, Hindi, Arabic (the
  language key on the bottom row goes to the next one), plus numbers and symbols, in normal phone-keyboard sizes.
  Top bar: Dictate (an on / off button, green while dictating), Stop Recording (visible only while dictating) and Settings.
  Stop Recording stops the microphone and puts the buttons back at once; the words already heard are still typed.
  The Settings button opens a panel inside the keyboard: Translation check box, AI check box, typing language, the language I
  speak, the language to type / translate into, a Settings button (the app's Settings screen) and an Open app button.
  The check boxes and languages are the same saved settings as in the app, so they stay when the keyboard is closed and opened.

v3.6: NO ACCESSIBILITY SERVICE ANY MORE. The app is now a real Android keyboard (IME). Nothing has to be turned on in
  Accessibility settings, and the accessibility permission / instructions are gone. TalkBack and Jieshuo read every key and button.
  The keyboard has a toolbar: a Translation check box, an AI check box, a Settings button (opens the app's Settings), a
  Dictate / Stop Recording button and a typing-language button (English, Urdu + English, Hindi + English). Below it there is a
  small keyboard: English, Urdu, numbers and symbols, a key to switch to another keyboard.
  The two check boxes are independent and are saved (they are the same settings as the AI and Translation check boxes in Settings):
    Translation OFF + AI OFF: normal typing by the phone's speech recognition, in one language.
    Translation ON  + AI OFF: you speak the language of the first combo box (Settings), the phone recognises it and a plain
                              translation service (no AI, no API key, needs internet) types it in the language of the second box.
    Translation OFF + AI ON : typing by the chosen AI (Gemini, Groq or OpenRouter), as before.
    Translation ON  + AI ON : the AI writes what you speak in the language of the second box.
  With AI OFF no AI API is called. The Settings screen lost the two "button height" bars (there is no floating button now).
  Without AI, Punjabi in the Shahmukhi script and Roman Urdu can not be the language to type (the translation service has
  neither); use AI for those.

v3.5: Translation check box for AI typing. Unchecked: the text is typed in the language chosen in the first combo box (second box:
  Roman Urdu when you speak Urdu, or the Punjabi script). Checked: what you speak is translated into the language of the second
  combo box. Languages: Urdu, Hindi, Persian, Chinese, Arabic, Marathi, Punjabi (Pakistani and Indian), Bengali, English,
  Ukrainian, Russian. Works only when AI typing is on.

v3.3: How the AI writes: fix spelling and grammar, language of the text (Urdu, English, Roman Urdu), style, numbers as digits,
  and your own instruction. Gemini key status (requests per key today). Sound / vibration at each step. Backup of the
  settings and API keys in the dictionary folder, restored by itself on a new install.

v3.2: AI typing sends only the human voice (low rumble filtered, the noise of the place learned, only speech parts sent).
  OpenRouter has a new first choice, auto: the app asks OpenRouter for the free models that take audio and uses one that
  works (the Test button shows which).

v3.1: AI typing no longer sends a recording that only has noise (needs a few loud pieces of speech), so the AI does not
  invent words from silence.

v3.0: The text is always pasted at the cursor (the paste check box was removed). AI typing now works with Google Gemini
  (7 keys), Groq (Whisper) or OpenRouter (1 key each): choose the AI and its model in Settings, buttons open the page
  where an API key is made, and a Test button checks every typed key. AI typing is used only when its check box is on.

v2.9: (1) The text is now pasted at the cursor, so the text already in the box is no longer read and written back
  (Settings check box, on by default). (2) Settings: a check box to type with Google Gemini AI and 7 API key fields;
  when one key has no limit left the next key is used automatically. Gemini is used only when its check box is on.

v2.8: Emoji get NO start / end symbol unless you tick the emoji check box in Settings. New check box + combo box:
  a symbol typed at the very end of the text when you stop the recording (after the full stop, then a space).

v2.7: Settings has two new check boxes with two combo boxes: a symbol at the START and a symbol at the END of every
  typed word (for example *word*). Both are off by default. The space between the words is kept, and the full stop
  is added after the last symbol.

v2.6: WhatsApp and other chat apps no longer get the hint word Message typed together with the dictated text
  (the text is pasted at the real cursor whenever the text reported by the app can not be trusted).

v2.5 - YOUR TXT FILES ARE SAFE WHEN YOU UPDATE
  - Updating the app never deletes or replaces the TXT files in the dictionary folder (they live in the phone's
    Documents, not inside the app). A file that has any content is never overwritten by the starter list, even if it
    can not be read for a moment. Starter files are created only when a file is missing or really empty (0 bytes),
    and only in the real dictionary folder (never in a hidden app folder).
  - Words you add always go into your own TXT file. If the folder can not be opened (file access not allowed), the
    word waits inside the app and is written into your file as soon as the folder opens.
  - NEW: all APKs are now signed with the same key (keystore/dictate.jks, keep this folder in GitHub). So from now on
    every new APK installs OVER the old app, without uninstalling. IMPORTANT: the FIRST time (the old app was signed
    with a different key) you must uninstall the old app once, then install this one. Your TXT files stay in
    Documents/Dictate Voice Typing. After that, just install each new APK over the old one.

FIX in v2.4: the words "Edit box" (the hint / label of an empty edit box) are no longer typed together with the dictated text.

HOW TO BUILD THE APK (GitHub Actions)
1. Upload everything in this folder to your GitHub repository (keep the .github folder).
2. Open the Actions tab, run "Build APK" (it also runs by itself on every upload).
3. When it finishes, download the artifact "DictateVoiceTyping-APK" and install the APK.

AFTER INSTALLING
1. Open the app and use the buttons: "Turn on the Dictate keyboard" (switch Dictate Voice Typing keyboard on in the list),
   "Choose the Dictate keyboard to type with", "Allow microphone", and "Allow access to all files" (this lets the app use
   your existing dictionary files). No accessibility setting is needed.
2. Choose the typing language: English, Urdu + English or Hindi + English (in the app, or with the language button on the keyboard).
3. Focus any edit box so the Dictate keyboard opens, tick or untick Translation and AI, press Dictate and speak.
   Press Stop Recording to finish earlier. If no edit box is focused, the typing box opens and listens.
   The Settings button on the keyboard opens the app's Settings (language combo boxes, AI keys, Translation and the rest).

DICTIONARY FILES (the app's own folder in the phone's Documents - it no longer uses the Lua plugin folder)
  /storage/emulated/0/Documents/Dictate Voice Typing/
     English_Typing_Dictionary.txt
     Urdu_English_Typing_Dictionary.txt
     Hindi_English_Typing_Dictionary.txt
  The folder path can be changed in Settings. The app creates its starter files there on the first start. To use your own
  files: delete the starter files and put yours in the same folder with the same names (or any names, then choose them
  in the lists), or use the Import buttons on the first screen. Existing files are never touched; a file is created
  with a small starter list only when it is missing or empty.
  Line format:  spoken word=typed word     (several spellings:  one|two=typed word,  # = comment)

EMOJI FILE (new in v2.1)
  One emoji TXT file is read TOGETHER with the dictionary file, in all three languages (English, Urdu + English,
  Hindi + English). While you type by voice, the words are corrected from the language dictionary and, at the same
  time, spoken emoji words are replaced from the emoji file.
  - Default file: Emoji_Dictionary.txt in the same dictionary folder. It is created with a small starter list only
    when it is missing or empty; your own files are never touched.
  - Line format is the same as the dictionary:  spoken words=emoji   (several spellings:  one|two=emoji,  # = comment).
    The spoken words can be English, Urdu or Hindi. Example:  smile emoji=<emoji>   or   سمائل ایموجی=<emoji>
  - To use your own emoji file: press "Import emoji file from the phone" on the first screen and choose the TXT file
    (it is copied into the dictionary folder and selected), or copy it into the folder yourself and choose it in the
    "Emoji TXT file" list.
  - If the same spoken words are in both files, the language dictionary wins.
  - Add word, search, edit and delete also work on the emoji file (choose "Emoji file (all languages)" in the list).
  - Settings has a switch to turn the emoji file on or off.

PURE URDU FILE (new in v2.2)
  In the Urdu + English language THREE files are now read together while you type by voice:
    1. Urdu + English file   (Urdu spelling = English word, for the English words you speak)
    2. Pure Urdu file        (wrong Urdu spelling = correct Urdu word)      Urdu_Typing_Dictionary.txt
    3. Emoji file            (spoken words = emoji)                          Emoji_Dictionary.txt
  The longest matching words win. If the same spoken word is in more than one file, the order is:
  Urdu + English file, then pure Urdu file, then emoji file.
  The pure Urdu file is used ONLY in the Urdu + English language. English and Hindi + English do not read it
  (they still read their own dictionary and the emoji file).
  - It is created with a small starter list only when missing or empty. Your own files are never touched.
  - Use your own file: "Import pure Urdu file from the phone" on the first screen, or copy it into the folder and
    choose it in the "Pure Urdu TXT file" list.
  - Add word, search, edit and delete work on it too (choose "Pure Urdu file" in the list).
  - Settings has a switch to turn it on or off.

WHAT IS INCLUDED (all from the Lua plugin)
  - three modes with their own dictionary, language code and full stop
  - Urdu / Hindi letter matching, words split or joined by the speech engine
  - silence time 1 to 30 seconds, listening restarts if nothing was heard yet
  - add word to dictionary (shows the last text the speech engine heard)
  - search, edit and delete words ([edited] / [delete] marks, "done" saves all together, .bak backup)
  - dictionary files location with copy path
  - typing box with Speak, Language, Add word, Search, Settings, Copy & close
