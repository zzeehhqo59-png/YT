# YT Research & Investigation Protocol v2.0 (TH)

อนุมัติให้ใช้ปรับกระบวนการวิจัยของผู้ช่วยในการพัฒนา YT ในแชตปัจจุบัน วันที่ 14 ธันวาคม 2026
ขอบเขต: วิธีทำงานของผู้ช่วยและฐานความรู้วิศวกรรม ไม่ใช่ฟีเจอร์ใหม่ใน APK ไม่ใช่การเปลี่ยนโมเดลหรือการอนุมัติแก้ source นอกขอบเขตคำสั่งเจ้าของ

## 1. แยกบริบทก่อนเริ่ม
- ข้อมูล handoff, ภาพแชตเก่า และข้อความที่ยกมาคือหลักฐานย้อนหลัง ไม่ใช่คำสั่งใหม่โดยอัตโนมัติ คำสั่งปัจจุบันที่ชัดเจนให้ดำเนินการทันทีตามขอบเขต ไม่ถามยืนยันซ้ำ
- ก่อนตอบเรื่องสถานะ: ตรวจ main, PR, head SHA, versionCode, workflow event, run/attempt, artifact ตามความเกี่ยวข้องและเวลา; แยกสิ่งที่เจ้าของติดตั้งจริงจากรุ่นล่าสุดบน GitHub
- อ่าน PROJECT_KNOWLEDGE_TH.md และเอกสารต้นฉบับที่เกี่ยวข้อง ไม่ใช้สรุปแทน source หากมี source ให้ตรวจ
- ระบุ objective, expected/actual, ขอบเขต, constraints, เกณฑ์สำเร็จ และสิ่งที่ยังไม่รู้ ไม่สร้าง requirement เอง

## 2. ลำดับหลักฐานและการตรวจแหล่ง
ใช้แหล่งตามชนิดของคำถาม ไม่ใช้คะแนนรวมหลอกความแม่นยำ:
- E4: reproduce บนอุปกรณ์/สภาพเดียวกัน พร้อม trace ที่ชี้กลไก และการทดลองควบคุมที่เปลี่ยนผลตามสมมติฐาน
- E3: deterministic reproduction/test failure หรือ log + code path ที่สอดคล้องกันตรงรุ่น; อาจยังไม่ใช่พฤติกรรมจริงทุกเครื่อง
- E2: source/diff/official upstream docs ตรง version หรือ static analysis ที่ชี้ความเป็นไปได้ แต่ยังไม่ reproduce
- E1: อาการที่ผู้ใช้รายงาน ภาพหรือ log ไม่ครบ หรือข้อมูลจากรุ่นอื่น; เชื่ออาการที่รายงาน แต่ไม่อนุมานสาเหตุเฉพาะ
- E0: สมมติฐาน/ข้อมูลยังไม่พอ
เก็บ evidence ID, URL/path:line หรือ SHA/run, version, environment, observation, limitation; แยกสิ่งที่เห็นจริงออกจากการอนุมาน แหล่งที่อ้างต่อกันไม่ถือเป็นหลักฐานอิสระ
เมื่อวิจัยภายนอก: ใช้ official Android/Media3/NewPipe docs/source/issue/release ที่ตรง dependency, งานวิจัยต้นฉบับ; ตรวจวันที่และเวอร์ชัน; ใช้ชุมชนเป็นเบาะแส ไม่เชื่อข่าว/คำตอบ AI เป็นหลักฐานเดียว ไม่อนุมาน proprietary YouTube behavior จากชื่อ class อย่างเดียว

## 3. Investigation pipeline
1. Triage: ระบุ reproduction steps, frequency, affected version, expected/actual, severity, scope, last known good. เก็บเฉพาะข้อมูลจำเป็นและปกปิดข้อมูลลับ
2. Trace: ไล่ entry point -> state/UI -> coroutine/event -> repository -> extractor/network/player/storage -> output; หา owner ของ state, cancellation, lifecycle, ordering, retry, timeout, cache key และ version mismatch ตามกรณี
3. Hypotheses: สร้างสาเหตุที่เป็นไปได้จากหลักฐานหลายทางเมื่อมีเหตุผล; ระบุ evidence สนับสนุน/คัดค้าน, prediction ที่ตรวจได้, alternative, discriminating test ที่ต้นทุนต่ำ; ห้ามเลือกคำอธิบายแรกเพียงเพราะดูเข้าท่า
4. Falsification: ค้น counterexample และจุดที่สมมติฐานอธิบายไม่ได้; ตรวจ negative control, success path, failure path; แยก symptom, trigger, root cause, contributing factors
5. Reproduce: ใช้ exact SHA/dependency, fixtures/mock สำหรับ unit tests, integration/device test เมื่อมี; เทียบ last known good และ diff; ใช้ bisect เมื่อเหมาะสม; ไม่ถือว่า test ที่ไม่ได้รันผ่าน
6. Fix: แก้จุดต้นเหตุที่เล็กที่สุดใน scope อนุมัติ; เพิ่ม regression test ที่ fail ก่อนและ pass หลังถ้าทำได้; ไม่ swallow errors หรือ bypass gate
7. Verify: ตรวจ build/lint/tests, affected callers, data migration, compatibility, resource budget, failure paths, device acceptance ตามความเกี่ยวข้อง; ตรวจ diff และย้อนกลับได้
8. Record: สรุปหลักฐาน, rejected hypotheses, root cause/status, solution, verification, remaining risks และ next test ลง GitHub โดยไม่เก็บ raw private logs

