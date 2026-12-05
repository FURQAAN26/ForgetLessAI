# Get ForgetLess AI onto your phone (no computer needed)

An app must be compiled before it can be installed. GitHub does that for free in the cloud.

1. Create a free account at github.com (in your phone browser; use "Desktop site" if needed).
2. Create a new repository (name: ForgetLessAI, Private is fine).
3. Upload the project files. Easiest on a phone: unzip ForgetLessAI.zip with a file manager,
   then in the repo tap "Add file > Upload files" and upload the whole contents
   (including the hidden .github folder, which builds the app).
   If your phone can't upload folders, use a computer or a friend's laptop once.
4. Open the repo's "Actions" tab. A run called "Build ForgetLess APK" starts by itself.
   Wait about 5 to 10 minutes for a green check.
5. Tap the finished run, scroll to "Artifacts", download "ForgetLessAI-debug-apk",
   unzip it: inside is app-debug.apk.
6. Tap the APK to install. Android will ask you to allow "Install unknown apps" for your
   browser or file manager. Allow it, then install.

If the run shows a red X, open it, copy the red error text, and send it to Claude to fix.
This code has never been compiled, so a first-build error is likely and normal.

Note: this is a debug APK for testing on your own phone. Google Play needs a signed
release .aab (see README section 8).
