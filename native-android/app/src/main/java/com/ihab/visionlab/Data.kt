package com.ihab.visionlab

import kotlin.math.roundToInt

data class Brand(val ar: String, val en: String, val from: String, val flag: String)
data class Design(val ar: String, val en: String, val k: Float, val bl: Float, val sub: String, val tx: String)
data class Lux(val t: String, val l: List<String>)

data class Lens(
    val b: Int, val ar: String, val en: String, val d: Int, val pr: Int,
    val cf: Float = 1f, val nf: Float = 1f, val df: Float = 1f, val gk: Float, val field: Int, val adapt: Int,
    val rc: Float = 0f, val tag: String, val r: List<Int>, val key: List<String>,
    val lv: String, val p: List<Int>, val w: String, val tech: List<Pair<String, String>>, val lux: Lux? = null,
) {
    val brand get() = BRANDS[b]
    val design get() = DESIGNS[d]
    fun name() = if (Lang.en) "${brand.en} $en" else "${brand.ar} $ar"
    fun tier() = if (Lang.en) en else ar
    val years get() = if (w.contains("سنتين")) 2 else 1
    /* anti-reflection strength comes from the coating level */
    val arLv get() = when (lv) { "متقدمة جداً" -> 5; "متقدمة" -> 4; else -> 3 }
}

val BRANDS = listOf(
    Brand("أو سي", "OC", "كورية", "🇰🇷"),
    Brand("كلاريفو", "Clarivo", "يابانية", "🇯🇵"),
    Brand("بريلمان", "Brillmann", "ألمانية", "🇩🇪"),
)

val DESIGNS = listOf(
    Design("سفريك", "Spherical", 1.6f, 1f, "عدسة تقليدية", "تصميم تقليدي: الأطراف أسمك، والتشويش على الأطراف يزيد مع المقاسات العالية."),
    Design("أسفريك", "Aspheric", 1.15f, .85f, "محسّنة من الوجه الأمامي", "سطح محسوب: العدسة أنحف وأخف، والأطراف أوضح من السفريك."),
    Design("دبل أسفريك", "Double Aspheric", .8f, .7f, "محسّنة من الوجهين", "الوجهان محسوبان: وضوح أكبر على الأطراف، وعدسة أنحف وأكثر تسطّحاً."),
    Design("فري فورم", "FreeForm", .5f, .55f, "مفصّلة رقمياً على عينك", "محسوبة رقمياً نقطة بنقطة على مقاسك: أوسع مجال وأقل تشويش حتى مع المقاسات العالية."),
)

/* protection layers, same order as the p list */
val PROT_L = listOf("مقاومة الخدوش", "حماية من الضوء الأزرق", "حماية UV", "مقاومة الضباب", "مقاومة الغبار", "مقاومة البصمات")
/* German lenses read "high resistance"; a shared row says it only when every lens in it is German */
private val PROT_HI = listOf("مقاومة عالية للخدوش", "حماية كاملة من الضوء الأزرق", "حماية UV", "مقاومة عالية للضباب", "مقاومة عالية للغبار", "مقاومة عالية للبصمات")
fun protName(k: Int, vararg t: Lens): String = if (t.all { it.b == 2 }) PROT_HI[k] else PROT_L[k]
val PROT_IC = listOf("💎", "🔵", "☀️", "🌫️", "🌪️", "💧")
val RATE_PAL = listOf("وضوح البعيد", "اتساع مجال الرؤية", "نعومة الانتقال بين المسافات", "راحة القراءة والشاشة", "سهولة التعوّد")
val RATE_SV = listOf("حدة الوضوح", "اتساع مجال الرؤية", "وضوح الأطراف", "راحة الشاشة", "خفة ونحافة")

private const val W1 = "ضمان سنة على عيوب التصنيع"
private const val W2 = "ضمان سنتين على عيوب التصنيع"

