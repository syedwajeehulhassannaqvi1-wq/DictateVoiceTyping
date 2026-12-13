Dictate Voice Typing v3.5 - Android project
(the Lua plugin "Talk & Type Pro" as a real app: 3 modes, same dictionary files, same logic)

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
1. Open the app and use the three top buttons: turn on the accessibility service, allow the microphone,
   allow access to all files (this lets the app use your existing dictionary files).
   (Android 13 and newer: if the accessibility switch is greyed out, open Settings > Apps > Dictate Voice Typing,
   tap the three dots at the top right and choose "Allow restricted settings", then turn the service on.)
2. Choose the typing language: English, Urdu + English or Hindi + English.
3. Focus any edit box, press the Dictate button, speak. Press Stop Recording to finish earlier.
   If no edit box is focused, the typing box opens and listens (same as the Lua dialog).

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
