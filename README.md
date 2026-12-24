# MewWallet ♡

กระเป๋าเงินคู่ใจของมิว — แอป Android (Kotlin + Jetpack Compose) สำหรับจดรายรับ–รายจ่าย ข้อมูลทั้งหมดอยู่ในมือถือ อินเทอร์เน็ตใช้แค่เช็กและโหลดเวอร์ชันใหม่

![Mew Cat](docs/mascots.png)

> **สถานะ:** build ผ่านและทดสอบบนเครื่องจำลอง Android 8 และ 15 แล้ว ยังไม่ได้ทดสอบกับมือถือหรือธนาคารจริง ดู [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md)

## สร้าง APK

### วิธี A: GitHub Actions (ไม่ต้องลงโปรแกรม)

1. สร้าง repository แบบ **Private** แล้ว push โปรเจกต์นี้ขึ้นไป (รวมโฟลเดอร์ `.github`)
2. เปิดแท็บ **Actions** > **Build APK** รอจนเสร็จ
3. ดาวน์โหลด `MewWallet-debug-apk` ข้างในคือ `app-debug.apk`

### วิธี B: คอมพิวเตอร์

ติดตั้ง Android Studio รุ่นที่รองรับ AGP 8.13 เปิดโฟลเดอร์นี้ รอ Sync แล้วกด Run หรือใช้คำสั่ง (JDK 17 ขึ้นไป และ Android SDK 36):

```
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew connectedDebugAndroidTest   # ต้องต่อมือถือหรือ emulator
```

APK อยู่ที่ `app/build/outputs/apk/debug/app-debug.apk`

## ติดตั้งบนมือถือในประเทศไทย

ตั้งแต่ 30 ก.ย. 2026 มือถือ Android ที่ผ่านการรับรองในไทยจะไม่ให้ติดตั้งแอปจากผู้พัฒนาที่ไม่ได้ลงทะเบียนด้วยวิธีปกติ ทางเลือกคือ:

| วิธี | เหมาะกับ |
| --- | --- |
| บัญชีผู้พัฒนาแบบ Limited distribution (ฟรี จำกัด 20 เครื่อง) | มอบให้มิวใช้ระยะยาว |
| Advanced flow บนมือถือของมิว (ตั้งครั้งเดียว ต้องรอ 24 ชั่วโมง) | ไม่อยากสมัครบัญชี |
| `adb install app-debug.apk` จากคอมพิวเตอร์ | ติดตั้งให้เองกับมือ |

ข้อมูลล่าสุด: https://developer.android.com/developer-verification

## เปิดระบบอ่านแจ้งเตือนธนาคาร

1. ใน MewWallet ไปที่ ตั้งค่า > บัญชี ใส่เลขท้าย 3–4 ตัวที่เห็นในแจ้งเตือนหรือสลิป
2. ตั้งค่า > ระบบอัตโนมัติ > เปิดสิทธิ์ ถ้าสวิตช์เป็นสีเทา ให้ไปที่ ข้อมูลแอป > ⋮ > อนุญาตการตั้งค่าที่จำกัด
3. กด “เลือกแอป” เลือกแอปธนาคารที่ติดตั้งในเครื่อง แล้วเปิด “อ่านแจ้งเตือนธนาคาร”
4. ใช้แบบรอตรวจไปก่อน เมื่อเห็นว่าอ่านถูกสม่ำเสมอค่อยเปิด Auto Save

## Signed Release APK

```
keytool -genkeypair -v -keystore mewwallet-release.jks -alias mewwallet -keyalg RSA -keysize 4096 -validity 10950
```

สร้าง `keystore.properties` ที่โฟลเดอร์หลัก (ไฟล์นี้และ `.jks` อยู่ใน .gitignore แล้ว ห้ามอัปโหลด):

```
storeFile=mewwallet-release.jks
storePassword=...
keyAlias=mewwallet
keyPassword=...
```

จากนั้นรัน `./gradlew assembleRelease` ไฟล์อยู่ใน `app/build/outputs/apk/release/`

- เก็บ keystore และรหัสผ่านสำรองไว้ ถ้าหาย จะอัปเดตทับแอปเดิมไม่ได้
- Debug กับ Release ใช้กุญแจคนละดอก ติดตั้งทับกันไม่ได้ ให้สำรองข้อมูลในแอปก่อนเปลี่ยน แล้วค่อยกู้คืน
- กุญแจทดสอบ `keystore/mewwallet-debug.p12` ไม่อยู่ใน repository GitHub Actions ดึงจาก secret `DEBUG_KEYSTORE_BASE64` ห้าม commit ไฟล์นี้

## สิทธิ์และไลบรารี

สิทธิ์ที่ขอ: กล้อง (ตอนถ่ายสลิป), การแจ้งเตือน, อ่านการแจ้งเตือน (เปิดเอง)

ไลบรารีหลัก: AndroidX, SQLCipher, Tesseract4Android, ZXing, PdfBox-Android ฟอนต์ Noto Sans Thai (SIL OFL 1.1 ใน `licenses/`) โมเดล OCR จาก tesseract-ocr/tessdata_fast (Apache 2.0) ภาพมาสคอตและโลโก้วาดใหม่จาก `tools/make_art.py`

## ปล่อยอัปเดต

แอปอ่าน `latest.json` จาก repository แบบ Public ชื่อ `MewWallet-app` (มีแค่ไฟล์ APK กับ `latest.json`)

1. เพิ่ม `versionCode` และ `versionName` ใน `app/build.gradle.kts` ถ้าแก้ตารางฐานข้อมูลต้องมี Migration
2. build Release แล้วเซ็นด้วยกุญแจดอกเดิม (`mewwallet-debug.p12`) เท่านั้น
3. วาง APK และ `latest.json` (`versionCode`, `versionName`, `apk`, `sha256`, `size`, `notes`) ใน `MewWallet-app`
