// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.logic

import uk.jj.quietcycle.data.Settings

/*
 * The built-in library. Every article is a short plain-English summary of the published page or pages named in its
 * `sources`, written for this app. Nothing here is personal medical advice.
 *
 * To change an article: edit the text, check it against the source page, and update that source's review date in
 * Sources (Content.kt). LibraryTest checks that every article names a real source and stays short.
 */

enum class Section(val title: String, val blurb: String, val adult: Boolean = false) {
    FIRST("Starting out", "For anyone whose periods have just begun"),
    CYCLE("Your cycle", "How it works and what is normal"),
    PERIODS("Periods", "Pain, heavy bleeding and changes"),
    PMS("Mood and PMS", "The days before a period"),
    CONDITIONS("Conditions", "What to look out for"),
    PREGNANCY("Contraception and pregnancy", "Tests, trying and bleeding", adult = true),
    MENOPAUSE("Perimenopause and menopause", "When periods change and stop", adult = true),
    HELP("Getting help", "Appointments and emergencies"),
}

/**
 * [body] is a list of paragraphs. A paragraph starting with "• " is shown as a bullet.
 * [help] is the "see a GP" list and [urgent] the "get help now" line, both taken from the source page.
 *
 * First-periods mode leaves out anything about sex, contraception and pregnancy. A line starting with "§" is left out in
 * that mode, and a line starting with "~" is shown only in that mode. [urgentYoung] replaces [urgent] in that mode.
 * A whole article marked [adult] is not listed there at all.
 */
data class Article(
    val id: String,
    val section: Section,
    val title: String,
    private val body: List<String>,
    val sources: List<String>,
    private val help: List<String> = emptyList(),
    private val urgent: String? = null,
    val adult: Boolean = false,
    private val urgentYoung: String? = null,
) {
    private fun pick(lines: List<String>, young: Boolean) = lines.mapNotNull {
        when {
            it.startsWith(ADULT_ONLY) -> if (young) null else it.drop(1)
            it.startsWith(YOUNG_ONLY) -> if (young) it.drop(1) else null
            else -> it
        }
    }
    fun body(young: Boolean): List<String> = pick(body, young)
    fun help(young: Boolean): List<String> = pick(help, young)
    fun urgent(young: Boolean): String? = if (young && urgentYoung != null) urgentYoung else urgent
    fun text(young: Boolean): String = (body(young) + help(young) + listOfNotNull(urgent(young))).joinToString(" ")

    val words: Int get() = text(false).split(' ').size
    val minutes: Int get() = ((words + 199) / 200).coerceAtLeast(1)

    companion object {
        const val ADULT_ONLY = "§"
        const val YOUNG_ONLY = "~"
    }
}

