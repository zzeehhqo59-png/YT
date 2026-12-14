# YT — Project Knowledge & Handoff (TH)

อัปเดต 14 ธันวาคม 2026 | Checkpoint v0.9.2 / versionCode 24
เอกสารความรู้สำหรับเริ่มแชตหรือส่งต่องานใหม่โดยไม่ต้องพึ่งประวัติ ChatGPT เป็นเอกสารกำกับการพัฒนา ไม่ใช่คำสั่งเริ่มงานเอง แต่เมื่อเจ้าของสั่งพัฒนาจริง ให้ดำเนินการจนถึง Signed Production APK ตาม [กฎถาวร APK](APK_RELEASE_SOP_TH.md) โดยไม่ถามอนุมัติซ้ำ

## 0. วิธีเริ่มงานต่อ
**ข้อกำหนดถาวรสำคัญที่สุดเรื่อง APK:** อ่าน [APK Release SOP (TH)](APK_RELEASE_SOP_TH.md) ก่อนเริ่มงานทุกครั้ง เมื่อได้รับคำสั่งพัฒนาจริง การ Build/ตรวจ CI/อนุมัติ exact head/Merge/Signing/ส่ง artifact เป็นงานเดียวกัน ไม่รอเจ้าของสั่งซ้ำ หากยังเป็นแผนอนาคตไม่เริ่มงานเอง

อ่าน [Research & Investigation Protocol v2.0](RESEARCH_PROTOCOL_V2_TH.md) ควบคู่กับเอกสารนี้ เป็นมาตรฐานการวิจัยและวิเคราะห์บั๊กที่เจ้าของอนุมัติให้ใช้แล้ว ไม่ใช่ฟีเจอร์ของ APK

1. อ่านเอกสารนี้, README, เอกสารใน docs และตรวจ main, PR, exact head, CI, signing, artifact สดจาก GitHub ก่อนลงมือ
2. คำสั่งล่าสุดที่เจ้าของอนุมัติชัดเจนมีลำดับเหนือบันทึกเก่า หากยังเล่าความต้องการหรือส่งภาพอยู่ให้ฟังจนจบ ไม่ commit/PR/build เอง
3. แยกข้อกำหนดที่อนุมัติแล้ว, แนวทางออกแบบ, implementation ที่ตรวจได้, ผล CI, ผล signing และการตรวจรับบนมือถือ ห้ามสร้างข้อมูลหรือผลทดสอบ
4. ไม่ถามเรื่องที่ตกลงแล้วซ้ำโดยไม่อ่านหลักฐาน ไม่เพิ่มขอบเขตเอง ไม่รื้อระบบโดยไม่จำเป็น
5. อัปเดต checkpoint และข้อกำหนดเมื่อเกิดการเปลี่ยนแปลงที่ได้รับอนุมัติ โดยไม่เขียนทับประวัติที่สำคัญ
6. ข้อมูลนี้เป็นเอกสารเทคนิคใน public repo เท่านั้น ห้ามบันทึกข้อมูลส่วนตัว ประวัติแชตดิบ signing key, token, password หรือข้อมูลจากบัญชีผู้ใช้