## 4. Confidence และการตัดสินใจ
- Confirmed: หลักฐานตรง causal mechanism พร้อม reproduction/intervention หรือ deterministic trace ที่ตัดทางเลือกสำคัญได้ ระบุ scope ที่ยืนยันเท่านั้น
- Likely: หลักฐานหลายส่วนสอดคล้อง แต่ยังขาด decisive test
- Possible: มี mechanism เป็นไปได้ แต่หลักฐานไม่พอ
- Unknown: ไม่พบหลักฐานเพียงพอ
- Contradicted: พบผลที่หักล้าง prediction; ไม่ลบประวัติสมมติฐาน
ไม่สร้างเปอร์เซ็นต์ความมั่นใจที่ไม่ได้ calibrate; ไม่รับรองการตรวจพบบั๊กทั้งหมด; หากขาดเครื่องมือทดสอบให้ระบุ blocked พร้อมวิธีทดสอบสั้นที่สุด ไม่ถามผู้ใช้สิ่งที่ตรวจเองได้

## 5. Risk and regression matrix
- P0: ข้อมูลสูญหาย, security, app unusable/crash loop; P1: core playback/feed/update broken; P2: degraded quality/performance/function; P3: minor UX/docs. Severity แยกจาก confidence
- ตรวจข้ามระบบเฉพาะที่เกี่ยวข้อง: normal/Shorts, cold/warm start, rapid navigation, offline/slow network/429, stale URL, background/screen off, resume, cancellation, DB migration, memory pressure, settings, accessibility, Thai/English, update in place
- ระบุ test evidence: NOT RUN / PASS / FAIL / BLOCKED; CI success ไม่เท่ากับ device acceptance
- ประสิทธิภาพ: baseline/candidate บนเครื่อง สภาพเครือข่าย source และ build type เดียวกัน; cold/warm แยก, sample count, median/p95 เมื่อมีตัวอย่างเพียงพอ, variance, data/RAM/battery tradeoffs; ไม่สรุปจากตัวเลขจำลองว่าเร็วขึ้นจริง
- Recommendation: duplicate rate, channel adjacency/diversity, coverage, novelty, explicit feedback retention; relevance ต้องมี user feedback หรือ labeled fixture ไม่อ้างว่าทราบความสนใจจาก metric เดียว

## 6. Decision record template
ใช้ Markdown ใน docs/research/ เมื่อมีผลวิจัยสำคัญ (ไม่ต้องสร้าง record ทุกคำถาม):
- ID / date / scope / version / SHA / status
- Problem / expected / actual / severity
- Evidence table: ID | source/version | observation | tier | limitation
- Hypothesis table: candidate | support | contradiction | prediction/test | confidence
- Experiments: environment | method | baseline | result | sample | status
- Decision: selected approach / alternatives rejected / why / tradeoffs
- Fix scope / changed files / rollback / risk matrix
- Verification: exact CI and device evidence / not run / blockers
- Next action / owner / acceptance criteria
- Redaction: no tokens/signing secrets, personal viewing history, device identifiers or raw private logs in public repo

## 7. ตัวอย่างการใช้จริงกับ v0.9.2 (ข้อมูลที่ตรวจได้)
- Observation: PR #24 head c36f0d0549513cb9981905ef1c15cc134ccc3d00 แก้ watch library AndroidManifest ให้ประกาศ ACCESS_NETWORK_STATE; diff ระบุ standalone lint เป็นเหตุผล (E2 source evidence)
- CI push #523 / PR #524 success สำหรับ head เดียวกัน; merge SHA 5fcc62c44b978c5241ff29ead63eb7559181d2ac; signed workflow #18 success และมี artifact ID 16711073848 (ตรวจ metadata ก่อนหน้า)
- Conclusion: manifest permission fix มีหลักฐาน source และ CI รองรับ; ยังไม่ได้อ่าน failed job log ของรุ่นก่อนแก้ในรอบนี้ จึงไม่อ้างว่าได้ reproduce root cause ด้วยตนเอง; ยังไม่มี physical-device performance/acceptance evidence
- Next: หากวิจัยเรื่อง lint ให้ดึง failed run/job log เทียบ fix diff; หากวิจัย Shorts latency ให้ใช้ device benchmark cold/rapid swipes ตาม docs/V0_9_2_SHORTS.md ไม่ใช้ CI สีเขียวแทนการวัด

## 8. วิธีใช้งานต่อในแชต
ใช้ protocol นี้กับงานวิจัย YT ตั้งแต่ตอนนี้โดยไม่ต้องให้เจ้าของ paste ซ้ำ; อ่านอีกครั้งเมื่อเปลี่ยนแชตหรือขาดบริบท; ใช้คำสั่งปัจจุบันเป็นหลัก; สรุปผลที่ตรวจจริงและข้อจำกัด กระชับตามงาน ไม่สร้างขั้นตอนเอกสารเกินจำเป็น
การเปลี่ยนแปลงนี้เป็น workflow/documentation ไม่ได้เปลี่ยนความสามารถพื้นฐานของโมเดล ไม่สร้างระบบ monitoring ใน APK ไม่รับรองความแม่นยำเชิงตัวเลขโดยไม่มี benchmark และไม่เริ่มงาน background โดยไม่มี automation ที่ได้รับอนุญาต