val LENS_PAL = listOf(
    Lens(0, "بروتكتد", "Protected", 0, 599, .80f, .66f, .66f, .25f, 22, 35, tag = "بداية عملية لعدسة متعددة البؤر.",
        r = listOf(3, 1, 1, 2, 1), key = listOf("رؤية للبعيد والمتوسط والقريب في عدسة واحدة", "تصميم رقمي للاستخدام اليومي", "طبقة مضادة للانعكاس"),
        lv = "أساسية", p = listOf(2, 2, 1, 1, 1, 1), w = W1, tech = listOf("تصميم رقمي" to "بعيد ومتوسط وقريب في عدسة واحدة")),
    Lens(0, "بريميوم", "Premium", 0, 799, .88f, .72f, .74f, .235f, 28, 40, tag = "راحة أكثر في القراءة والشاشة.",
        r = listOf(3, 2, 2, 2, 2), key = listOf("مجال أوسع للقراءة والشاشة من بروتكتد", "طبقة مضادة للانعكاس"),
        lv = "أساسية", p = listOf(3, 3, 1, 1, 2, 2), w = W1, tech = listOf("تصميم رقمي محسّن" to "مجال أوسع للقراءة والشاشة", "طبقة مضادة للانعكاس" to "رؤية أوضح وإبهار أقل")),
    Lens(0, "أوبتيما", "Optima", 0, 999, .96f, .78f, .82f, .22f, 34, 45, tag = "أفضل ما في الفئة الكورية.",
        r = listOf(4, 2, 2, 3, 2), key = listOf("أوسع مجال في الفئة الكورية", "طبقة مضادة للانعكاس ومقاومة للخدش"),
        lv = "أساسية", p = listOf(3, 4, 1, 1, 2, 2), w = W1, tech = listOf("أوسع تصميم كوري" to "أوسع مجال في الفئة الكورية", "طبقة مضادة للانعكاس" to "رؤية أوضح وإبهار أقل", "مقاومة خدش محسّنة" to "عمر أطول للعدسة")),
    Lens(1, "بريمير", "Premier", 0, 950, 1.02f, .82f, .88f, .21f, 40, 50, tag = "عدسة يابانية موثوقة مع حماية من الضوء الأزرق.",
        r = listOf(4, 3, 2, 3, 3), key = listOf("صناعة يابانية", "حماية من الضوء الأزرق", "ضمان سنة"),
        lv = "متوسطة", p = listOf(3, 3, 4, 1, 2, 2), w = W1, tech = listOf("صناعة يابانية" to "جودة ثابتة ورؤية مريحة", "فلتر الضوء الأزرق" to "راحة أكبر أمام الشاشات", "طبقة مضادة للانعكاس" to "رؤية أوضح وإبهار أقل")),
    Lens(1, "إيليت", "Elite", 1, 1550, 1.15f, .92f, .98f, .19f, 52, 58, tag = "عدسة أرفع وأوضح بمجال رؤية أوسع.",
        r = listOf(4, 3, 3, 3, 3), key = listOf("تصميم أسفريك: عدسة أرفع وأخف", "مقاومة عالية للبقع والخدوش وسهلة التنظيف", "حماية من الضوء الأزرق", "ضمان سنة"),
        lv = "متوسطة", p = listOf(4, 4, 4, 2, 3, 4), w = W1, tech = listOf("تصميم أسفريك" to "عدسة أنحف وأوضح على الأطراف", "فلتر الضوء الأزرق" to "راحة أكبر أمام الشاشات", "طبقة سهلة التنظيف" to "تقاوم البقع والبصمات")),
    Lens(1, "ألترا", "Ultra", 1, 2050, 1.25f, 1.0f, 1.06f, .175f, 60, 65, tag = "أعلى عدسة في كلاريفو.",
        r = listOf(4, 4, 3, 4, 3), key = listOf("أعلى فئة يابانية", "أوسع مجال وأقل تشويش في كلاريفو", "حماية من الضوء الأزرق", "ضمان سنة"),
        lv = "متقدمة", p = listOf(4, 5, 4, 2, 3, 4), w = W1, tech = listOf("أسفريك متقدم" to "أوسع مجال وأقل تشويش في كلاريفو", "فلتر الضوء الأزرق" to "راحة أكبر أمام الشاشات", "طبقة سهلة التنظيف" to "تقاوم البقع والبصمات")),
    Lens(2, "بريستيج", "Prestige", 2, 1800, 1.35f, 1.08f, 1.14f, .165f, 70, 74, tag = "تجربة سلسة ومريحة لحياتك اليومية.",
        r = listOf(5, 4, 3, 4, 4), key = listOf("صناعة ألمانية حصرية", "تقنية FieldMax: ثبات في الرؤية مع المشي والحركة", "طبقة NanoClear Plus مقاومة الضباب والخدش", "فلتر ClearBlue للضوء الأزرق", "ضمان سنتين"),
        lv = "متقدمة", p = listOf(4, 4, 5, 4, 4, 4), w = W2, tech = listOf("FieldMax" to "ثبات الرؤية أثناء المشي والقيادة", "دبل أسفريك" to "عدسة أنحف وأكثر تسطّحاً", "NanoClear Plus" to "مقاومة للضباب والخدش", "ClearBlue" to "فلتر ذكي للضوء الأزرق")),
    Lens(2, "سيجنتشر", "Signature", 2, 2600, 1.5f, 1.18f, 1.24f, .15f, 82, 86, tag = "أداء بصري محسّن مع انتقال سلس بين مناطق الرؤية.",
        r = listOf(5, 4, 5, 5, 4), key = listOf("صناعة ألمانية حصرية", "تقنية PathVision: ممر أنعم وتمايل أقل", "طبقة DiamondView بست طبقات", "فلتر ClearBlue للضوء الأزرق", "ضمان سنتين"),
        lv = "متقدمة جداً", p = listOf(5, 5, 5, 5, 5, 5), w = W2, tech = listOf("PathVision" to "ممر أنعم وتمايل أقل", "دبل أسفريك" to "عدسة أنحف وأكثر تسطّحاً", "DiamondView" to "6 طبقات حماية كاملة", "ClearBlue" to "فلتر ذكي للضوء الأزرق"),
        lux = Lux("✨ رفاهية الرؤية", listOf("انتقال ناعم دون أن تشعر", "دوخة وتمايل أقل", "ثبات في القراءة والجوال"))),
    Lens(2, "إكسلانس", "Excellence", 3, 3300, 1.75f, 1.35f, 1.4f, .12f, 100, 100, tag = "دقة بصرية متقدمة تتكيف مع نمط حياتك وعاداتك.",
        r = listOf(5, 5, 5, 5, 5), key = listOf("صناعة ألمانية حصرية", "تصميم FreeForm محسوب نقطة بنقطة", "تقنية NeoAdapt: العدسة تتكيّف مع عاداتك ووضعيتك", "طبقة DiamondView بست طبقات", "عدسة UltraSlim أنحف", "ضمان سنتين"),
        lv = "متقدمة جداً", p = listOf(5, 5, 5, 5, 5, 5), w = W2, tech = listOf("FreeForm" to "محسوبة نقطة بنقطة على مقاسك", "NeoAdapt" to "تتكيّف مع عاداتك ووضعيتك", "UltraSlim" to "أنحف عدسة", "DiamondView" to "6 طبقات حماية كاملة", "ClearBlue" to "فلتر ذكي للضوء الأزرق"),
        lux = Lux("👑 رفاهية الرؤية القصوى", listOf("أوسع مجال في كل العدسات", "أسرع تعوّد", "تركيز فوري على أي مسافة"))),
)