## 1. เป้าหมายและข้อกำหนดถาวร
- YT เป็น independent native Android YouTube client เพื่อใช้จริงในชีวิตประจำวัน หน้าตาคุ้นเคยคล้าย YouTube รุ่นก่อนแต่ไม่ล้าสมัย ลื่นไหล ดูแลง่าย ไม่ใช่ Mod APK หรือ WebView หลัก และไม่อ้างว่าเป็นแอปทางการ
- ไม่ต้องล็อกอิน Google หรือบัญชี YT; การติดตาม กดชอบ ประวัติ และ recommendation อยู่ในเครื่อง ไม่ sync ไป YouTube; การเรียกข้อมูลออนไลน์ยังส่ง request ไปต้นทาง
- Repository: https://github.com/zzeehhqo59-png/YT (public; main สำหรับ production)
- Kotlin, Jetpack Compose, custom Material 3, Media3 ExoPlayer, NewPipeExtractor, Room, DataStore, Gradle Kotlin DSL, MVVM + Repository, clean architecture เท่าที่จำเป็น
- Production applicationId: io.github.zzeehhqo59.yt; debug: io.github.zzeehhqo59.yt.dev (CI เท่านั้น)
- อัปเดตติดตั้งทับได้โดยข้อมูลเดิมอยู่ ใช้ signing identity เดิมและ versionCode เพิ่มขึ้นทุก app release ที่แจก ห้าม uninstall เพื่อฝืน update
- ส่งเฉพาะ Signed Production APK ไม่ส่ง Dev/unsigned APK ให้ผู้ใช้เป็นรุ่นอัปเดต; ใช้ Build/Signing อัตโนมัติ ไม่ให้ผู้ใช้กด workflow เองเป็นกิจวัตร
- ไม่ขอ permission ที่ไม่จำเป็น ไม่ใช้ข้อมูลปลอมหรือปุ่มที่กดไม่ได้

## 2. UI / UX ที่ตกลงไว้
- Bottom navigation 4 เมนูระยะเท่ากัน: หน้าแรก (Home), Shorts, การติดตาม (Subscriptions), คุณ (You); ไม่มีปุ่มสร้าง + ตรงกลาง
- Home: ฟีดแนะนำ, วิดีโอปกติ, หมวดหมู่, ค้นหา, Shorts shelf ตามข้อมูลจริง; refresh ต้องให้ผลใหม่ได้โดยไม่เสีย state โดยไม่จำเป็น
- Shorts: แนวตั้ง ปัดขึ้นลง เล่นอัตโนมัติเฉพาะหน้าจอที่ใช้งาน เตรียมคลิปถัดไป คง state และกันคลิปที่เคยดูซ้ำข้าม restart
- Subscriptions: ติดตามในเครื่อง, เรียงล่าสุดตามเวลาเป็นค่าเริ่มต้น, รูปช่อง, รายชื่อ/กลุ่มช่อง, pull-to-refresh
- You: โปรไฟล์ท้องถิ่น, history, playlists, watch later, likes, settings, backup/restore
- Video cards 16:9 เต็มความกว้าง, รูปช่อง, ชื่อคลิป/ช่อง, ยอดดู, เวลาเผยแพร่, overflow; UI โค้งมนและไม่รก; รองรับไทย/อังกฤษ, theme system, accessibility, insets; dark #0F0F0F / light white / accent #FF0033 เป็นค่าตั้งต้นใน design system ไม่ใช่ค่าที่รับรองตลอดไป
- Mini Player เหนือ bottom navigation ใช้ session เดียวกับหน้าดู รักษาตำแหน่ง scroll/state, swipe mini player / expand / fullscreen, relative scrubbing
- Player: Auto/manual quality สูงสุด 4K เมื่อ source/device รองรับ, speed (แนวทางตั้งต้น 0.25x–2x), captions เมื่อมี, resume, queue, audio-only, background/screen-off, MediaSession, PiP เมื่อรองรับ, audio focus; ไม่ restart โดยไม่จำเป็น ไม่สร้าง player ทุก recomposition; จัดการ network/expiry/interruption และคืนทรัพยากร
- Search: เปิดใหม่ต้องว่าง ล้าง input ที่ยังไม่ submit เมื่อปิด/เปลี่ยนแท็บ; ไม่บันทึกข้อความที่ไม่ได้ค้นหา; รักษาผลเมื่อกลับจากวิดีโอ; upstream suggestions ไทย/อังกฤษ, debounce/cancel stale request, X, แตะค้นหา/ลูกศรแก้ไข, ลบประวัติด้วย long press ตาม scope v0.8.5
- Channel: banner/avatar/ชื่อ/handle/ผู้ติดตาม/จำนวนคลิป/verified เฉพาะที่มีจริง, คำอธิบายย่อ ...เพิ่มเติม, ปุ่มติดตามใหญ่, ไม่มี paid membership/community ที่ไม่ได้รองรับ; หน้าเพิ่มเติมเต็มหน้า ไม่ใช่ dialog, แสดง description/links/country/join date/views เมื่อมีจริง; ไม่มี search บนหน้าเพิ่มเติม; back รักษาตำแหน่ง; share ผ่าน overflow และ Android share sheet ด้วย URL จริง; tabs Home/วิดีโอ/Shorts/Live/Playlist ตาม provider ที่รองรับ ไม่ปลอม metadata
- Takeout อยู่ใน Import/Export: เน้นนำเข้าช่อง YouTube ที่ติดตามก่อน ข้ามข้อมูลที่ไม่รองรับ นำเข้ารายการที่อ่านได้ทันที ไม่เพิ่มเมนูเกินจำเป็น; ไม่ถือว่า import สำเร็จกับทุก ZIP จนตรวจจริง
- ภาษาของเนื้อหาไทย, เสียงต้นฉบับเป็น default, related-content cards และการซ่อมข้อมูลช่องที่ติดตามอยู่ในขอบเขตที่เคยอนุมัติ v0.8.5; ตรวจ implementation ล่าสุดก่อนปรับต่อ

