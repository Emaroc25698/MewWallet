package com.mewwallet.app.domain.usecase

import com.mewwallet.app.data.entity.CategoryEntity
import com.mewwallet.app.data.entity.MerchantRuleEntity
import com.mewwallet.app.domain.model.TxType

data class CategorySeed(val code: String, val thai: String, val english: String, val type: TxType, val icon: String, val color: Int, val keywords: List<String> = emptyList())

object CategoryCatalog {
    const val UNCATEGORISED_EXPENSE = "uncat_out"
    const val UNCATEGORISED_INCOME = "uncat_in"
    const val FEE = "fee"

    private fun out(code: String, th: String, en: String, icon: String, color: Long, vararg k: String) =
        CategorySeed(code, th, en, TxType.EXPENSE, icon, color.toInt(), k.toList())
    private fun inc(code: String, th: String, en: String, icon: String, color: Long, vararg k: String) =
        CategorySeed(code, th, en, TxType.INCOME, icon, color.toInt(), k.toList())

    val seeds = listOf(
        out("food", "อาหาร", "Food", "food", 0xFFE58A7B, "ค่ากิน", "ค่าขนม", "ขนม", "มื้อเที่ยง", "มื้อเย็น", "หมูปิ้ง", "ผลไม้", "บุฟเฟ่ต์", "ไอติม", "อาหาร", "ข้าว", "ก๋วยเตี๋ยว", "ส้มตำ", "ชาบู", "หมูกระทะ", "restaurant", "grabfood", "lineman", "line man", "foodpanda", "kfc", "mcdonald", "mk restaurant", "7-eleven", "เซเว่น", "bakery"),
        out("drink", "เครื่องดื่ม", "Drinks", "drink", 0xFF7FB8D6, "ค่าน้ำดื่ม", "ชาเย็น", "เครื่องดื่ม", "ชานม", "ชาไข่มุก", "น้ำปั่น", "bubble tea", "juice"),
        out("cafe", "คาเฟ่", "Cafe", "cafe", 0xFFB98B73, "คาเฟ่", "กาแฟ", "cafe", "café", "coffee", "starbucks", "amazon cafe", "อเมซอน"),
        out("transport", "เดินทาง", "Transport", "transport", 0xFF8FA8DC, "ค่ารถ", "ค่าเดินทาง", "ค่าวิน", "แท็กซี่", "ค่าจอดรถ", "ค่าส่งรถ", "รถไฟฟ้า", "ทางด่วน", "แท็กซี่", "วินมอเตอร์ไซค์", "bts", "mrt", "grab", "bolt", "taxi", "rabbit"),
        out("fuel", "น้ำมัน", "Fuel", "fuel", 0xFFD9A15B, "เติมแก๊ส", "ปั๊มน้ำมัน", "น้ำมันรถ", "ค่าน้ำมัน", "เติมน้ำมัน", "ptt station", "bangchak", "บางจาก", "caltex", "shell", "esso"),
        out("shopping", "ช้อปปิ้ง", "Shopping", "shopping", 0xFFE9A0B9, "ค่าของ", "ค่าสินค้า", "ซื้อของ", "shopee", "lazada", "ช้อปปี้", "ลาซาด้า", "tiktok shop", "central", "big c", "lotus", "makro", "ikea"),
        out("clothes", "เสื้อผ้า", "Clothes", "clothes", 0xFFC79BD2, "เสื้อ", "กางเกง", "กระโปรง", "กระเป๋า", "เสื้อผ้า", "รองเท้า", "uniqlo", "zara", "h&m", "nike", "adidas"),
        out("cosmetics", "เครื่องสำอาง", "Cosmetics", "cosmetics", 0xFFE58FA8, "ครีม", "สกินแคร์", "น้ำหอม", "เครื่องสำอาง", "ลิปสติก", "sephora", "eveandboy", "beautrium", "konvy", "watsons", "วัตสัน"),
        out("beauty", "ความงาม", "Beauty", "beauty", 0xFFD98AC0, "ทำเล็บ", "ตัดผม", "ค่าเล็บ", "ค่าผม", "ทำผม", "ทำเล็บ", "ต่อขนตา", "สปา", "salon", "nail", "spa", "beauty clinic"),
        out("health", "สุขภาพ", "Health", "health", 0xFF77C1A5, "ค่าหมอ", "ทำฟัน", "ค่ารักษา", "หมอฟัน", "โรงพยาบาล", "คลินิก", "ร้านยา", "ค่ายา", "ฟิตเนส", "hospital", "clinic", "pharmacy", "fitness", "gym"),
        out("rent", "ค่าเช่าบ้าน", "Rent", "home", 0xFFA99884, "ค่าบ้าน", "ค่าเช่า", "ค่าหอ", "ค่าห้อง", "คอนโด", "rent", "apartment"),
        out("water", "ค่าน้ำ", "Water bill", "water", 0xFF6FB7E0, "ค่าน้ำ", "ค่าน้ำประปา", "การประปา", "ประปา", "waterworks"),
        out("electric", "ค่าไฟ", "Electricity", "electric", 0xFFE8B65B, "ค่าไฟฟ้า", "ค่าไฟ", "การไฟฟ้า", "กฟน", "กฟภ", "electricity"),
        out("internet", "อินเทอร์เน็ต", "Internet", "internet", 0xFF7FA6E0, "ค่าเน็ต", "ค่าอินเทอร์เน็ต", "ค่าไวไฟ", "อินเทอร์เน็ต", "เน็ตบ้าน", "fibre", "3bb", "true online", "internet"),
        out("phone", "โทรศัพท์", "Phone", "phone", 0xFF8C95C9, "ค่าโทรศัพท์", "ค่ามือถือ", "ค่าโทร", "ค่ามือถือ", "เติมเงินมือถือ", "ais", "dtac", "truemove"),
        out("education", "การศึกษา", "Education", "education", 0xFF9BB37A, "ค่าเรียน", "ค่าหนังสือ", "ค่าเทอม", "หนังสือ", "คอร์ส", "โรงเรียน", "มหาวิทยาลัย", "course", "tuition", "se-ed", "b2s"),
        out("entertainment", "บันเทิง", "Entertainment", "entertainment", 0xFFA48BD8, "ตั๋วหนัง", "ค่าหนัง", "ค่าเกม", "ดูหนัง", "คอนเสิร์ต", "netflix", "spotify", "youtube premium", "disney+", "sf cinema", "major cineplex", "steam"),
        out("travel", "ท่องเที่ยว", "Travel", "travel", 0xFF63BFC0, "ค่าโรงแรม", "ค่าที่พัก", "ค่าตั๋ว", "ค่าทริป", "ค่าเที่ยว", "โรงแรม", "ที่พัก", "ตั๋วเครื่องบิน", "agoda", "booking.com", "airbnb", "airasia", "nok air", "hotel", "traveloka"),
        out("pets", "สัตว์เลี้ยง", "Pets", "pets", 0xFFD0A07A, "ค่าแมว", "ค่าหมา", "ค่าอาหารแมว", "สัตว์เลี้ยง", "อาหารแมว", "อาหารหมา", "ทรายแมว", "สัตวแพทย์", "pet shop", "petshop"),
        out("gift", "ของขวัญ", "Gifts", "gift", 0xFFE77F92, "ทำบุญ", "ค่าเค้กวันเกิด", "ของขวัญ", "ดอกไม้", "gift"),
        out("insurance", "ประกันภัย", "Insurance", "insurance", 0xFF7E9FB5, "ค่าประกัน", "ประกันภัย", "ประกันชีวิต", "เบี้ยประกัน", "insurance", "aia"),
        out(FEE, "ค่าธรรมเนียม", "Fees", "fee", 0xFFA7A0A6, "ค่าธรรมเนียม", "transfer fee"),
        out("other_out", "อื่น ๆ", "Other", "other", 0xFFB5A5AD),
        out(UNCATEGORISED_EXPENSE, "ยังไม่จัดหมวดหมู่", "Uncategorised", "unknown", 0xFFC9BCC3),
        inc("salary", "เงินเดือน", "Salary", "salary", 0xFF5FB58A, "เงินเดือน", "salary", "payroll"),
        inc("side", "รายได้เสริม", "Side income", "side", 0xFF7CC5A0, "รายได้เสริม", "freelance", "ฟรีแลนซ์"),
        inc("wage", "ค่าจ้าง", "Wages", "wage", 0xFF68A98C, "ค่าจ้าง", "ค่าแรง", "wage"),
        inc("refund", "เงินคืน", "Refund", "refund", 0xFF8CBF7A, "เงินคืน", "คืนเงิน", "refund", "cashback"),
        inc("transfer_in", "เงินโอนเข้า", "Transfer in", "transfer", 0xFF7DB8B0),
        inc("interest", "ดอกเบี้ย", "Interest", "interest", 0xFFB3BE6A, "ดอกเบี้ย", "interest"),
        inc("other_in", "อื่น ๆ", "Other", "other", 0xFF9FB5A8),
        inc(UNCATEGORISED_INCOME, "ยังไม่จัดหมวดหมู่", "Uncategorised", "unknown", 0xFFB9C7BF),
    )

