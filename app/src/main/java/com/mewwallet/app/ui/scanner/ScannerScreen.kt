package com.mewwallet.app.ui.scanner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mewwallet.app.R
import com.mewwallet.app.data.entity.*
import com.mewwallet.app.data.repository.*
import com.mewwallet.app.domain.model.*
import com.mewwallet.app.domain.usecase.*
import com.mewwallet.app.ui.MainViewModel
import com.mewwallet.app.ui.components.*
import com.mewwallet.app.ui.mascot.*
import com.mewwallet.app.ui.theme.*
import java.time.LocalDate
import java.time.YearMonth
import android.Manifest
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mewwallet.app.service.ocr.ImageLoader
import com.mewwallet.app.ui.transactions.SuggestCategory
import com.mewwallet.app.ui.transactions.TxDetails
import com.mewwallet.app.ui.transactions.TypePicker

@Composable
fun ScannerScreen(vm: MainViewModel, svm: ScannerViewModel, go: (String) -> Unit, home: () -> Unit) {
    val state by svm.state.collectAsState(); val context = LocalContext.current
    var camera by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { svm.addPictures(it) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) camera = true else vm.say(t("ยังไม่ได้อนุญาตกล้อง เลือกรูปจากแกลเลอรีแทนได้นะ", "Camera not allowed. You can choose a picture instead.")) }
    if (camera) { CameraView(onClose = { camera = false }, onError = { camera = false; vm.say(t("เปิดกล้องไม่สำเร็จ", "The camera could not start")) }) { camera = false; svm.addPhoto(it) }; return }
    when (val s = state) {
        ScanState.Idle -> Page(t("สแกนสลิป", "Scan slip"), null) {
            EmptyState(Mood.THINKING, t("ส่งสลิปมาให้น้องเหมียวอ่านได้เลย", "Give Mew Cat a slip to read"), t("อ่านในเครื่องนี้เท่านั้น ไม่ส่งรูปออกไปไหน", "Read on this phone only. Pictures never leave it."))
            PrimaryButton(t("🖼️ เลือกจากแกลเลอรี", "🖼️ Choose from gallery")) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            SecondaryButton(t("📷 ถ่ายรูปสลิป", "📷 Take a photo")) { if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera = true else ask.launch(Manifest.permission.CAMERA) }
            Notice(t("เร็วกว่านั้น: ในแอปธนาคาร กดแชร์สลิป แล้วเลือก MewWallet", "Even faster: press share on the slip in your bank app and choose MewWallet"))
        }
        is ScanState.Working -> Page(t("กำลังอ่านสลิป", "Reading"), { svm.reset() }) { EmptyState(Mood.THINKING, t("น้องเหมียวกำลังเพ่งอยู่นะ… (${s.number}/${s.total})", "Mew Cat is looking closely… (${s.number}/${s.total})")); LinearProgressIndicator(Modifier.fillMaxWidth()); Skeleton(120.dp) }
        is ScanState.Failed -> Page(t("สแกนสลิป", "Scan slip"), { svm.reset() }) { EmptyState(Mood.ERROR, t("อ่านไม่สำเร็จ", "Could not read it"), s.message); PrimaryButton(if (s.more) t("ไปรูปถัดไป", "Next picture") else t("ลองใหม่", "Try again")) { svm.next() }; SecondaryButton(t("กรอกเอง", "Enter by hand")) { svm.reset(); go("edit/0/EXPENSE") } }
        is ScanState.Finished -> Page(t("สแกนสลิป", "Scan slip"), null) { Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { PopCat(Mood.HAPPY, 180.dp); Text(t("บันทึกแล้ว ${s.saved} รายการ ♡", "${s.saved} saved ♡"), style = MaterialTheme.typography.titleLarge) }; PrimaryButton(t("กลับหน้าหลัก", "Home")) { svm.reset(); home() }; SecondaryButton(t("สแกนต่อ", "Scan more")) { svm.reset() } }
        is ScanState.Review -> SlipReview(vm, svm, s)
    }
}