private fun sv(b: Int, ar: String, en: String, d: Int, pr: Int, rc: Float, gk: Float, tag: String, r: List<Int>, lv: String, p: List<Int>, w: String, tech: List<Pair<String, String>>, lux: Lux? = null): Lens {
    val f = (rc / 23f * 100).roundToInt()
    return Lens(b, ar, en, d, pr, gk = gk, field = f, adapt = f, rc = rc, tag = tag, r = r, key = tech.map { it.first + ": " + it.second }, lv = lv, p = p, w = w, tech = tech, lux = lux)
}

val LENS_SV = listOf(
    sv(0, "ديجيتال بروتكت", "Digital Protect", 0, 299, 12f, .22f, "رؤية واضحة يومية مع حماية خفيفة من الشاشات.", listOf(3, 2, 1, 3, 2), "أساسية", listOf(2, 2, 1, 1, 1, 1), W1,
        listOf("تصميم رقمي" to "رؤية واضحة للاستخدام اليومي", "بلو لايت خفيف" to "حماية بسيطة من الشاشات")),
    sv(1, "بريمير", "Premier", 0, 400, 13.5f, .21f, "عدسة يابانية موثوقة مع حماية من الضوء الأزرق.", listOf(4, 3, 2, 3, 2), "متوسطة", listOf(3, 3, 4, 1, 2, 2), W1,
        listOf("صناعة يابانية" to "جودة ثابتة ورؤية مريحة", "فلتر الضوء الأزرق" to "راحة أكبر أمام الشاشات", "طبقة مضادة للانعكاس" to "رؤية أوضح وإبهار أقل")),
    sv(1, "إيليت", "Elite", 1, 700, 16f, .19f, "عدسة أرفع وأوضح على الأطراف.", listOf(4, 4, 3, 4, 3), "متوسطة", listOf(4, 3, 4, 2, 3, 4), W1,
        listOf("تصميم أسفريك" to "عدسة أنحف وأوضح على الأطراف", "فلتر الضوء الأزرق" to "راحة أكبر أمام الشاشات", "طبقة سهلة التنظيف" to "تقاوم البقع والبصمات")),
    sv(2, "بريستيج", "Prestige", 2, 900, 18.5f, .165f, "وضوح ألماني مريح لحياتك اليومية.", listOf(5, 4, 4, 4, 4), "متقدمة", listOf(4, 4, 5, 4, 4, 4), W2,
        listOf("دبل أسفريك" to "عدسة أنحف وأكثر تسطّحاً", "Slim Tech" to "عدسة أنحف وأخف", "NanoClear Plus" to "مقاومة للضباب والخدش", "ClearBlue" to "فلتر ذكي للضوء الأزرق")),
    sv(2, "سيجنتشر", "Signature", 2, 1200, 19.5f, .15f, "وضوح حاد مع طبقة حماية كاملة.", listOf(5, 4, 5, 5, 4), "متقدمة جداً", listOf(5, 5, 5, 5, 5, 5), W2,
        listOf("دبل أسفريك" to "عدسة أنحف وأكثر تسطّحاً", "Slim Tech" to "عدسة أنحف وأخف", "DiamondView" to "6 طبقات حماية كاملة", "ClearBlue" to "فلتر ذكي للضوء الأزرق"),
        Lux("✨ رفاهية الرؤية", listOf("وضوح حاد حتى الأطراف", "راحة طوال اليوم أمام الشاشات", "عدسة نظيفة دائماً"))),
    sv(2, "إكسلانس", "Excellence", 3, 1600, 23f, .12f, "دقة رقمية محسوبة على مقاسك نقطة بنقطة.", listOf(5, 5, 5, 5, 5), "متقدمة جداً", listOf(5, 5, 5, 5, 5, 5), W2,
        listOf("FreeForm" to "وضوح كامل حتى أطراف العدسة", "UltraSlim" to "أنحف عدسة", "DiamondView" to "6 طبقات حماية كاملة", "ClearBlue" to "فلتر ذكي للضوء الأزرق"),
        Lux("👑 رفاهية الرؤية القصوى", listOf("أوسع مجال واضح في كل العدسات", "أنحف وأخف عدسة", "تركيز فوري دون إجهاد"))),
)

/* rough time to get used to a progressive lens: a range, it differs from one person to another */
fun adaptTxt(t: Lens): String {
    val f = ((t.adapt - 35) / 65f).coerceIn(0f, 1f)
    val lo = maxOf(1, (7 - 6 * f).roundToInt()); val hi = maxOf(lo + 2, (14 - 11 * f).roundToInt())
    return if (Lang.en) "$lo – $hi days" else "$lo – $hi أيام"
}

/* how many times a day the lens needs wiping, from its fog / dust / smudge layers */
fun wipesOf(t: Lens): Int = maxOf(1, listOf(3 to 3, 4 to 2, 5 to 3).sumOf { (k, v) -> val l = t.p[k]; if (l < 2) v else (v * (5 - l) / 4f).roundToInt() })

val SCENES = listOf("office" to ("💼 المكتب" to "💼 Office"), "car" to ("🚗 العربية" to "🚗 Car"), "home" to ("🏠 البيت" to "🏠 Home"), "door" to ("☀️ برّه" to "☀️ Outdoors"))