## 3. Architecture / engineering
Logical boundaries ไม่จำเป็นต้องสร้าง Gradle module ครบทุก directory:
- app: composition root, navigation, application state
- feature: home, shorts, subscriptions, profile, search, watch, channel, settings
- engine: extractor adapter/mapper/compatibility/errors; playback/session/stream selection/service; recommendation/candidate/ranking/diversity; prefetch/priority/budget; shorts/sequence/pagination
- core: model, network, database, cache, diagnostics, common; designsystem: theme/components
- UI -> ViewModel -> Use case เมื่อ logic ซับซ้อน -> Repository -> adapter/local store; ไม่ cyclic dependencies, ไม่ให้ model/UI ผูก NewPipe-specific type; แบ่งตามความรับผิดชอบ ไม่สร้างไฟล์ว่างหลอกความคืบหน้า
- Extractor: pin dependency version/source commit ใน version catalog; ไม่ใช้ floating latest/+; แก้ adapter/mapper เป็นจุดแรก; เปลี่ยน provider ผ่าน composition root; ตรวจ upstream API/fixtures/license ก่อนอัปเดต; https://github.com/TeamNewPipe/NewPipeExtractor (GPL-3.0-or-later ตามเอกสาร upstream; ตรวจ license obligations ก่อนเผยแพร่)
- Feed: cache-first เมื่อมี, refresh/pagination/dedupe/stable IDs, loading/empty/error ที่ตรงจริง; cache แยก metadata/thumbnails/media กับ permanent data, จำกัด size/TTL, stream URL หมดอายุ resolve ใหม่
- Priority: playback ปัจจุบัน > next clip > thumbnails/feed ใกล้หน้าจอ > งานไกล; จำกัด concurrency/bytes, ยกเลิก stale work, ลดงานเมื่อ network/battery/RAM จำกัด
- Shorts: sequence state แยกจาก UI, current ID/cursor, de-duplication, offscreen stop, player เดียวเป็นฐานก่อน benchmark; กระจายช่องไม่ติดกันเมื่อมีทางเลือก เว้นช่องเดิม 3 คลิปเมื่อทำได้, rolling 10 ไม่เกิน 2 เมื่อทำได้, ผ่อนเฉพาะ inventory จำกัด; ทำงานข้าม batch แม้ปิด learning
- Diagnostics: structured events, subsystem, error category, context/elapsed time, redacted data; ไม่ log tokens หรือ URL query ที่มีข้อมูลละเอียด; แยก extraction/network/player/storage/UI errors; ให้ trace ต้นเหตุได้โดยไม่ซ่อน failure
- Startup: initialize งานจำเป็นเท่านั้น ไม่บล็อก UI ด้วย network ทุกระบบ; วัด cold start, first frame, p95, buffering, jank, RAM, data, battery บนอุปกรณ์จริงก่อนอ้าง performance

