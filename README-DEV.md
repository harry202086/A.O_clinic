# AO Clinic - Developer & Local Emulators Guide

This guide explains how to run the app with local Firebase Emulators (Auth & Firestore) in debug mode.

## Steps to Setup & Run:

1. **Start Firebase Emulators:**
   Double-click `dev-emulators.bat` (or run in terminal):
   ```cmd
   firebase emulators:start --only auth,firestore --project ao-clinic
   ```

2. **Configure ADB Port Forwarding (for Android Emulator / Connected Device):**
   Run the following commands in your terminal:
   ```bash
   adb reverse tcp:9099 tcp:9099
   adb reverse tcp:8080 tcp:8080
   ```

3. **Enable Emulator Host in `local.properties`:**
   Open (or create) `local.properties` in the project root and add:
   ```properties
   FIREBASE_EMULATOR_HOST=localhost
   ```
   *(To disable emulators and connect to cloud Firebase again, remove or comment out this line).*

4. **Verify User Email from Emulator UI:**
   - Open your browser and go to the Emulator UI dashboard: **http://localhost:4000**
   - Click on **Authentication**.
   - Select the user account you want to inspect/modify.
   - Toggle or verify **Email Verified** to `true` if needed for testing email verification flows.
