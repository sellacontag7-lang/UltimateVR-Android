# Ultimate VR OS — Photorealistic Android VR Application

محرك واقع افتراضي احترافي لنظام Android مبني بـ **OpenGL ES 3.2 PBR + ACES Filmic Tone Mapping + Jetpack Compose**، مع نوافذ زجاجية عائمة واقعية (Spatial Glassmorphism) ومتصفح داخلي لـ 13 منصة تواصل اجتماعي، وتتبع الرأس 3DoF، وتتبع اليد بالأصابع الخمسة عبر MediaPipe.

## طريقة الرفع إلى GitHub من Termux وبناء APK تلقائياً

1. فك الضغط داخل Termux:
```bash
unzip UltimateVR-Android-Project.zip -d UltimateVR-Android
cd UltimateVR-Android
```

2. تهيئة Git ورفع المشروع إلى مستودعك على GitHub:
```bash
git init
git branch -M main
git add .
git commit -m "feat: Photorealistic PBR Android VR OS"
git remote add origin https://github.com/YOUR_USERNAME/UltimateVR-Android.git
git push -u origin main
```

3. تحميل ملف **APK الجاهز للتثبيت**:
بمجرد عمل `git push`، سيقوم ملف `.github/workflows/build-apk.yml` ببناء التطبيق سحابياً على خوادم GitHub مجاناً. افتح تبويب **Actions** في مستودعك على GitHub وحمّل **UltimateVR-Android-Debug-APK**.
