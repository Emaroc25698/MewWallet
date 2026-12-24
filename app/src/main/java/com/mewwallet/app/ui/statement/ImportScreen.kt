package com.mewwallet.app.ui.statement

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
import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.AndroidViewModel
import com.mewwallet.app.backup.LoadedStatement
import com.mewwallet.app.backup.StatementLoader
import com.mewwallet.app.graph
import com.mewwallet.app.service.parser.Field
import com.mewwallet.app.service.parser.StatementParser
import com.mewwallet.app.service.parser.StatementResult
import com.mewwallet.app.service.parser.StatementRow
import com.mewwallet.app.ui.transactions.AccountPicker
import com.mewwallet.app.utils.sha256
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ImportViewModel(app: Application) : AndroidViewModel(app) {
    var file by mutableStateOf<LoadedStatement?>(null)
    var map by mutableStateOf<Map<Field, Int>>(emptyMap())
    var header by mutableIntStateOf(0)
    var account by mutableStateOf<Long?>(null)
    var result by mutableStateOf<StatementResult?>(null)

    suspend fun load(uri: Uri, password: String) {
        val f = withContext(Dispatchers.IO) { StatementLoader.load(getApplication(), uri, password) }
        file = f; if (f is LoadedStatement.Table) { map = f.map; header = f.header }; recompute()
    }

    suspend fun recompute() { result = when (val f = file) { is LoadedStatement.Table -> withContext(Dispatchers.Default) { StatementParser.read(f.rows, header, map) }; is LoadedStatement.Ready -> f.result; null -> null } }

    suspend fun import(rows: List<StatementRow>, accountId: Long): Triple<Int, Int, Int> {
        val repo = requireNotNull(getApplication<Application>().graph).repository; val seen = HashMap<String, Int>()
        // Two identical lines in one file are two payments, so the repeat number is part of the identity.
        val ids = rows.map { r -> val k = "$accountId|${r.type}|${r.amountSatang}|${r.time}|${r.description}|${r.balance}"; val n = (seen[k] ?: 0) + 1; seen[k] = n; sha256("statement|$k|$n") }
        val items = rows.map { r -> TransactionEntity(type = r.type, amountSatang = r.amountSatang, accountId = accountId, categoryId = repo.suggestCategory(r.type, r.description)?.id, description = r.description.ifBlank { null }, transactionTime = r.time, source = TxSource.STATEMENT, confidenceScore = if (r.hasTime) 95 else 85) }
        return repo.importStatement(items, ids)
    }
}

private fun label(f: Field) = when (f) { Field.DATE -> t("วันที่", "Date"); Field.TIME -> t("เวลา", "Time"); Field.DESCRIPTION -> t("รายละเอียด", "Description"); Field.MONEY_IN -> t("เงินเข้า", "Money in"); Field.MONEY_OUT -> t("เงินออก", "Money out"); Field.SIGNED_AMOUNT -> t("จำนวนเงิน (ช่องเดียว ติดลบ = ออก)", "Amount (one column, negative = out)"); Field.BALANCE -> t("ยอดคงเหลือ", "Balance") }

