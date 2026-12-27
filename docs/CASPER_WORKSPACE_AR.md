# CASPER Workspace

مساحة ملفات محلية داخل مساحة التطبيق الخاصة، المسار:
files/CASPER_Workspace/

المجلدات:
- models: ملفات النماذج GGUF وأصول الذكاء الاصطناعي.
- commands: حزم الأوامر والوصفات المحلية.
- modifications: نسخ متتابعة من تعديلات البرنامج وملف LATEST.json.
- backups: نسخ احتياطية محلية.
- updates: حزم تحديث التطبيق.
- knowledge: صفحات ومواد يختار المستخدم حفظها.
- exports: الملفات التي يصدرها المستخدم.

الخصائص:
- لا مزامنة سحابية ولا إرسال تلقائي.
- فحص المساحة المتاحة قبل عمليات التنزيل مسؤولية مدير النموذج.
- حفظ الإصدارات الجديدة دون الكتابة فوق النسخ السابقة.
- سجل فهرسة workspace_index.json.
- الملفات خاصة بالتطبيق ولا تظهر تلقائياً في تطبيقات إدارة الملفات.
- حذف التطبيق من Android قد يحذف هذه الملفات؛ يجب تنفيذ تصدير/نسخ احتياطي قبل إلغاء التثبيت.


## Build verification
The Android debug build is run by GitHub Actions for the local-first-v1 branch. The workspace UI includes GGUF import via Android's document picker, local command/knowledge storage, immutable revision snapshots, and local conversation backup.


Build check: Search screen brace structure corrected for the next CI run.
