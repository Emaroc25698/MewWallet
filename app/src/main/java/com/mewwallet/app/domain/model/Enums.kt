package com.mewwallet.app.domain.model

enum class TxType { INCOME, EXPENSE, TRANSFER }

enum class TxSource { MANUAL, BANK_NOTIFICATION, SLIP, STATEMENT, RECURRING }

/** Only [CONFIRMED] rows count towards balances, budgets and reports. */
enum class TxStatus { CONFIRMED, PENDING_REVIEW, POSSIBLE_DUPLICATE }

enum class AccountType(val isLiability: Boolean = false) {
    BANK, CASH, E_WALLET, SAVINGS, CREDIT_CARD(isLiability = true)
}

enum class Frequency { WEEKLY, MONTHLY, YEARLY }

enum class EventOutcome { SAVED, PENDING, DUPLICATE, UNREADABLE }

/** Honest support level of a bank notification parser. Nothing is TESTED until real samples back it. */
enum class ParserSupport { TESTED, EXPERIMENTAL, NOT_SUPPORTED, NEEDS_SAMPLES }

/** Thai financial institutions. [code] is the Bank of Thailand code used inside slip QR codes. */
enum class Bank(val code: String?, val thai: String, val english: String, val aliases: List<String>) {
    KBANK("004", "กสิกรไทย", "KBank", listOf("กสิกร", "kasikorn", "kbank", "k plus", "k+")),
    SCB("014", "ไทยพาณิชย์", "SCB", listOf("ไทยพาณิชย์", "scb", "siam commercial")),
    KTB("006", "กรุงไทย", "Krungthai", listOf("กรุงไทย", "krungthai", "krung thai", "ktb")),
    BBL("002", "กรุงเทพ", "Bangkok Bank", listOf("ธนาคารกรุงเทพ", "ธ.กรุงเทพ", "bangkok bank", "bualuang", "บัวหลวง", "bbl")),
    BAY("025", "กรุงศรี", "Krungsri", listOf("กรุงศรี", "krungsri", "ayudhya")),
    TTB("011", "ทีทีบี", "ttb", listOf("ทีเอ็มบีธนชาต", "ทหารไทยธนชาต", "ทีทีบี", "tmbthanachart", "ttb")),
    GSB("030", "ออมสิน", "GSB (MyMo)", listOf("ออมสิน", "government savings", "mymo", "gsb")),
    GHB("033", "ธอส.", "GHB", listOf("อาคารสงเคราะห์", "ธอส", "government housing", "ghb")),
    CIMBT("022", "ซีไอเอ็มบี ไทย", "CIMB Thai", listOf("ซีไอเอ็มบี", "cimb")),
    TRUEMONEY(null, "ทรูมันนี่", "TrueMoney", listOf("ทรูมันนี่", "truemoney", "true money")),
    BAAC("034", "ธ.ก.ส.", "BAAC", listOf("ธ.ก.ส", "ธกส", "เพื่อการเกษตร", "baac")),
    UOB("024", "ยูโอบี", "UOB", listOf("ยูโอบี", "uob", "united overseas")),
    KKP("069", "เกียรตินาคินภัทร", "KKP", listOf("เกียรตินาคิน", "kkp", "kiatnakin")),
    TISCO("067", "ทิสโก้", "TISCO", listOf("ทิสโก้", "tisco")),
    LHB("073", "แลนด์ แอนด์ เฮ้าส์", "LH Bank", listOf("แลนด์ แอนด์ เฮ้าส์", "แลนด์แอนด์เฮ้าส์", "lh bank", "land and houses")),
    ICBC("070", "ไอซีบีซี (ไทย)", "ICBC Thai", listOf("ไอซีบีซี", "icbc")),
    ISBT("066", "อิสลามแห่งประเทศไทย", "Islamic Bank", listOf("อิสลามแห่งประเทศไทย", "islamic bank", "ibank")),
    TCRB("071", "ไทยเครดิต", "Thai Credit", listOf("ไทยเครดิต", "thai credit")),
    OTHER(null, "อื่น ๆ", "Other", emptyList());

    companion object {
        fun fromCode(code: String?): Bank? = if (code == null) null else entries.firstOrNull { it.code == code }

        private val appNames = mapOf("เป๋าตัง" to KTB, "paotang" to KTB, "a-mobile" to BAAC, "tmrw" to UOB, "kma" to BAY, "shopeepay" to OTHER, "line bk" to OTHER, "dime!" to OTHER)

        /** Bank or wallet behind an app's name on the home screen, or null for every other app. */
        fun fromAppName(label: String): Bank? = findIn(label) ?: label.lowercase().let { l -> appNames.entries.firstOrNull { (k, _) -> containsAlias(l, k) }?.value }

        /** Longest alias wins, so "กรุงไทย" is never mistaken for "กรุงเทพ" and so on. */
        fun findIn(text: String): Bank? {
            val lower = text.lowercase()
            return entries.flatMap { b -> b.aliases.map { b to it } }
                .filter { (_, a) -> containsAlias(lower, a) }
                .maxByOrNull { it.second.length }?.first
        }

        private fun containsAlias(text: String, alias: String): Boolean {
            var i = text.indexOf(alias)
            while (i >= 0) {
                val before = text.getOrNull(i - 1)
                val after = text.getOrNull(i + alias.length)
                val latin = alias.first() in 'a'..'z'
                if (!latin || (before !in 'a'..'z' && after !in 'a'..'z')) return true
                i = text.indexOf(alias, i + 1)
            }
            return false
        }

        private operator fun CharRange.contains(c: Char?): Boolean = c != null && c >= first && c <= last
    }
}
