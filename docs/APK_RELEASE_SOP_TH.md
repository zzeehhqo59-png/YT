# YT — กฎถาวรการส่งมอบ APK (Owner-approved SOP)
ยืนยันโดยเจ้าของ 14 ธันวาคม 2026 — ใช้ทุกครั้งและทุกแชตที่พัฒนา YT จนกว่าเจ้าของจะเปลี่ยนข้อกำหนดนี้โดยชัดแจ้ง

## อำนาจดำเนินการ
- หากเจ้าของเพียงอธิบายแผนอนาคตหรือขอวิเคราะห์ ยังไม่เริ่มแก้ไขหรือออก release
- เมื่อเจ้าของสั่งให้พัฒนา/แก้ไข/ทำรุ่นใหม่จริง ให้ถือว่าการส่งมอบ Signed Production APK สำหรับขอบเขตที่อนุมัติเป็นส่วนหนึ่งของงานด้วย ไม่ต้องถามอนุมัติ Build, Merge, Signing ซ้ำเมื่อผ่าน gate
- ผู้ช่วยเป็นผู้ดำเนินการตรวจและบันทึก exact-head approval ใน trusted workflow ตามขอบเขตที่เจ้าของอนุมัติ ไม่ใช่ให้ merge PR ใดๆ โดยไม่มีการตรวจหรืออนุมัติ scope
- ถ้าพบข้อผิดพลาด ให้แก้ในขอบเขตเดิมและตรวจ CI ใหม่ หยุดเฉพาะเมื่อมี blocker จริง เช่น สิทธิ์ไม่พอ, ความเสี่ยงสูญข้อมูล, scope เปลี่ยน, provenance ไม่ตรง หรือ signing failure ที่แก้ไม่ได้โดยปลอดภัย ระบุเหตุและสถานะจริง

## ขั้นตอนบังคับ
1. ตรวจ main ล่าสุด, เวอร์ชัน, ขอบเขต, regression และ data migration แล้วพัฒนาบน branch/PR; app release ต้องเพิ่ม versionCode และใช้ applicationId io.github.zzeehhqo59.yt กับ signing identity เดิม
2. ตรวจ Android CI ทั้ง push และ pull_request สำเร็จสำหรับ exact head SHA, repo/event/attempt ที่ถูกต้อง และ PR/base ที่เกี่ยวข้อง; head เปลี่ยนให้ตรวจใหม่
3. ตรวจ unsigned artifact จาก push CI, จากนั้นเขียน approval record .github/release-candidate.json บน main ด้วย pr/head/base/version ที่ตรวจแล้ว ให้ Approved candidate integration ทำ squash merge และ dispatch signing ตาม trusted workflow เดิม ไม่ต้องรอคำสั่งเจ้าของซ้ำ
4. Reuse unsigned APK ที่ผ่าน CI เมื่อ tree ตรงและ provenance ถูกต้อง (ยกเว้น approval record) ไม่ build ใหม่โดยไม่จำเป็น; fallback ตาม docs/AUTOMATED_RELEASE.md เท่านั้น ห้ามข้าม verification
5. ตรวจ Signed production APK workflow บน merged SHA, สำเร็จทั้ง prepare และ signing verification, package/version/certificate SHA-256 เดิม; ตรวจ artifact yt-signed-production-<run_id> ยังไม่หมดอายุ และ provenance/checksum ตาม workflow
6. ดาวน์โหลด signed artifact ที่ตรวจแล้ว แตก ZIP ในฝั่งผู้ช่วย ตรวจไฟล์ YT-release.apk และ checksum/cert/provenance ตามที่เข้าถึงได้จริง แล้วส่งไฟล์ APK โดยตรงหรือลิงก์ดาวน์โหลด APK โดยตรง ให้เจ้าของกดติดตั้งได้โดยไม่ต้องเข้า GitHub หรือแตก ZIP เอง พร้อมเวอร์ชัน/versionCode และข้อจำกัด หากเครื่องมือไม่รองรับการส่งไฟล์จริง ให้แจ้งข้อจำกัดตรงๆ ไม่อ้างว่าลิงก์ ZIP คือ APK โดยตรง ไม่ส่ง dev/unsigned APK ไม่ให้เจ้าของ build เองหรือถอนแอปเพื่อฝืนติดตั้ง
7. Device Acceptance แยกจาก CI และ signing; ให้เจ้าของติดตั้งทับและทดสอบบนมือถือ โดยรักษาข้อมูลเดิม ไม่อ้างว่าผ่านการทดสอบจริงก่อนมีหลักฐาน
8. ข้อตกลงเดิม 12–13 ธ.ค. 2026: ผู้ใช้ไม่ต้องคอยถามสถานะ CI/Build หรือกด Run workflow เอง ใช้การติดตามอัตโนมัติ (เดิมตกลงติดตามทุกชั่วโมง) แจ้งเฉพาะเมื่อ Signed APK สำเร็จพร้อมไฟล์/ลิงก์ดาวน์โหลดตรง หรือพบข้อผิดพลาดที่มีสาระ; ตรวจและแก้ต้นเหตุ CI ในขอบเขตที่อนุมัติ ไม่ส่งรายงานรอซ้ำๆ ไม่สัญญาว่าผู้ช่วยจะทำงานเบื้องหลังหากไม่ได้ตั้ง automation จริง

## การเริ่มแชตใหม่
อ่านเอกสารนี้และ docs/AUTOMATED_RELEASE.md บน main ก่อนทำ release; ตรวจ GitHub สดเสมอ ห้ามอาศัยสถานะเก่า ไม่ให้เจ้าของต้องอธิบาย SOP ใหม่ การอนุมัติ scope ไม่ใช่การอนุญาตให้ข้าม CI/security gate และห้ามบันทึก signing secret ลง repo

เอกสารนี้เป็นข้อกำหนดการทำงาน ไม่ได้เก็บข้อมูลส่วนตัวหรือเปลี่ยน source/signing workflow.
