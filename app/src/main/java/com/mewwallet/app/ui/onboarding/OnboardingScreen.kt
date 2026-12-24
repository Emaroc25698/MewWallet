package com.mewwallet.app.ui.onboarding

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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.mewwallet.app.ui.settings.themeLabel
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(vm: MainViewModel, finish: (openAutomation: Boolean) -> Unit) {
    val pages = listOf(
        Mood.HAPPY to t("เรื่องเงิน\u200Bของ\u200Bมิว ให้ MewWallet ช่วยดูแลนะ ♡", "Let MewWallet help look after your money, Mew ♡"),
        Mood.THINKING to t("ไม่ต้องจดเองทุกครั้ง อ่านสลิปและบันทึกเงินเข้า–ออกได้อัตโนมัติ", "No need to write everything down. Slips and bank alerts can be read for you."),
        Mood.SAVING to t("เก็บเงินไปด้วยกัน แล้วทำความฝันให้เป็นจริง", "Save together and make dreams come true"),
        Mood.ENCOURAGING to t("ข้อมูลการเงิน\u200Bของ\u200Bมิวจะถูกจัดเก็บภายในมือถือ", "Your financial data is kept on this phone"),
    )
    val pager = rememberPagerState { pages.size + 1 }; val scope = rememberCoroutineScope(); val p by vm.prefs.collectAsState()
    var name by rememberSaveable { mutableStateOf("มิว") }; var account by rememberSaveable { mutableStateOf(t("เงินสด", "Cash")) }; var type by rememberSaveable { mutableStateOf(AccountType.CASH) }; var open by rememberSaveable { mutableStateOf("") }; var bank by rememberSaveable { mutableStateOf<Bank?>(null) }; var working by remember { mutableStateOf(false) }
    fun done(withAccount: Boolean, automation: Boolean) {
        if (working) return
        if (withAccount && open.isNotEmpty() && Money.parse(open) == null) { vm.say(t("ยอดตั้งต้นไม่ถูกต้อง", "The starting balance is not valid")); return }
        working = true
        vm.act {
            try {
                vm.repo.putSetting(Wallet.NICKNAME, name.trim())
                if (withAccount && account.isNotBlank() && vm.repo.accounts().isEmpty()) vm.repo.saveAccount(AccountEntity(name = account.trim(), type = type, bank = bank?.name.takeIf { type != AccountType.CASH }, openingSatang = (Money.parse(open) ?: 0) * (if (type.isLiability) -1 else 1), color = Palette[0], icon = when (type) { AccountType.CASH -> "cash"; AccountType.SAVINGS -> "piggy"; AccountType.CREDIT_CARD -> "card"; AccountType.E_WALLET -> "wallet"; AccountType.BANK -> "bank" }))
                vm.g.prefs.update { it.copy(onboarded = true) }; finish(automation)
            } finally { working = false }
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { done(withAccount = false, automation = false) }) { Text(t("ข้าม", "Skip")) } }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            if (i < pages.size) Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { MewCat(pages[i].first, 220.dp, breathe = true); Spacer(Modifier.height(36.dp)); Text(pages[i].second, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center) }
            else Column(Modifier.fillMaxSize().verticalScrollCompat().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(t("เตรียมกระเป๋ากันหน่อย", "Let's get your wallet ready"), style = MaterialTheme.typography.headlineSmall); Field(name, t("ชื่อเล่น", "Nickname")) { name = it.take(20) }
                Text(t("บัญชีแรก", "First account"), style = MaterialTheme.typography.titleMedium); Chips(AccountType.entries, type, { accountTypeLabel(it) }) { type = it; if (it == AccountType.CASH) account = t("เงินสด", "Cash") }
                if (type != AccountType.CASH) Chips(Bank.entries, bank, { bankLabel(it) }) { bank = it; account = bankLabel(it) }
                Field(account, t("ชื่อบัญชี", "Account name")) { account = it.take(40) }; MoneyField(open, if (type.isLiability) t("ยอดหนี้ตั้งต้น", "Starting debt") else t("ยอดเงินตั้งต้น", "Starting balance")) { open = it }
                Text(t("ธีม", "Theme"), style = MaterialTheme.typography.titleMedium); Chips(ThemeChoice.entries, p.theme, { themeLabel(it) }) { x -> vm.setPrefs { it.copy(theme = x) } }
                SecondaryButton(t("บันทึก แล้วไปตั้งค่าอ่านแจ้งเตือนธนาคาร", "Save, then set up bank alerts"), enabled = !working) { done(withAccount = true, automation = true) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.Center) { repeat(pages.size + 1) { Box(Modifier.padding(4.dp).size(if (it == pager.currentPage) 22.dp else 8.dp, 8.dp).clip(CircleShape).background(if (it == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) } }
        Box(Modifier.padding(horizontal = 22.dp, vertical = 12.dp)) { PrimaryButton(if (pager.currentPage < pages.size) t("ถัดไป", "Next") else t("เริ่มใช้งาน ♡", "Start ♡"), enabled = !working) { if (pager.currentPage < pages.size) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } else done(withAccount = true, automation = false) } }
    }
}