    fun entities(): List<CategoryEntity> = seeds.mapIndexed { i, s ->
        CategoryEntity(code = s.code, name = s.thai, nameEn = s.english, type = s.type, icon = s.icon, color = s.color, sortOrder = i)
    }
}

/** Rules only: what Mew taught it first, then keywords. No match means "uncategorised", not a guess. */
object CategoryEngine {
    fun normalise(s: String) = s.lowercase().replace(Regex("\\s+"), " ").trim()

    fun suggest(type: TxType, texts: List<String?>, rules: List<MerchantRuleEntity>, categories: List<CategoryEntity>): CategoryEntity? {
        if (type == TxType.TRANSFER) return null
        val hay = texts.filterNotNull().map(::normalise).filter { it.isNotEmpty() }
        val live = categories.filter { it.type == type && !it.hidden }
        rules.filter { it.type == type && it.pattern.length >= 2 && hay.any { h -> h == it.pattern || (it.pattern.length >= 4 && has(h, it.pattern)) } }
            .maxByOrNull { it.pattern.length }?.let { r -> live.firstOrNull { it.id == r.categoryId }?.let { return it } }
        val byCode = live.associateBy { it.code }
        val best = CategoryCatalog.seeds.filter { it.type == type }.flatMap { s -> s.keywords.map { s to it } }
            .filter { (s, k) -> byCode.containsKey(s.code) && hay.any { has(it, k) } }.maxByOrNull { it.second.length }?.first
        return byCode[best?.code ?: if (type == TxType.EXPENSE) CategoryCatalog.UNCATEGORISED_EXPENSE else CategoryCatalog.UNCATEGORISED_INCOME]
    }

