# مدرستي — Android + API

مشروع أولي قابل للتطوير لتطبيق إدارة درجات المدرسة.

## المحتويات
- `android/`: تطبيق Android أصلي بـ Kotlin و Jetpack Compose.
- `backend/`: واجهة API بـ FastAPI و SQLite.
- `.github/workflows/build-apk.yml`: بناء APK تلقائياً عبر GitHub Actions.

## بناء APK
1. ارفع محتويات هذا المشروع إلى مستودع GitHub.
2. افتح تبويب **Actions** وشغّل **Build Android APK** أو ادفع commit جديداً.
3. نزّل ملف `app-debug.apk` من Artifacts في نتيجة التشغيل.

يتطلب البناء Android SDK و JDK 17 (يوفرهما GitHub Actions).

## تشغيل الخادم
```bash
cd backend
python -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
ADMIN_USERNAME=schooladmin ADMIN_PASSWORD='ChangeThisNow!' python main.py
```
الخادم يعمل افتراضياً على المنفذ 8000. غيّر كلمة المرور قبل الاستخدام الحقيقي.

## ربط الهاتف بالخادم
عدّل `BASE_URL` في `android/app/src/main/java/com/example/madrasti/MainActivity.kt`.
- محاكي Android: `http://10.0.2.2:8000/`
- هاتف حقيقي: `http://IP-OF-SERVER:8000/` على نفس الشبكة.

## ملاحظة مهمة حول الخصوصية
وضع البحث العام يعني أن أي شخص يستطيع مشاهدة الدرجات بالاسم والصف. لا تضع بيانات طلاب حقيقية أو حساسة في نسخة تجريبية عامة. قبل الاستخدام المدرسي الفعلي، يلزم موافقة المدرسة وإضافة وسيلة تحقق للطالب/ولي الأمر، وتفعيل HTTPS، والنسخ الاحتياطي، وسياسة احتفاظ بالبيانات.
