import { initializeApp } from "firebase/app";
import { getFirestore } from "firebase/firestore";
import { getAuth } from "firebase/auth";
import { getStorage } from "firebase/storage";

const firebaseConfig = {
  apiKey: "AIzaSyCElA3YBnOZj_1fgX0R8ERPl_l9fxjrLzs",
  authDomain: "ao-clinic.firebaseapp.com",
  projectId: "ao-clinic",
  storageBucket: "ao-clinic.firebasestorage.app",
  messagingSenderId: "1039838085378",
  appId: "1:1039838085378:web:xxxxxxxxxxxxxxxx"
};

const app = initializeApp(firebaseConfig);
const db = getFirestore(app);
const auth = getAuth(app);
const storage = getStorage(app);

export { app, db, auth, storage };