## 4. Local data / recommendation
- Room สำหรับ structured data, DataStore สำหรับ settings, cache แยกจากข้อมูลถาวร; schema จริงให้ตรวจ repo
- รักษา subscriptions/groups, watch/search history, playlists, likes, watch later, progress, settings, interest profile และ downloads; migrations explicit, export schema, test upgrade paths รวม skip versions; ห้าม destructive fallback สำหรับ user data; backup versioned และ test restore
- Privacy controls: ลบ/หยุดบันทึก history, หยุด learning, reset interest, not interested, block channel; explicit preference แยก inferred interest
- Pipeline แนวทาง: profile -> candidate generation -> features -> personalized ranking -> re-ranking/diversity -> feed -> local feedback. ไม่อ้างว่านี่คือสูตร YouTube จริง
- Signals: impression ที่เห็นจริง, click, actual watch duration/completion, intentional replay, subscription, like/dislike, save, search, skip, not interested, blocked channel; แยก long-form/Shorts; ไม่นับ buffering/seek/pause/prefetch/autoplay loop เป็น intentional engagement; network failure ไม่ใช่ negative feedback; dedupe/normalize
- ค่าทดลองจาก design เดิม (ไม่ใช่การรับรอง implementation): subscribe +10, like +8, near completion +6, save +5, intentional replay +4, search +3, open +1, immediate Shorts skip -2, dislike -8, not interested -12, block hard filter; decay W0*2^(-t/H), H 7/90 วันเป็นค่าตั้งต้น; ไม่ decay explicit block/subscription จนหายเอง
- Home candidate pool ตั้งต้น 35% related, 25% subscriptions, 20% topics search, 10% trending/explore sources, 10% novel; ปรับ quota ตาม source availability; ไม่ใช่สัดส่วนฟีดจริงหรือ requirement ให้คงตัวเลขตลอด
- อ้างอิงแนวทาง: https://research.google/pubs/deep-neural-networks-for-youtube-recommendations/ ; https://research.google/pubs/recommending-what-video-to-watch-next-a-multitask-ranking-system/ ; https://blog.youtube/inside-youtube/on-youtubes-recommendation-system/ ; https://support.google.com/youtube/answer/11914225/

## 5. ความรู้จากการศึกษา YouTube 21.47.483
แหล่ง: รายงาน static APK analysis ฉบับเดิม (ไม่ใช่ source code Google และไม่ใช่ runtime benchmark); แยกหลักฐานจากข้อสันนิษฐาน:
1. Extractor: พบการอ่าน StreamingData และ offline playability; TTL/protocol ที่แท้จริงยังไม่ทราบ
2. Shorts sequence: พบ save/restore prev,next,refresh,soft refresh,end-of-sequence,tracking params ใน Bundle; ไม่ยืนยัน queue size หรือ player pool
3. Prefetch: พบ future cancellation และ SabrPrefetchController, thumbnail preloader, HomePrefetchTaskRunner; ไม่ทราบ byte budget/policy ทุกเส้นทาง
4. Player/buffer: พบ buffer discard/clear/preRelease, Java/C++ proxy และ media native dependencies; ไม่ยืนยันจำนวน decoder/player หรือ thresholds
5. Network: พบ Cronet request builder, cache control, bandwidth sample tracker; ไม่ทราบ actual protocol/bitrate formula
6. Recovery: พบ config maximumConsecutiveSkippedUnplayableVideos และ error strings; ไม่ยืนยัน threshold/retry exact logic
7. Recommendation: พบ watch-time segment construction; ไม่ทราบ server-side ranking/feedback weights
8. Cache: พบ HomeBrowseDiskCachePayload.pb, disk preload และ media cache classes; ไม่ทราบ eviction/TTL/size
9. Memory: พบ trim-memory dispatch, JS pressure enum, decoder buffer release; ไม่ทราบ RAM ceiling
10. UI: EML bundles 472 ไฟล์, renderer and thumbnail parsing evidence; ไม่ใช่ UI source code
11. Startup: baseline profiles, Shorts initializable, HomePrefetchScheduler references; ไม่ทราบ actual critical path/timing
12. Background: JobScheduler/WorkManager/PowerSaveMode evidence; ไม่ทราบ actual job constraints/power consumption
นำหลักการมาประยุกต์ใน YT เท่านั้น ไม่ลอก proprietary code หรืออ้างสูตรลับ/ผลประสิทธิภาพที่ยังไม่ทดสอบ รายงานเดิมไม่ได้ยืนยัน Google signing cert, ไม่ได้รันบนเครื่องจริง, ไม่ได้ full decompile/call graph/native disassembly