object Library {
    val all: List<Article> = listOf(
        // ------------------------------------------------------------ Starting out
        Article("first-start", Section.FIRST, "When periods start", listOf(
            "Most people start their periods at around 12, but any time from 8 to 17 is usual. They tend to begin about 2 years after the first signs of puberty, such as breasts starting to grow.",
            "A first period is not a sudden gush. It usually shows as a reddish-brown stain. It may be short, and that is fine.",
            "A period is the body shedding the lining of the womb. It is a normal, healthy part of growing up.",
        ), listOf("nhs-start")),
        Article("first-settle", Section.FIRST, "The first year or two", listOf(
            "It can take some months for periods to settle into a regular pattern. Until then, the gaps between them can vary.",
            "Because of this, the dates this app shows will be rough at first. They get better as you log more periods. Irregular periods are more likely when periods first start.",
            "Over a whole period, most people lose about 1 to 5 tablespoons of blood.",
        ), listOf("nhs-start", "nhs-irregular")),
        Article("first-ready", Section.FIRST, "Being ready", listOf(
            "Periods do not always arrive when expected, so it helps to be ready.",
            "• Keep a pad or two in your bag.",
            "• Keep a spare pair of pants with you.",
            "• If you are caught out at school, ask a teacher or the school nurse.",
            "Pads can be easier to use for a first period. Tampons, menstrual cups and period pants are all safe too. Try different things and use what suits you.",
        ), listOf("nhs-start")),
        Article("first-talk", Section.FIRST, "Talking to someone", listOf(
            "It helps to talk to a parent, carer or another adult you trust about what to expect, and about anything that worries you.",
            "If talking feels awkward, you could start with a practical question, such as asking them to buy pads, or show them this page.",
            "At school, a teacher or the school nurse can help. A GP can answer questions too.",
        ), listOf("nhs-start")),
        Article("first-help", Section.FIRST, "When to see a doctor", listOf(
            "It is fine to ask a GP about anything to do with your periods. NHS advice is to see one in the cases below.",
        ), listOf("nhs-start", "nhs-pain", "nhs-heavy"), help = listOf(
            "your periods have not started by the age of 15",
            "you are 13 and have no other signs of puberty",
            "you cannot get a tampon out",
            "period pain stops you doing your usual daily activities",
            "your periods are so heavy they affect your life",
        )),

        // ------------------------------------------------------------ Your cycle
        Article("cycle-how", Section.CYCLE, "How the menstrual cycle works", listOf(
            "A cycle runs from the first day of one period to the day before the next. Day 1 is the first day of bleeding.",
            "The cycle is controlled by hormones. In each one, rising oestrogen makes an ovary develop and release an egg. This is ovulation. The lining of the womb thickens at the same time.",
            "If the egg is not fertilised, hormone levels fall and the lining is shed as a period. The cycle then starts again. The time from the egg being released to the start of the period is around 10 to 16 days.",
        ), listOf("nhs-fertility")),
        Article("cycle-normal", Section.CYCLE, "What counts as normal", listOf(
            "The average cycle is about 28 days, but regular cycles anywhere from 21 to 35 days are normal.",
            "A period usually lasts 2 to 7 days, with 5 days the average. Over a whole period most people lose about 20 to 90ml of blood, which is 1 to 5 tablespoons.",
            "Very few people run like clockwork. In a study of more than 600,000 cycles, only about 13 in 100 were exactly 28 days long. What matters most is what is normal for you, and noticing when that changes.",
        ), listOf("nhs-fertility", "nhs-problems", "bull-2019")),
        Article("cycle-ranges", Section.CYCLE, "Why this app shows ranges", listOf(
            "Any app that gives a single date for your next period is guessing. This one shows a most likely date with a range either side.",
            "The estimate comes from your own recent cycles, up to six of them, using the middle value so that one odd month does not throw it off. The range is wide when there is little to go on or your cycles vary, and it narrows as you log more.",
            "Nothing here can confirm what your body has actually done. It is a diary and a guide.",
        ), listOf("bull-2019", "nhs-fertility")),
        Article("cycle-ovulation", Section.CYCLE, "Ovulation and fertile days", listOf(
            "Ovulation is when an ovary releases an egg. It usually happens around 10 to 16 days before the next period, and it is difficult to pinpoint.",
            "Sperm can survive for up to 7 days, so sex in the days before ovulation can lead to pregnancy. That is why the estimated fertile days in this app cover a wide span.",
            "Getting pregnant just after a period is not very likely, but it is possible, mainly with a short cycle or early ovulation.",
            "The estimate comes from dates alone. It is not a method of contraception.",
        ), listOf("nhs-fertility"), adult = true),
        Article("cycle-discharge", Section.CYCLE, "Discharge through the cycle", listOf(
            "Vaginal discharge is normal. It keeps the vagina clean and moist and protects it from infection.",
            "It is usually nothing to worry about if it has no strong or unpleasant smell, is clear or white, and is thick and sticky or slippery and wet. Around ovulation it is often clearer, wetter and more noticeable.",
            "Wash the skin around the vagina gently with warm water and a mild, unperfumed soap. Avoid perfumed soaps and gels, deodorants, scented wipes and washing inside the vagina.",
        ), listOf("nhs-discharge"), help = listOf(
            "your discharge changes colour, smell or texture",
            "you produce more discharge than usual",
            "you feel itchy or sore",
            "§you bleed between periods or after sex",
            "~you bleed between periods",
            "you have pain when peeing, or pain between your tummy and thighs",
        )),
        Article("cycle-ovpain", Section.CYCLE, "Ovulation pain", listOf(
            "Some people feel a pain in the tummy when an ovary releases an egg, about 14 days before a period. It is common and usually nothing to worry about.",
            "It is usually felt on one side of the lower tummy. It can last from a few minutes to a day or two.",
            "A warm bath or a painkiller such as paracetamol or ibuprofen is often enough.",
        ), listOf("nhs-ovpain"),
            urgent = "Ask for an urgent GP appointment or call 111 if the pain is severe and painkillers have not helped, if it keeps coming back, or if you might be pregnant.",
            urgentYoung = "Ask for an urgent GP appointment or call 111 if the pain is severe and painkillers have not helped, or if it keeps coming back."),

        // ------------------------------------------------------------ Periods
        Article("period-what", Section.PERIODS, "What a period is", listOf(
            "A period is made up of blood and the lining of the womb. The first day of bleeding is day 1 of the cycle.",
            "Periods usually last 2 to 7 days, with 5 days the average.",
            "Over the whole period most people lose about 20 to 90ml of blood, which is 1 to 5 tablespoons.",
        ), listOf("nhs-fertility", "nhs-start")),
        Article("period-products", Section.PERIODS, "Pads, tampons, cups and period pants", listOf(
            "Pads, tampons, menstrual cups and period underwear are all safe and suitable. Pads can be disposable or reusable. It is worth trying different kinds to find what suits you.",
            "With tampons and menstrual cups, wash your hands before and after, follow the instructions on the pack, and do not leave one in for longer than recommended.",
            "§If you ever cannot get a tampon out, a GP or sexual health clinic can remove it.",
            "~If you ever cannot get a tampon out, a GP can remove it.",
        ), listOf("nhs-start", "nhs-tss")),
        Article("period-tss", Section.PERIODS, "Toxic shock syndrome", listOf(
            "Toxic shock syndrome is rare, but it is life-threatening. It is caused by an infection and can follow tampon or menstrual cup use.",
            "Early signs include a high temperature or feeling hot, cold or shivery, muscle aches, a raised rash that feels like sandpaper, and flu-like symptoms.",
            "To lower the risk, wash your hands before using tampons or cups, follow the instructions, and do not leave them in longer than recommended.",
        ), listOf("nhs-tss"),
            urgent = "If you think you might have it, take out the tampon or cup and call 111, and tell them you were using one. Call 999 or go to A&E for confusion, skin that turns blue, grey or pale, a rash that does not fade when a glass is rolled over it, or trouble breathing."),
        Article("period-pain", Section.PERIODS, "Period pain: what helps", listOf(
            "Pain before or during a period is common. It is usually felt as cramps in the tummy that can spread to the back and thighs. It usually lasts for up to 3 days.",
            "Things that can help:",
            "• a warm bath or shower",
            "• a heat pad or a hot water bottle wrapped in a tea towel on your tummy",
            "• massaging your tummy and back",
            "• gentle exercise",
            "• painkillers such as paracetamol or ibuprofen",
            "Cutting down on alcohol and not smoking may also help.",
        ), listOf("nhs-pain"), help = listOf(
            "your periods become more painful, heavier or irregular",
            "period pain stops you doing your usual daily activities",
            "§you have pain during sex, or when peeing or pooing",
            "~you have pain when peeing or pooing",
            "you are bleeding between periods",
        ), urgent = "Ask for an urgent GP appointment or call 111 if pelvic or period pain is severe, worse than usual and not helped by painkillers."),
        Article("period-heavy", Section.PERIODS, "Heavy periods", listOf(
            "Heavy periods are common and may just be normal for you. Treatment can help if they are affecting your daily life.",
            "You may have heavy periods if you:",
            "• need to change your pad or tampon every 1 to 2 hours, or empty your cup more often than recommended",
            "• need to use 2 types of product together, such as a pad and a tampon",
            "• have periods lasting more than 7 days",
            "• pass blood clots larger than about 2.5cm, the size of a 10p coin",
            "• bleed through to your clothes or bedding",
            "• avoid daily activities or take time off because of your periods",
            "• feel tired or short of breath a lot",
        ), listOf("nhs-heavy"), help = listOf(
            "heavy periods are affecting your life",
            "you have had heavy periods for some time",
            "you have severe pain during your periods",
            "§you bleed between periods or after sex",
            "~you bleed between periods",
        )),
        Article("period-irregular", Section.PERIODS, "Irregular periods", listOf(
            "Periods are called irregular if the gap between them is less than 21 days or more than 35 days, or if the gap keeps changing.",
            "§Irregular periods are not usually a sign of a problem. Common causes include puberty, the start of the menopause and pregnancy. Some health conditions can also cause them.",
            "~Irregular periods are not usually a sign of a problem. They are common during puberty. Some health conditions can also cause them.",
            "Keeping track helps you see whether your periods really are irregular, and gives a GP something to go on.",
        ), listOf("nhs-irregular"), help = listOf(
            "your periods come more often than every 21 days or less often than every 35 days",
            "your periods last longer than 7 days",
        )),
        Article("period-missed", Section.PERIODS, "Missed or late periods", listOf(
            "§Many people have a missed or late period at some time. Common causes include being pregnant and stress. Periods can also sometimes stop because of a medical condition.",
            "§A pregnancy test is most reliable from the first day of a missed period. If you do not know when your period is due, test at least 21 days after you last had unprotected sex.",
            "~Many people have a missed or late period at some time, and stress is a common cause. When periods first start it can take some months for them to settle into a pattern, so gaps are common.",
            "~Periods can also sometimes stop because of a medical condition.",
        ), listOf("nhs-missed", "nhs-test", "nhs-start"), help = listOf(
            "you have missed your period 3 times in a row",
        )),
        Article("period-between", Section.PERIODS, "Bleeding between periods or after sex", listOf(
            "Bleeding between periods is common in the first few months of starting hormonal contraception, such as the pill, patch, implant, injection or hormonal coil.",
            "There are other causes too. NHS advice is to get any unusual bleeding between your periods checked. Bleeding after sex is on the NHS see-a-GP list for heavy periods.",
            "Log it in this app when it happens. The dates will help your GP.",
        ), listOf("nhs-between", "nhs-heavy"), help = listOf(
            "you have any unusual bleeding between your periods, or bleeding after sex (a sexual health clinic can also help)",
            "bleeding on hormonal contraception worries you or goes on for more than a few months",
        ), adult = true),
        Article("period-migraine", Section.PERIODS, "Headaches around your period", listOf(
            "Some people get menstrual migraines. These happen around the time of a period, usually about 2 days before it starts or during its first 3 days. Most people who get them also have migraines at other times.",
            "Logging headaches in this app will show whether yours follow your cycle. If they do, the pattern is useful to show a GP.",
        ), listOf("nhs-problems")),

        // ------------------------------------------------------------ Mood and PMS
        Article("pms-what", Section.PMS, "PMS", listOf(
            "PMS, or premenstrual syndrome, is the name for symptoms felt in the weeks before a period. They can change from month to month.",
            "Symptoms include mood swings, feeling low, irritable, upset or anxious, tiredness or trouble sleeping, bloating or tummy pain, sore breasts, headaches, spotty skin, greasy hair and changes in appetite.",
            "Things that can help: regular exercise, a balanced diet, enough sleep, easing stress with something like yoga or meditation, painkillers such as ibuprofen or paracetamol, and not smoking and drinking less alcohol.",
        ), listOf("nhs-pms"), help = listOf(
            "the things you have tried have not helped",
            "your symptoms are affecting your daily life",
        )),
        Article("pms-pmdd", Section.PMS, "PMDD", listOf(
            "PMDD, or premenstrual dysphoric disorder, is a more severe form of PMS. Symptoms are much more intense and can seriously affect daily life.",
            "They can include headaches, joint and muscle pain, overeating, problems sleeping, and feeling very anxious, angry or depressed. Some people have suicidal feelings.",
            "If this sounds like you, see a GP and take a symptom diary with you.",
        ), listOf("nhs-pms", "samaritans"),
            urgent = "If you have these symptoms and feel suicidal, call 999 or go to A&E. Do not drive yourself. You can also call Samaritans free on 116 123 at any time, day or night."),
        Article("pms-diary", Section.PMS, "Keeping a symptom diary", listOf(
            "The NHS suggests keeping a diary of your symptoms for at least 2 menstrual cycles and taking it to your GP appointment. It gives the doctor a clear picture of what happens and when.",
            "This app has a PMS diary for exactly that. Switch it on in Settings. It adds eleven quick ratings to each day and then compares the week before your period with the week after it ends.",
            "The diary is a record. It cannot diagnose PMS or PMDD.",
        ), listOf("nhs-pms", "nhs-problems")),

        // ------------------------------------------------------------ Conditions
        Article("cond-endo", Section.CONDITIONS, "Endometriosis", listOf(
            "Endometriosis is where tissue similar to the lining of the womb grows in other parts of the body. It can have a big effect on daily life, but treatment can help.",
            "Symptoms include:",
            "• severe period pain that stops you doing your normal activities",
            "• heavy periods",
            "• pain in the lower tummy (pelvic pain)",
            "• pain when peeing or pooing",
            "§• pain during or after sex",
            "• extreme tiredness and low mood",
            "§• difficulty getting pregnant",
            "Getting a diagnosis can take a long time. There is no cure, but painkillers and hormone treatments are usually tried first, and surgery may be an option.",
        ), listOf("nhs-endo"), help = listOf(
            "you think you might have endometriosis",
            "your symptoms are affecting your everyday life",
        )),
        Article("cond-pmos", Section.CONDITIONS, "PMOS, which used to be called PCOS", listOf(
            "PMOS stands for polyendocrine metabolic ovarian syndrome. It used to be called polycystic ovary syndrome, or PCOS. It is a hormone condition that can affect periods, hair growth, fertility and mood.",
            "Symptoms include:",
            "• irregular periods or long gaps between periods",
            "• extra hair growth, or hair loss",
            "• weight gain",
            "• oily skin and acne",
            "• tiredness",
            "• depression or anxiety",
            "§• difficulty getting pregnant",
            "There is no cure, but treatment can help with the symptoms.",
        ), listOf("nhs-pmos"), help = listOf(
            "you think you might have it",
        )),
        Article("cond-fibroids", Section.CONDITIONS, "Fibroids", listOf(
            "Fibroids are common, non-cancerous growths that develop in or around the womb. They often cause no symptoms.",
            "When they do cause symptoms, these can include:",
            "• heavy or painful periods",
            "• tummy discomfort",
            "• lower back pain",
            "• needing to pee more often",
            "• constipation",
            "§• pain during sex",
            "§Fibroids can sometimes make it harder to get pregnant.",
            "A GP can talk through treatment if fibroids are causing problems.",
        ), listOf("nhs-fibroids"), help = listOf(
            "you have symptoms of fibroids",
        )),
        Article("cond-adeno", Section.CONDITIONS, "Adenomyosis", listOf(
            "Adenomyosis is where the lining of the womb grows into the muscle in the wall of the womb. It is more usual over the age of 35.",
            "Symptoms include:",
            "• painful periods",
            "• heavy bleeding during periods",
            "• pelvic pain",
            "• bloating",
            "§• pain during or after sex",
        ), listOf("nhs-adeno"), help = listOf(
            "your periods become more painful, heavier or irregular",
            "§you bleed between periods or after sex",
            "~you bleed between periods",
            "you have felt bloated for about 3 weeks",
        ), urgent = "Ask for an urgent GP appointment or call 111 if pelvic or period pain is severe or worse than usual and painkillers have not helped."),
        Article("cond-iron", Section.CONDITIONS, "Low iron and heavy periods", listOf(
            "Heavy periods are a very common cause of iron deficiency anaemia, which is when the body does not have enough iron.",
            "Symptoms include tiredness and lack of energy, shortness of breath, noticeable heartbeats, skin that is paler than usual, and headaches.",
            "See a GP if you have these symptoms. Treatment is usually iron tablets for about 6 months, and eating more iron-rich foods can help.",
        ), listOf("nhs-iron"), help = listOf(
            "you think you might have iron deficiency anaemia",
        )),
        Article("cond-infections", Section.CONDITIONS, "Thrush and bacterial vaginosis", listOf(
            "Two common causes of a change in discharge are thrush and bacterial vaginosis, often called BV.",
            "Thrush usually causes a white discharge, often like cottage cheese, which does not usually smell, with itching and irritation. It can sting during sex or when peeing.",
            "BV usually causes a discharge with a strong fishy smell, particularly after sex, and it can turn greyish-white, thin and watery. It does not usually cause soreness or itching. Half of those who have it have no symptoms.",
            "Neither is classed as a sexually transmitted infection. If you have had thrush diagnosed before and know the symptoms, a pharmacist can help with treatment. BV is treated with antibiotics from a GP or sexual health clinic.",
        ), listOf("nhs-thrush", "nhs-bv"), help = listOf(
            "you have symptoms of thrush for the first time, or you are under 16 or over 60",
            "thrush treatment has not worked, or it keeps coming back",
            "you are pregnant and think you have thrush or BV",
            "you think you have bacterial vaginosis (a sexual health clinic can also help)",
        ), adult = true),
        Article("cond-pid", Section.CONDITIONS, "Pelvic inflammatory disease", listOf(
            "Pelvic inflammatory disease, or PID, is an infection of the womb, fallopian tubes and ovaries. It is easily treated with antibiotics if it is caught early.",
            "Some people have no symptoms. Others have pain in the lower tummy, pain deep inside during sex, heavy or painful periods that are unusual for them, bleeding between periods or after sex, or unusual discharge.",
        ), listOf("nhs-pid"),
            urgent = "Ask for an urgent GP appointment or call 111 if you think you might have PID. Call 999 or go to A&E for severe or worsening pelvic pain, heavy bleeding with pelvic pain, a very high temperature, or feeling faint or very unwell. Do not drive yourself.",
            adult = true),

        // ------------------------------------------------------------ Contraception and pregnancy
        Article("preg-notapp", Section.PREGNANCY, "This app is not contraception", listOf(
            "The estimated fertile days in this app are worked out from your dates alone. They cannot tell when you have actually ovulated, and pregnancy is possible on days outside them.",
            "Do not use them to avoid pregnancy. If you want to avoid pregnancy, a GP, pharmacist or sexual health clinic can help you choose a method that works for you.",
            "This app is a diary. It does not diagnose anything, and it is not a method of contraception.",
        ), listOf("nhs-fertility", "mhra"), adult = true),
        Article("preg-hormonal", Section.PREGNANCY, "Bleeding on hormonal contraception", listOf(
            "Hormonal contraception changes your bleeding. Irregular bleeding, including bleeding between periods, is common in the first few months of starting the pill, patch, implant, injection or hormonal coil.",
            "On the combined pill, the bleed in the pill-free week is a withdrawal bleed, not a period in the usual sense.",
            "Because of this, switch on \"I use hormonal contraception\" in Settings. The app will still estimate your next bleed, but it will not estimate ovulation or fertile days.",
        ), listOf("nhs-between", "nhs-sps"), help = listOf(
            "bleeding on contraception worries you or goes on for more than a few months",
        ), adult = true),
        Article("preg-emergency", Section.PREGNANCY, "Emergency contraception", listOf(
            "Emergency contraception can prevent pregnancy after unprotected sex, or if your usual method has failed. It works better the sooner it is used.",
            "• The copper coil (IUD) can be fitted within 5 days of sex. It is the most effective type.",
            "• A pill containing ulipristal acetate, such as ellaOne, can be taken within 5 days.",
            "• A pill containing levonorgestrel, such as Levonelle, can be taken within 3 days.",
            "Both are free from sexual health clinics and GP surgeries. The pill is also available from most pharmacies.",
        ), listOf("nhs-ec"), adult = true),
        Article("preg-test", Section.PREGNANCY, "Pregnancy tests", listOf(
            "A pregnancy test is most reliable from the first day of a missed period. If you do not know when your period is due, test at least 21 days after you last had unprotected sex.",
            "You can buy a test from a pharmacy or supermarket. Free tests are available from sexual health services, and a GP may also provide one.",
            "A positive result is almost certainly correct. A negative result is less reliable. If you still think you might be pregnant, wait a few days and test again, and see a GP if a second test is negative but your period has not come.",
            "After a positive test, tell the NHS as soon as you can by referring yourself for pregnancy care with a midwife.",
        ), listOf("nhs-test"), adult = true),
        Article("preg-trying", Section.PREGNANCY, "Trying for a baby", listOf(
            "The NHS advice is to have sex without contraception every 2 to 3 days. If you are 39 or under and do this, it is likely you will get pregnant within a year.",
            "The estimated fertile days in this app are a guide from your dates only and can be wrong, so the app does not pick days for you.",
        ), listOf("nhs-ttc"), help = listOf(
            "you have been trying to get pregnant for 1 year or more",
        ), adult = true),
        Article("preg-bleeding", Section.PREGNANCY, "Bleeding in pregnancy", listOf(
            "Vaginal bleeding in pregnancy is not always serious, but it can sometimes need urgent treatment. It is important to get advice from a healthcare professional.",
            "Call your maternity unit if you have the number. If you are under 20 weeks pregnant, an early pregnancy unit may be able to help. Its details are on your local NHS trust website or in your maternity notes.",
            "Call NHS 111 if you do not have a maternity unit yet or cannot reach an early pregnancy unit.",
        ), listOf("nhs-pregbleed"),
            urgent = "Call 999 if the bleeding is heavy, meaning it soaks a pad soon after you put it on, or if you are bleeding and have severe tummy pain, shoulder pain, or feel sick, faint or dizzy.", adult = true),
        Article("preg-dates", Section.PREGNANCY, "How pregnancy weeks are counted", listOf(
            "Pregnancy is counted from the first day of your last period, not from the day of conception.",
            "It normally lasts from 37 to 42 weeks from that day.",
            "A scan at around 12 weeks estimates how many weeks pregnant you are more accurately than counting from your period, so go by the date from your scan.",
        ), listOf("nhs-due"), adult = true),

        // ------------------------------------------------------------ Perimenopause and menopause
        Article("meno-what", Section.MENOPAUSE, "Perimenopause and menopause", listOf(
            "Perimenopause is the time leading up to the menopause, when symptoms begin but periods have not stopped. One of the first signs is usually a change to your periods. They may come more or less often, and be heavier or lighter.",
            "Menopause is when you have not had a period for 12 months. It is different for everyone. If periods stop before the age of 45, it is called early menopause.",
            "Tracking your periods through this time is useful. In perimenopause mode this app tells you when 12 months have passed since your last one.",
        ), listOf("nhs-meno", "nhs-early"), adult = true),
        Article("meno-symptoms", Section.MENOPAUSE, "Symptoms of perimenopause", listOf(
            "Symptoms can affect mood and the body. They include:",
            "• mood swings, low mood or depression",
            "• problems with memory or concentration, often called brain fog",
            "• hot flushes and night sweats",
            "• sleep problems",
            "• a faster, slower or more noticeable heartbeat (palpitations)",
            "• headaches and migraines that are worse than usual",
            "• muscle aches and joint pains",
            "• vaginal dryness, and a lower sex drive",
            "• needing to pee more often, or more urine infections",
            "• skin changes, including dry and itchy skin",
            "You can log all of these in perimenopause mode and see whether they follow a pattern.",
        ), listOf("nhs-meno"), help = listOf(
            "you think you have symptoms and want to know your options",
            "you have symptoms like palpitations",
            "you still have periods but your bleeding pattern has changed and you are bleeding more, not less, than before",
            "you have not had a period for 12 months or more and have any vaginal bleeding",
        ), adult = true),
        Article("meno-treatment", Section.MENOPAUSE, "Treatment options", listOf(
            "The main treatment is HRT, hormone replacement therapy. Oestrogen is the main hormone, taken as tablets, patches, a spray or a gel. If you have a womb you also need progestogen to protect it.",
            "If HRT is not suitable or does not work, there are other options. These include talking therapy (CBT) and some medicines for hot flushes and night sweats.",
            "Herbal remedies such as red clover and black cohosh have very little evidence that they work or are safe, and some can cause serious side effects with other medicines.",
            "A doctor, nurse or pharmacist can talk through what would suit you.",
        ), listOf("nhs-menotreat"), adult = true),
        Article("meno-bleeding", Section.MENOPAUSE, "Bleeding after the menopause", listOf(
            "Any bleeding from the vagina after 12 months or more without a period needs to be checked by a GP.",
            "That is true even if it has only happened once, there is only a small amount of blood or pink or brown discharge, or you have no other symptoms.",
            "It is usually not serious, but it can be a sign of cancer, which is easier to treat when it is found early.",
        ), listOf("nhs-pmb", "nhs-meno"), help = listOf(
            "you have not had a period for 12 months or more and have any vaginal bleeding",
        ), adult = true),
        Article("meno-early", Section.MENOPAUSE, "Early menopause", listOf(
            "Early menopause is when periods stop before the age of 45. Before 40 it is called premature menopause.",
            "The main sign is periods becoming irregular or stopping altogether.",
            "It is more likely with a family history of early menopause or with smoking, and it can follow treatments such as chemotherapy, radiotherapy or surgery to remove the ovaries.",
            "It is treated with hormones, either the combined pill or HRT. This matters because early menopause raises the risk to your bones and heart.",
        ), listOf("nhs-early"), help = listOf(
            "you are under 45 and think you have symptoms of the menopause",
        ), adult = true),

        // ------------------------------------------------------------ Getting help
        Article("help-gp", Section.HELP, "Getting ready for a GP appointment", listOf(
            "Before you see a GP about period problems, it helps to keep a diary of your symptoms through your cycle. It gives the doctor a detailed idea of what happens and when.",
            "This app is that diary. Before your appointment, look at Cycles for your cycle lengths, and at Patterns for which symptoms come when.",
            "You can also print it. Settings has a Report for a GP, which puts your periods, cycle lengths and symptoms on one or two pages as a PDF.",
        ), listOf("nhs-problems")),
        Article("help-urgent", Section.HELP, "When to get help quickly", listOf(
            "Most period problems are for an ordinary GP appointment. A few are not.",
            "Ask for an urgent GP appointment or call 111 if:",
            "• pelvic or period pain is severe, worse than usual and not helped by painkillers",
            "• you think you might have toxic shock syndrome. Take out the tampon or cup first",
            "§• you think you might have pelvic inflammatory disease",
            "§• you are pregnant, have any bleeding and cannot reach your maternity unit or an early pregnancy unit",
            "Call 999 or go to A&E if:",
            "• you have severe or worsening pelvic pain, or heavy bleeding with pelvic pain",
            "• you have used a tampon or cup and have confusion, trouble breathing, or skin that turns blue, grey or pale",
            "§• you are pregnant and bleeding heavily, or bleeding with severe tummy pain or feeling faint",
            "• you feel suicidal",
            "Do not drive yourself to A&E. Ask someone to take you or call 999 for an ambulance.",
        ), listOf("nhs-pain", "nhs-tss", "nhs-pid", "nhs-pms", "nhs-pregbleed")),
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String): Article? = byId[id]

