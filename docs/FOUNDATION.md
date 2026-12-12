# Foundation — ระยะที่ 1

สถานะ: โค้ดเริ่มต้น ยังต้องให้ CI และการทดสอบอุปกรณ์ยืนยัน

- applicationId: `io.github.zzeehhqo59.yt` (เลือกเป็น namespace เฉพาะของโปรเจกต์); debug: `io.github.zzeehhqo59.yt.dev`
- Android 8.0+ (minSdk 26), target/compile 35; AGP 8.7.3, Gradle 8.9, Kotlin 2.0.21, Java 17, Compose BOM 2024.12.01. เลือกชุดเครื่องมือคงที่ที่เข้ากันได้ ไม่อ้างว่าเป็นเวอร์ชันล่าสุด
- Gradle version catalog ควบคุม dependency ส่วนกลาง; CI จัดหา Gradle 8.9 จนกว่าจะเพิ่ม wrapper binary ที่ตรวจสอบ checksum แล้ว
- app: composition root, four-tab shell และ settings ViewModel
- feature: แยก Android library ตามหน้าจอ
- designsystem: ธีมและ reusable UI
- core:model: DTO ที่ไม่ขึ้นกับ Android หรือ NewPipe
- core:diagnostics: error code + operation + trace ID, bounded in-memory log, ไม่มี URL/token/user content
- core:settings: DataStore สำหรับธีม
- engine:extractor-api: provider-independent contract เริ่มต้น; ยังไม่มี adapter
- ยังไม่มีข้อมูลวิดีโอจริง, Room, Media3, Shorts feed, recommendation, release signing, update pipeline หรือ performance/device tests

## การ Build
ใช้ JDK 17, Android SDK 35 และ Gradle 8.9: `gradle test lintDebug assembleDebug`.
GitHub Actions จะ Build เมื่อ push สาขา feat/fix หรือ main และ PR เข้า main; ดาวน์โหลด artifact สำหรับทดสอบเท่านั้น

## การลงนาม
ห้ามแจก debug APK เป็นรุ่นจริง: CI debug key อาจเปลี่ยนในแต่ละ run จึงไม่รับประกันติดตั้งทับ
ก่อน APK รุ่นแรกสำหรับเจ้าของ ให้ตั้ง persistent release key ที่เก็บ offline และ GitHub Secrets ใน trusted release workflow, ใช้ applicationId หลักและ versionCode เพิ่มขึ้นเสมอ; ทดสอบ migration และ install-over-update จริง
ยังไม่สร้าง key, secrets หรือ signed release; ไม่มีข้อมูลลับใน repo
NewPipeExtractor GPL-3.0-or-later; ต้องเลือก license ที่เข้ากันได้และรักษา notices/corresponding source ก่อนเผยแพร่รุ่นที่เชื่อมไลบรารี

## แผนถัดไป
หลังตรวจ CI: เพิ่ม pinned NewPipe adapter + desugaring + contract/live smoke tests, จึงเชื่อม search และ discovery. เลือก dependency หลังตรวจ artifact/upstream compatibility. ห้ามแสดงข้อมูลจำลองว่าเป็นผลจริง
