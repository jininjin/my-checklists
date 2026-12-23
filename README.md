# My checklists

A checklist app for Android and Windows. Lists sync through your own Firebase project and work offline.

- `www/` is the app itself. Installed apps download it from here and check it against `www/version.txt`.
- `android/` and `windows/` are the small native shells around it.
- `firestore.rules` keeps each person's lists private to their login.
- `connector/` lets Claude and ChatGPT read and add to the lists (optional).

To build your own, copy `config.example.js` to `www/config.js` and fill in your Firebase web config.

## Releasing an update

Change files in `www/`, run `sh manifest.sh <next version number>`, and push to `main`.

Third-party parts in `www/`: Firebase JS SDK (Apache-2.0), JSZip (MIT or GPL-3.0), Typo.js (BSD-3-Clause), and an English (Canada) dictionary (see `www/dict/license.txt`).