    /** What a person should see: in first-periods mode the adult sections and articles are left out. */
    fun visible(s: Settings): List<Article> = if (s.firstPeriods) all.filter { !it.adult && !it.section.adult } else all

    /** Sections in reading order. "Starting out" comes first only while first-periods mode is on. */
    fun sections(s: Settings): List<Pair<Section, List<Article>>> {
        val grouped = visible(s).groupBy { it.section }
        val order = if (s.firstPeriods) Section.entries else Section.entries.filter { it != Section.FIRST } + Section.FIRST
        return order.mapNotNull { sec -> grouped[sec]?.let { sec to it } }
    }

    /** Every word of the query must appear in the title or the text. Title matches come first. */
    fun search(query: String, s: Settings): List<Article> {
        val words = query.lowercase().split(' ').filter { it.length >= 2 }
        if (words.isEmpty()) return emptyList()
        return visible(s).filter { a -> val t = (a.title + " " + a.text(s.firstPeriods)).lowercase(); words.all { it in t } }
            .sortedByDescending { a -> words.count { it in a.title.lowercase() } }
    }

    /** The article behind each "worth mentioning to a GP" card. */
    val forPrompt = mapOf(
        "long" to "period-irregular", "irregular" to "period-irregular", "missed" to "period-missed", "heavy" to "period-heavy",
        "pain" to "period-pain", "between" to "period-between", "pregbleed" to "preg-bleeding", "meno12" to "meno-what", "postmeno" to "meno-bleeding",
    )
}