@Composable
fun ImportScreen(vm: MainViewModel, ivm: ImportViewModel, back: () -> Unit) {
    val w by vm.wallet.collectAsState(); var password by remember { mutableStateOf("") }; var working by remember { mutableStateOf(false) }; var done by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    fun run(block: suspend () -> Unit) { if (working) return; working = true; vm.act { try { block() } finally { working = false } } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) run { ivm.load(u, password); password = "" } }
    val open = { pick.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/pdf", "application/octet-stream")) }
    Page(t("นำเข้ารายการเดินบัญชี", "Import statement"), back) {
        if (working) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(t("กำลังอ่าน…", "Working…")) }
        done?.let { (s, m, c) -> EmptyState(Mood.HAPPY, t("นำเข้าแล้ว $s รายการ", "$s imported"), t("มีอยู่แล้ว $m · รอตรวจว่าอาจซ้ำ $c", "$m already there · $c possible duplicates to review")); PrimaryButton(t("เสร็จแล้ว", "Done"), onClick = back); return@Page }
        val file = ivm.file
        if (file == null) {
            EmptyState(Mood.THINKING, t("เลือกไฟล์จากธนาคาร", "Choose your bank's file"), t("ใช้ได้กับ CSV, XLSX และ PDF ที่มีข้อความ (ไม่ใช่ภาพสแกน)", "CSV, XLSX and text PDF (not scans)"))
            Field(password, t("รหัสผ่าน PDF (ถ้ามี ไม่ถูกเก็บไว้)", "PDF password (if any, never stored)"), keyboard = KeyboardType.Password) { password = it }
            PrimaryButton(t("เลือกไฟล์", "Choose file"), enabled = !working, onClick = open)
            Notice(t("รูปแบบไฟล์ของแต่ละธนาคารต่างกัน และยังไม่ได้ทดสอบกับไฟล์จริง ตรวจตัวอย่างก่อนนำเข้าทุกครั้งนะ", "Every bank's layout differs and none has been tested with a real file yet. Always check the preview.")); return@Page
        }
        AccountPicker(t("เป็นของบัญชีไหน", "Which account is this?"), w, ivm.account) { ivm.account = it }
        if (file is LoadedStatement.Table) MewCard {
            Text(t("จับคู่คอลัมน์", "Match the columns"), style = MaterialTheme.typography.titleMedium)
            val names = file.rows.getOrNull(ivm.header).orEmpty(); val width = file.rows.maxOf { it.size }
            Row(verticalAlignment = Alignment.CenterVertically) { Text(t("หัวตารางอยู่แถวที่ ${ivm.header + 1}", "Header is row ${ivm.header + 1}"), Modifier.weight(1f)); IconButton(onClick = { if (ivm.header > 0) { ivm.header--; run { ivm.recompute() } } }) { MewIcon(R.drawable.ic_minus, t("แถวก่อนหน้า", "Previous row")) }; IconButton(onClick = { if (ivm.header < file.rows.size - 2) { ivm.header++; run { ivm.recompute() } } }) { MewIcon(R.drawable.ic_plus, t("แถวถัดไป", "Next row")) } }
            Field.entries.forEach { f -> var openMenu by remember { mutableStateOf(false) }; Row(verticalAlignment = Alignment.CenterVertically) { Text(label(f), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Box { TextButton(onClick = { openMenu = true }) { Text(ivm.map[f]?.let { i -> names.getOrNull(i)?.ifBlank { null } ?: t("คอลัมน์ ${i + 1}", "Column ${i + 1}") } ?: t("ไม่ใช้", "None")) }
                DropdownMenu(expanded = openMenu, onDismissRequest = { openMenu = false }) { (listOf<Int?>(null) + (0 until width)).forEach { i -> DropdownMenuItem(text = { Text(if (i == null) t("ไม่ใช้", "None") else names.getOrNull(i)?.ifBlank { null } ?: t("คอลัมน์ ${i + 1}", "Column ${i + 1}")) }, onClick = { openMenu = false; ivm.map = if (i == null) ivm.map - f else ivm.map + (f to i); run { ivm.recompute() } }) } } } } }
        }
        val r = ivm.result
        if (r != null) {
            MewCard { Text(t("ตัวอย่าง: อ่านได้ ${r.rows.size} แถว", "Preview: ${r.rows.size} rows read"), style = MaterialTheme.typography.titleMedium)
                if (r.unreadable.isNotEmpty()) Text(t("ข้าม ${r.unreadable.size} แถวที่อ่านไม่แน่ใจ (แถว ${r.unreadable.take(8).joinToString()}${if (r.unreadable.size > 8) "…" else ""}) เพิ่มเองได้ภายหลัง", "${r.unreadable.size} unclear rows skipped (${r.unreadable.take(8).joinToString()}${if (r.unreadable.size > 8) "…" else ""}). You can add them by hand."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                r.rows.take(12).forEach { x -> val at = x.time.toBangkok(); Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) { Column(Modifier.weight(1f)) { Text(x.description.ifBlank { typeLabel(x.type) }, maxLines = 1, style = MaterialTheme.typography.bodyMedium); Text(ThaiDates.format(at.toLocalDate(), !Lang.english) + if (x.hasTime) " " + ThaiDates.formatTime(at.toLocalTime()) else "", style = MaterialTheme.typography.bodySmall) }; Text(signed(x.type, x.amountSatang), color = amountColor(x.type), style = MaterialTheme.typography.titleSmall.money) } } }
            Notice(t("ถ้ายอดตั้งต้นของบัญชีรวมช่วงเวลานี้ไว้แล้ว ให้ปรับยอดตั้งต้นเป็นยอดก่อนรายการแรก ไม่งั้นยอดจะเกิน", "If the account's starting balance already includes this period, change it to the balance before the first row"), "⚖️")
            PrimaryButton(t("นำเข้า ${r.rows.size} รายการ", "Import ${r.rows.size}"), enabled = !working && r.rows.isNotEmpty() && ivm.account != null) { val acc = ivm.account; if (acc != null) run { done = ivm.import(r.rows, acc); ivm.file = null; ivm.result = null; vm.g.notifier.afterChange() } }
        }
        SecondaryButton(t("เลือกไฟล์อื่น", "Choose another file"), enabled = !working) { ivm.file = null; ivm.result = null }
    }
}