@Composable
private fun SlipReview(vm: MainViewModel, svm: ScannerViewModel, s: ScanState.Review) {
    val w by vm.wallet.collectAsState(); val d = s.scan.data
    var keep by rememberSaveable(s.scan.hash) { mutableStateOf(false) }; var dup by remember(s) { mutableStateOf(s.duplicate.takeIf { it !is DuplicateResult.Distinct }) }; var working by remember(s) { mutableStateOf(false) }
    val picture = remember(s) { ImageLoader.transform(s.scan.bitmap, 0f, minOf(1f, 1000f / maxOf(s.scan.bitmap.width, s.scan.bitmap.height))).asImageBitmap() }
    fun run(block: suspend () -> Unit) { if (working) return; working = true; vm.act(moneyChanged = true) { try { block() } finally { working = false } } }
    fun save(sure: Boolean) { s.form.problem()?.let { vm.say(it); return }; run { val r = svm.save(s, keep, sure); if (r is DuplicateResult.Distinct) svm.next() else dup = r } }
    BackHandler { svm.reset() }
    Page(t("ตรวจสลิป", "Check slip") + if (s.total > 1) " ${s.number}/${s.total}" else "", { svm.reset() }, bottom = {
        Row(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.total > 1) SecondaryButton(t("ข้าม", "Skip"), Modifier.weight(.6f)) { svm.next() }
            PrimaryButton(t("บันทึก", "Save"), Modifier.weight(1f), enabled = !working) { save(false) }
        }
    }) {
        Image(picture, t("รูปสลิป", "Slip picture"), Modifier.fillMaxWidth().heightIn(max = 300.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant))
        MewCard {
            Row(verticalAlignment = Alignment.CenterVertically) { MewCat(if (d.confidence >= 70) Mood.HAPPY else if (d.confidence >= 40) Mood.THINKING else Mood.ERROR, 50.dp); Column(Modifier.padding(start = 12.dp)) {
                Text(when { d.confidence >= 70 -> t("อ่านได้ค่อนข้างชัด (${d.confidence}%)", "Read quite clearly (${d.confidence}%)"); d.confidence >= 40 -> t("อ่านได้บางส่วน (${d.confidence}%)", "Partly read (${d.confidence}%)"); else -> t("อ่านได้น้อยมาก (${d.confidence}%)", "Hardly readable (${d.confidence}%)") }, style = MaterialTheme.typography.titleMedium)
                Text(t("แอปอ่านจากรูปเท่านั้น ไม่ได้ยืนยันกับธนาคาร", "Read from the picture only, not confirmed with the bank"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            Spacer(Modifier.height(8.dp))
            fun side(name: String?, bank: Bank?, acc: String?) = listOfNotNull(name, bank?.let(::bankLabel), acc).joinToString(" · ").ifEmpty { null }
            val missing = t("อ่านไม่ได้", "not readable")
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(t("🏦 สลิปจาก", "🏦 Slip from") to (d.issuer?.let(::bankLabel) ?: t("ไม่แน่ใจ", "Not sure")), t("📅 วันที่โอน", "📅 Paid on") to (d.date?.let { ThaiDates.format(it, !Lang.english) } ?: t("อ่านไม่ได้", "Not readable"))).forEach { (k, v) ->
                    Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp)) { Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer); Text(v, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                }
            }
            listOf(t("จำนวนเงิน", "Amount") to d.amountSatang?.let(Money::formatBaht), t("วันที่", "Date") to d.date?.let { ThaiDates.format(it, !Lang.english) }, t("เวลา", "Time") to d.time?.let(ThaiDates::formatTime), t("จาก", "From") to side(d.senderName, d.fromBank, d.senderAccount), t("ถึง", "To") to side(d.receiverName, d.toBank, d.receiverAccount), t("บันทึกช่วยจำ", "Memo") to (d.memo ?: t("ไม่มี", "None")), t("เลขอ้างอิง", "Reference") to d.referenceId, t("ค่าธรรมเนียม", "Fee") to d.feeSatang?.let(Money::formatBaht), t("QR บนสลิป", "Slip QR") to if (d.qr != null) t("อ่านได้ (ไม่ใช่การยืนยันว่าจริง)", "Read (not proof it is genuine)") else null)
                .forEach { (k, v) -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(k, Modifier.weight(.35f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v ?: missing, Modifier.weight(.65f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, color = if (v == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface) } }
        }
        if (d.dateFromReference) Notice(t("วันที่บนสลิปอ่านไม่ชัด จึงใช้วันที่จากเลขอ้างอิง ช่วยตรวจด้วยนะ", "The printed date was unclear, so it comes from the reference number. Please check it."), "📅")
        if (d.date == null) Notice(t("อ่านวันที่ไม่ได้ ตอนนี้ใส่เป็นวันนี้ไว้ก่อน ช่วยตรวจด้วยนะ", "The date was not readable, so today is filled in. Please check it."), "📅")
        if (s.form.type == null) Notice(t("ยังไม่รู้ว่าบัญชีไหนเป็น\u200Bของ\u200Bมิว เลือกเองได้เลยว่าเป็นรายรับหรือรายจ่าย (ใส่เลขท้ายในหน้าบัญชี ครั้งหน้าแอปจะรู้เอง)", "I can't tell which account is yours, so please choose. Add the visible digits to your account and I will know next time."), "🤔")
        if (w.accounts.none { !it.archived }) Notice(t("สร้างบัญชีก่อนบันทึกนะ ที่ ตั้งค่า > บัญชี", "Create an account first in Settings > Accounts"), "👛")
        SuggestCategory(s.form, vm); TypePicker(s.form)
        MoneyField(s.form.amount, t("จำนวนเงิน (บาท)", "Amount (THB)")) { s.form.amount = it }
        if (s.form.type != TxType.TRANSFER && s.form.feeSatang > 0) MoneyField(s.form.fee, t("ค่าธรรมเนียม บันทึกแยกเป็นรายจ่าย", "Fee, saved as its own expense")) { s.form.fee = it }
        TxDetails(s.form, w, vm, imageRow = false)
        val note = s.form.note.trim(); val type = s.form.type
        if (note.length in 2..30 && (type == TxType.EXPENSE || type == TxType.INCOME) && w.category(s.form.category)?.code?.startsWith("uncat") != false)
            SecondaryButton(t("➕ สร้างหมวด “$note”", "➕ Create category “$note”"), enabled = !working) { run { s.form.category = vm.repo.createCategory(note, type); s.form.categoryTouched = true } }
        SwitchRow(t("เก็บรูปสลิปไว้ด้วย", "Keep the slip picture"), t("เข้ารหัสไว้ในแอป ถ้าไม่เปิดจะไม่เก็บรูป", "Encrypted inside the app. Off means not stored."), keep) { keep = it }
    }
    val old = when (val x = dup) { is DuplicateResult.Same -> x.existing; is DuplicateResult.Possible -> x.existing; else -> null }
    if (old != null) AlertDialog(onDismissRequest = { dup = null }, title = { Text(if (dup is DuplicateResult.Same) t("สลิปนี้เคยบันทึกแล้ว", "Already recorded") else t("อาจเป็นรายการเดียวกัน", "Maybe the same payment")) }, text = {
        Column { Text(t("มีรายการนี้อยู่แล้ว:", "You already have:")); TxRow(old, w) {}; Text(t("ถ้าเป็นรายการเดียวกัน แอปจะเติมรายละเอียดจากสลิปให้โดยไม่นับเงินซ้ำ", "If it is the same, the slip only adds details and the money is not counted again"), style = MaterialTheme.typography.bodySmall) }
    }, confirmButton = { TextButton(onClick = { dup = null; run { svm.mergeInto(s, old, keep); svm.next() } }) { Text(t("รายการเดียวกัน", "Same one")) } }, dismissButton = { TextButton(onClick = { dup = null; save(true) }) { Text(t("คนละรายการ บันทึกเลย", "Different, save it")) } })
}

@Composable
private fun CameraView(onClose: () -> Unit, onError: () -> Unit, onPhoto: (ByteArray) -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context) }; val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }; var taking by remember { mutableStateOf(false) }
    val worker = remember { Executors.newSingleThreadExecutor() }
    BackHandler(onBack = onClose)
    DisposableEffect(owner) {
        val main = ContextCompat.getMainExecutor(context); val future = ProcessCameraProvider.getInstance(context); var provider: ProcessCameraProvider? = null; var gone = false
        future.addListener({
            if (!gone) try { val p = future.get(); provider = p; val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }; p.unbindAll(); p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture) } catch (_: Exception) { onError() }
        }, main)
        onDispose { gone = true; provider?.unbindAll(); worker.shutdown() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Text(t("วางสลิปให้เต็มกรอบ แสงสว่างพอ", "Fill the frame with the slip in good light"), Modifier.align(Alignment.TopCenter).statusBars().padding(20.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x99000000)).padding(10.dp), color = Color.White)
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(28.dp)) { MewIcon(R.drawable.ic_close, t("ปิดกล้อง", "Close camera"), tint = Color.White, size = 32.dp) }
        Button(enabled = !taking, onClick = {
            taking = true
            val main = ContextCompat.getMainExecutor(context)
            capture.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    // The photo stays in memory, already turned upright. Nothing is written to the gallery.
                    val bytes = try {
                        image.use { p -> ByteArrayOutputStream().also { ImageLoader.transform(p.toBitmap(), p.imageInfo.rotationDegrees.toFloat(), 1f).compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray() }
                    } catch (_: OutOfMemoryError) { null } catch (_: RuntimeException) { null }
                    main.execute { if (bytes != null) onPhoto(bytes) else onError() }
                }
                override fun onError(exception: ImageCaptureException) { main.execute { onError() } }
            })
        }, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).size(78.dp), shape = CircleShape) { MewIcon(R.drawable.ic_camera, t("ถ่ายรูป", "Take photo"), tint = MaterialTheme.colorScheme.onPrimary, size = 32.dp) }
    }
}
