@echo off
   echo Starting Firebase Emulators for AO Clinic - Auth and Firestore
firebase emulators:start --only auth,firestore --project ao-clinic
pause