    /**
     * The memo is what Mew wrote herself, so it decides before shop or person names do.
     * Order: her own rules, a category called the same ("ค่าหมอฟัน"), keywords, then keywords ignoring tone marks that OCR loses.
     */
    fun suggestWithMemo(type: TxType, memo: String?, others: List<String?>, rules: List<MerchantRuleEntity>, categories: List<CategoryEntity>): CategoryEntity? {
        val m = memo?.let(::normalise)?.takeIf { it.length >= 2 }
        if (m != null && type != TxType.TRANSFER) {
            val tight = m.replace(" ", ""); val live = categories.filter { it.type == type && !it.hidden && it.code?.startsWith("uncat") != true }
            rules.firstOrNull { it.type == type && it.pattern == m }?.let { r -> live.firstOrNull { it.id == r.categoryId }?.let { return it } }
            live.filter { it.code != "other_out" && it.code != "other_in" && it.name.length >= 3 }
                .filter { c -> normalise(c.name).replace(" ", "").let { n -> tight == n || tight == "ค่า" + n || n == "ค่า" + tight || (c.code == null && n in tight) } }.maxByOrNull { it.name.length }?.let { return it }
            fun known(c: CategoryEntity?) = c?.takeIf { it.code?.startsWith("uncat") != true }
            known(suggest(type, listOf(m, tight), rules, categories))?.let { return it }
            val plain = toneless(tight); val byCode = live.associateBy { it.code }
            CategoryCatalog.seeds.filter { it.type == type }.flatMap { s -> s.keywords.filter { it.length >= 4 }.map { s.code to toneless(it) } }
                .filter { (c, k) -> c in byCode && k in plain }.maxByOrNull { it.second.length }?.let { return byCode[it.first] }
        }
        return suggest(type, others, rules, categories)
    }

    private fun toneless(s: String) = s.filter { it !in "่้๊๋์" }

    /** Latin keywords must be whole words ("ais" must not match "paisley"). */
    private fun has(text: String, key: String): Boolean {
        var i = text.indexOf(key)
        while (i >= 0) {
            val a = text.getOrNull(i - 1); val b = text.getOrNull(i + key.length)
            fun latin(c: Char?) = c != null && (c in 'a'..'z' || c in '0'..'9')
            if (!latin(key.first()) || (!latin(a) && !latin(b))) return true
            i = text.indexOf(key, i + 1)
        }
        return false
    }
}
