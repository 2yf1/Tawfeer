<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/0596141c-c1c8-489f-8f88-f427cde4527e

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.

---

## مزايا «توفير» المضافة حديثاً

### 1) أرشيف صور الفواتير
- عند تسجيل عملية بصورة (كاميرا أو معرض) تُحفظ الصورة داخل ذاكرة التطبيق في `filesDir/receipts` ويُربط مسارها بالعملية في `attachmentRef`.
- يمكن ربط حتى 10 صور فواتير بالعملية الواحدة (تُفصل المسارات بـ `|` داخل `attachmentRef`)، وتُعرض كلها من تفاصيل العملية ومن الأرشيف.
- يمكن فتح الصورة من تفاصيل أي عملية في سجل العمليات، أو من شاشة **أرشيف الفواتير** (اختصار في الرئيسية وفي التقارير).
- تبقى الصور بعد إغلاق التطبيق وبعد حذفها من المعرض؛ احتفظ بنسخة احتياطية من الجهاز إذا أردت نقلها لجهاز آخر.

### 2) الرصد التلقائي المحدود بمصادر المستخدم
- **لا يقرأ التطبيق أي إشعار عشوائي.** لا يُقبل إشعار إلا من مصدر أضافه المستخدم في **الإعدادات ← المحافظ والمصادر** (اسم الحزمة أو اسم المحفظة، والكلمات الدالة تُستخدم فقط لمصدر بلا اسم حزمة).
- تُرفض رموز التحقق، والرسائل الترويجية، والعمليات الملغاة/الفاشلة، والإشعارات التجميعية أو المستمرة، وأي رسالة بلا مبلغ واضح.
- مفتاح التشغيل موجود في **الإعدادات** فقط، وليس في الرئيسية. جرس الرئيسية يفتح **مركز الإشعارات**.

### 3) مركز الإشعارات وسجل القرارات
- كل إشعار مالي محفوظ بالتاريخ والوقت حتى لو لم يفتحه المستخدم (بحد أقصى 300 إشعار)، ومخزن الإشعارات والمصادر مرتبط بحساب Google الحالي على الجهاز.
- يمكن اعتماد الإشعار على حساب/محفظة محددة، أو استبعاده، أو إعادة فتح القرار في أي وقت. إعادة الفتح تُلغي القيد المحاسبي السابق ثم تعيد الإشعار إلى «بانتظار المراجعة».
- عند التقاط إشعار تُرسل إشعارات هاتف محلية لتذكير المستخدم (بعد منح إذن الإشعارات).

### 4) الهوية البصرية في ملف واحد
- كل الألوان والهوية البصرية تُعدّل من ملف واحد: `app/src/main/java/com/example/ui/theme/BrandPalette.kt`.
- ثلاث لوحات جاهزة: كحلي مصرفي (افتراضي)، أخضر مالي، كحلي وذهبي. يمكن إضافة لوحة جديدة بإضافة عنصر إلى `TawfeerPaletteId` و`TawfeerPalettes`.
- `Color.kt` أصبح مجرد أسماء قديمة مشتقة من اللوحة الافتراضية، ولا يُعدّل مباشرة.

### 5) مساعد مالي داخل نطاق التطبيق فقط
- `CopilotScopeGuard` يرفض الأسئلة خارج الشؤون المالية/التطبيق قبل إرسالها للنموذج، ويعيد رسالة رفض ثابتة.
- تعليمات النموذج تمنعه من استخدام أي بيانات غير الملخص المرفق ومن اختراع أرقام أو تقديم إجابات عامة خارج التطبيق.

### 6) جمعيات مشتركة بين المستخدمين
- إنشاء جمعية بدعوة الأعضاء ببريد Google، وتحديد السهم الشهري والعملة.
- كل الأعضاء يرون تحليل الجميع: من دفع، وكم دفع، ومن استلم القبض، والدور القادم، ونسبة التحصيل.
- أي عضو يستطيع تصدير **كشف الجمعية PDF**، مع الحفاظ على كشوف الديون الشخصية وتصديرها لكل شخص.

### 7) تقارير وتصدير
- تقرير شهري PDF، تقرير كل الأشهر PDF، CSV، وكشف دين لكل شخص PDF (مع الدفعات).
- كل الملفات تُشارك عبر `FileProvider` بالاسم `${applicationId}.fileprovider`.

### إعدادات مطلوبة على الجهاز
1. منح إذن **قراءة الإشعارات** (Notification Listener) من الإعدادات أو من زر الإذن داخل التطبيق.
2. منح إذن **إشعارات الهاتف** على Android 13+.
3. إضافة محفظة/بنك واحد على الأقل في «المحافظ والمصادر» قبل تفعيل الرصد.

### الاختبارات
- اختبارات وحدة لقواعد نطاق المساعد وسياسة التقاط الإشعارات: `app/src/test/java/com/example/TawfeerNotificationsAndScopeTest.kt`.