## 6. ประวัติและบทเรียน
- Handoff v1.0–v3.0: v3.0 (13 ธ.ค. 2026) บันทึก main v0.8.0, PR #16 CI ผ่านแต่ยังไม่ merge ในเวลานั้น; เป็นประวัติ ไม่ใช่สถานะปัจจุบัน
- v0.7.1: เจ้าของรายงาน device test 10/10 รวม update continuity, relative scrubbing, mini player/fullscreen; ไม่ครอบคลุมรุ่นถัดไป
- v0.8.0 Phase 7 Shorts & Prefetch: signed แล้ว แต่พบคลิปต่างกันจากช่องเดียวกันติดกัน; ไม่ผ่านการตรวจรับสุดท้าย; PR #15 ปิดโดยไม่ merge เพราะแก้หน้าช่องก่อนฟัง requirement ครบ
- v0.8.1: ปรับ Shorts diversity, channel, search suggestions/history (PR #16); signed ตามบันทึกเดิม แต่ต้องทดสอบมือถือ
- v0.8.2: Takeout ZIP หลายไฟล์, settings/search, captions, adaptive audio; รูปแบบ Takeout จริงยังต้องตรวจ
- v0.8.3: ขอบเขตอนุมัติ preserve screen state, ป้องกัน Shorts ดูแล้วซ้ำข้าม restart, refresh Home, simplify Takeout; signed ตามบันทึกเดิม แต่ device/Takeout acceptance ค้าง
- v0.8.5: ขอบเขต UI โค้งมนไม่รก, related cards, channel/Shorts, long-press delete search, Thai content language, original audio default, ปรับข้อมูลช่องที่ติดตาม
- v0.8.6: เคยติด lint และแก้ต่อ; release commit 29dd8a2226d9ac5b8b7b41eb54b0af56ed9acd33
- v0.9.0: signed candidate ตามประวัติ; release commit 4f080f3c0dabb2f5277889484ea595a1b1adb3bc
- v0.9.1: release commit 30018791d8b63a822be82a6ae1b2c8130afa7772; versionCode 23; device acceptance ไม่ยืนยัน
- v0.9.2: รายละเอียดด้านล่าง; ไม่สรุปว่ารุ่นระหว่างทางทั้งหมดผ่าน device test
- Known gaps ให้ตรวจ repo ล่าสุด: metadata/channel playlists และ channel-scoped search, live extraction/429, Takeout real-world coverage, regression migration, performance/instrumentation; รายการจาก checkpoint เก่าอาจแก้แล้ว ไม่ถือว่ายังเสียหรือผ่านโดยไม่มีหลักฐาน

## 7. v0.9.2 scope ที่อนุมัติและ implementation ตาม PR #24
อ้างอิงหลัก: https://github.com/zzeehhqo59-png/YT/pull/24 และ docs/V0_9_2_SHORTS.md ที่ commit c36f0d0549513cb9981905ef1c15cc134ccc3d00
- One player; plan window 1/2/3, TTL 60s, ไม่มี artificial delay 1s; promote running/completed plan, abandon stale/unstarted; prioritize playback แต่ NewPipe globally serialized และ blocking request ที่เริ่มแล้วอาจยกเลิกทันทีไม่ได้
- Byte warming: initial video 512 KiB + audio 96 KiB สำหรับ HTTPS googlevideo progressive/merged ที่รองรับ; balanced 1 / fast สูงสุด 2 / saver 0 clips; single IO lane, temporary LRU 24 MiB, hashed URL key, cache read + network fallback; adaptive manifest ไม่ byte-warm; ไม่รับรอง decoded first frame หรือ seamless ทุกคลิป; master prefetch off ปิด speculative requests
- Publish first eligible batch ทันที, load more เมื่อเหลือ 5 clips, หยุด auto-retry เมื่อไม่มี eligible ใหม่หรือ rate limit; retain unconsumed candidates เมื่อออก global Shorts และ recheck exposure เมื่อกลับ; max 300/session แล้ว explicit refresh; channel Shorts เปิดตรงได้
- Quality แยก Wi-Fi/other สำหรับ normal/Shorts: Auto/High/Saver/144p–2160p; normal Wi-Fi auto / mobile saver; Shorts Auto target 720p Wi-Fi / 480p other; migrate fixed quality เดิมไปสี่ค่า; override per clip; adaptive cap เมื่อ network เปลี่ยน ส่วน fixed ใช้ next clip; saver เป็น preference ไม่ใช่ hard byte cap; preload default balanced แยก network
- Independent Room anti-repeat DB: primary key video ID + timestamp, bounded lookup; migrate exposure/available learned/history Shorts IDs หนึ่งครั้ง; ไม่ทำลาย library DB; default on/no expiry, 7/30/90/365 days หรือ no expiry; window ย้อนกลับได้, disable หยุด mark/filter, clear แยกและไม่ reimport หลัง clear; บันทึก settled openings ไม่ใช่ proof of complete watch; direct channel viewing ไม่บล็อก; reupload คนละ ID อาจซ้ำได้
- Exploration slider 35% default, Explore 85%, เปลี่ยน weight/quota/topic จริง ไม่ใช่การรับรองสัดส่วนฟีด, refresh generation, reset recent influence 14 วัน ลด implicit watch/search เดิม รักษา likes/subscriptions และเรียนรู้ใหม่ได้
- CI แรกติด lint: watch library standalone Manifest ขาด ACCESS_NETWORK_STATE; commit c36f0d0 เพิ่ม permission เท่านั้น ไม่รื้อ Shorts
- Acceptance checklist: upgrade v0.9.1 และตรวจ library/downloads; cold first frame/rapid swipes Wi-Fi/mobile median+p95/buffering/data เทียบ v0.9.1; ไม่ competing audio/crash; 429 cooldown; network switch/fixed/adaptive/override; anti-repeat ข้ามลบ history/restart/disable/expiry/clear/learning-off; direct channel; refresh/exploration/reset; memory pressure/screen-off/background/slow network/master prefetch off. ยังไม่มีผลวัดจริงในเอกสาร candidate

## 8. SOP release / signing (บังคับ)
อ้างอิง docs/SIGNING.md, docs/AUTOMATED_RELEASE.md, .github/workflows/signed-release.yml บน main; ตรวจ workflow จริงก่อนทำ
1. หลังได้รับอนุมัติ scope: ตรวจ main, branch, code, versionName/code, diff/dependencies, push/PR; docs/infrastructure อย่างเดียวไม่ bump app version
2. Push CI สร้าง unsigned release/debug/reports/schema, tests/lint; PR CI เป็น gate แยก ต้องตรวจทั้งคู่ success สำหรับ exact approved SHA, event, repo, attempt, artifacts; head เปลี่ยนต้องตรวจใหม่
3. ผู้ช่วยดำเนินการ Explicit exact-head approval ผ่าน .github/release-candidate.json (PR/head/expected base/version) ตาม trusted integration หลังตรวจ CI และ scope ที่เจ้าของสั่งแล้ว ไม่ถามอนุมัติ Build/Merge/Signing ซ้ำ; ไม่ bypass หรือ merge PR ที่ไม่ได้รับอนุมัติ scope
4. Trusted integration squash merge candidate ที่อนุมัติ; reuse unsigned release เมื่อ approved tree ตรง merged tree ยกเว้น approval record; dispatch signing ด้วย source_run_id; หากไม่เข้าเงื่อนไขให้ใช้ trusted main fallback ตาม workflow หลังตรวจเหตุผล ไม่ build ซ้ำโดยไม่จำเป็น
5. Prepare verify repo/workflow/run/head/attempt/merged provenance/archive digest/size/APK SHA-256/entries. Isolated signing job บน main ใน production-signing environment รับ verified input เท่านั้น ไม่ checkout source หรือเรียก Gradle; align/sign/verify package/version/cert; ไม่เปิดเผย secrets; ตรวจ fingerprint เดิม (YT_CERT_SHA256)
6. ตรวจ artifact yt-signed-production-<run_id> ยังไม่หมดอายุ พร้อม checksum/cert/provenance จาก log; ส่งลิงก์จริงและ known issues; ไม่ส่ง unsigned/debug เป็น update
7. เจ้าของติดตั้งทับและทดสอบ regression, data retention, feature acceptance; หาก fail ให้แก้ใน scope และไม่ปิดงาน
สถานะ: Planning -> Developing -> CI Passed -> Merged -> Signed Candidate -> Acceptance Pending -> Accepted เฉพาะเจ้าของยืนยัน; Changes Requested ถ้ามีปัญหา. CI สีเขียวไม่พิสูจน์ runtime/UX/performance

## 9. Checkpoint GitHub ที่ตรวจสด 14 ธ.ค. 2026
- PR #24: closed, merged = true; approved head c36f0d0549513cb9981905ef1c15cc134ccc3d00
- Approval record commit 9785de161a732ea67d0ed8264653484f33ba0bd6
- Push CI #523: success https://github.com/zzeehhqo59-png/YT/actions/runs/49198747417
- PR CI #524: success https://github.com/zzeehhqo59-png/YT/actions/runs/49198755056
- Merged SHA 5fcc62c44b978c5241ff29ead63eb7559181d2ac
- Signed production workflow #18: success https://github.com/zzeehhqo59-png/YT/actions/runs/49199535010
- Artifact yt-signed-production-49199535010 ID 16711073848, expired=false ณ เวลาตรวจ: https://github.com/zzeehhqo59-png/YT/actions/runs/49199535010/artifacts/16711073848
- Artifact archive digest SHA-256 82e58fd3347bbcbc5f27076eb9e5b99b9080c9ec6494443ce6d0159795768b58 (ไม่ใช่ APK checksum); expiration 2026-12-28T02:36:50Z. ตรวจใหม่ก่อนแจก; รอบจัดทำเอกสารตรวจ workflow/artifact metadata ไม่ได้เปิด APK หรือ verify cert ด้วยตนเอง
- สถานะ Acceptance Pending: ไม่มีหลักฐานว่า v0.9.2 ทดสอบบนมือถือแล้ว ขั้นต่อไปตรวจ provenance/signing log, ส่ง candidate และรับผลจากเจ้าของ ไม่เริ่ม feature ใหม่เอง
- เอกสารนี้อยู่ branch docs/project-knowledge เพื่อไม่เปลี่ยน release/main หรือ approval record; ไม่ได้แก้ source code, signing หรือ version

## 10. แหล่งและข้อจำกัด
สรุปจากเอกสารส่งต่อ YT_Project_Handoff_TH v1.0/v2.0/v3.0 (ฉบับ v3.0 เป็นหลัก), YouTube_21.47.483_Knowledge_TH (static analysis), บริบทคำสั่งเจ้าของที่เรียกคืนได้บางส่วน, GitHub PR/commit/workflow และ docs/V0_9_2_SHORTS.md ที่ตรวจแล้ว เอกสารนี้เก็บสาระหลัก ไม่ใช่สำเนาทุกข้อความหรือทุกไฟล์ ZIP; ส่วนที่ไม่ได้ยืนยันจากแชตหรือ implementation จริงระบุเป็นแนวทาง/ประวัติ/งานตรวจต่อ ไม่ควรตีความว่าได้รับอนุมัติเพิ่ม
