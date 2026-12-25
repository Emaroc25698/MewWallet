package com.mewwallet.app.ui.scanner

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mewwallet.app.backup.FileProblem
import com.mewwallet.app.data.entity.TransactionEntity
import com.mewwallet.app.domain.model.*
import com.mewwallet.app.domain.usecase.*
import com.mewwallet.app.graph
import com.mewwallet.app.service.ocr.ImageLoader
import com.mewwallet.app.service.ocr.SlipScan
import com.mewwallet.app.ui.transactions.TxForm
import com.mewwallet.app.ui.theme.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

sealed interface ScanState {
    data object Idle : ScanState
    data class Working(val number: Int, val total: Int) : ScanState
    class Review(val scan: SlipScan, val form: TxForm, val duplicate: DuplicateResult, val number: Int, val total: Int) : ScanState
    data class Failed(val message: String, val more: Boolean) : ScanState
    data class Finished(val saved: Int) : ScanState
}

class ScannerViewModel(app: Application) : AndroidViewModel(app) {
    private sealed interface Item { class Picture(val uri: Uri) : Item; class Photo(val bytes: ByteArray) : Item }
    private val g = requireNotNull(app.graph)
    private val queue = ArrayDeque<Item>()
    private var total = 0; private var number = 0; private var saved = 0
    val state = MutableStateFlow<ScanState>(ScanState.Idle)

    fun addPictures(uris: List<Uri>) { if (uris.isNotEmpty()) enqueue(uris.take(MAX).map { Item.Picture(it) }) }
    fun addPhoto(bytes: ByteArray) = enqueue(listOf(Item.Photo(bytes)))

    private fun enqueue(items: List<Item>) {
        val waiting = state.value is ScanState.Working || state.value is ScanState.Review
        if (!waiting) { queue.clear(); total = 0; number = 0; saved = 0 }
        queue.addAll(items); total += items.size
        if (!waiting) next()
    }

    fun next() {
        val item = queue.removeFirstOrNull()
        if (item == null) { state.value = if (saved > 0) ScanState.Finished(saved) else ScanState.Idle; return }
        number++; state.value = ScanState.Working(number, total)
        viewModelScope.launch {
            state.value = try { analyse(item) } catch (e: CancellationException) { throw e }
            catch (e: FileProblem) { ScanState.Failed(t(e.thai, e.english), queue.isNotEmpty()) }
            catch (_: OutOfMemoryError) { ScanState.Failed(t("รูปใหญ่เกินไปสำหรับเครื่องนี้", "This picture is too large for this phone"), queue.isNotEmpty()) }
            catch (_: Exception) { ScanState.Failed(t("อ่านรูปนี้ไม่สำเร็จ ลองรูปที่ชัดขึ้นนะ", "Could not read this picture. Try a clearer one."), queue.isNotEmpty()) }
        }
    }

    private suspend fun analyse(item: Item): ScanState {
        val bytes = when (item) { is Item.Photo -> item.bytes; is Item.Picture -> withContext(Dispatchers.IO) { ImageLoader.read(getApplication(), item.uri) } }
        val scan = g.slipReader.read(bytes, g.prefs.flow.first().ocr, item is Item.Photo)
        val d = scan.data; val accounts = g.repository.accounts()
        val dir = SlipDirection.resolve(accounts, d.fromBank, d.senderAccount, d.toBank, d.receiverAccount)
        // Direction still unknown, but only one of her accounts is at a bank on this slip: preselect the account, not the direction.
        val likely = if (dir.accountId != null) null else accounts.filter { a -> !a.archived && a.bank != null && (a.bank == d.fromBank?.name || a.bank == d.toBank?.name) }.singleOrNull()
        val now = System.currentTimeMillis()
        // A missing date is shown as "today" in the form, with a visible note asking Mew to check it.
        val time = d.date?.atTime(d.time ?: LocalTime.NOON)?.toMillis() ?: now
        val category = dir.type?.let { g.repository.suggestByMemo(it, d.memo, d.receiverName, d.senderName) }
        val draft = TransactionEntity(type = dir.type, amountSatang = d.amountSatang ?: 0, accountId = dir.accountId ?: likely?.id, destinationAccountId = dir.destinationId, categoryId = category?.id, senderName = d.senderName, receiverName = d.receiverName, description = d.memo,
            transactionTime = time, referenceId = d.referenceId, source = TxSource.SLIP, confidenceScore = d.confidence, bank = d.fromBank?.name)
        return ScanState.Review(scan, TxForm(draft, d.feeSatang ?: 0), g.repository.findDuplicate(draft, scan.hash), number, total)
    }

    /** Called when Mew presses save. Re-checks duplicates because she may have corrected the amount. */
    suspend fun save(r: ScanState.Review, keepPicture: Boolean, sure: Boolean): DuplicateResult {
        val x = r.form.build()
        val dup = g.repository.findDuplicate(x, r.scan.hash)
        if (!sure && dup !is DuplicateResult.Distinct) return dup
        val image = if (keepPicture) withContext(Dispatchers.IO) { g.vault.save(r.scan.jpeg()) } else null
        g.repository.saveReviewed(x.copy(imageFile = image), learn = r.form.categoryTouched, feeSatang = r.form.feeSatang, identifier = r.scan.hash)
        saved++; return DuplicateResult.Distinct
    }

    /** "It is the same payment": the slip only adds its details to the record already there. */
    suspend fun mergeInto(r: ScanState.Review, existing: TransactionEntity, keepPicture: Boolean) {
        val image = if (keepPicture && existing.imageFile == null) withContext(Dispatchers.IO) { g.vault.save(r.scan.jpeg()) } else null
        g.repository.mergeSlip(existing.id, r.form.build().copy(imageFile = image), r.scan.hash); saved++
    }

    fun reset() { queue.clear(); state.value = ScanState.Idle }

    private companion object { const val MAX = 30 }
}
