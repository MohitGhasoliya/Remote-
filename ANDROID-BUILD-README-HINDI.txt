MobiPC Android — Build जानकारी
==============================
दिया हुआ test APK: app-download/MobiPC-debug.apk (Android 13+, debug signed, version 0.2.0)।
Android source अब version 0.4.0 है; नया APK इस कार्य-परिवेश में rebuild नहीं हुआ। इसलिए
नई Back/exit confirmation, background UX और Google Images/download bridge के लिए नीचे से
नया build बनाएँ। पूरा उपयोग, permissions, सुरक्षा और सीमाएँ START-HERE-HINDI.txt में पढ़ें।
0.4.0 के असली फोन पर installation, prompts, image download, camera, voice या remote session का परीक्षण नहीं हुआ।

नया debug APK बनाने के लिए Android Studio/SDK 35, Java 17 और Gradle 8.10.2 चाहिए।
android/ में `gradle assembleDebug` चलाएँ। Output:
android/app/build/outputs/apk/debug/app-debug.apk
GitHub पर source root में रखने के बाद Actions → Build Android debug APK → Run workflow
से भी build करने का प्रयास कर सकते हैं; वहाँ का debug signing key इस APK से अलग होगा।
नए APK को app-download/MobiPC-debug.apk में कॉपी कर वेबसाइट के साथ deploy करें। अलग
signing key होने पर मौजूदा ऐप पर update install नहीं होगा। Signing keys GitHub पर न डालें।
Production release के लिए debug APK इस्तेमाल न करें। Play Protect या Play Store
verification किसी स्थानीय signature check से नहीं मिलती।
