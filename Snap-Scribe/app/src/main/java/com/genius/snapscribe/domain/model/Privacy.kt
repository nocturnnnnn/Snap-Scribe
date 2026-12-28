package com.genius.snapscribe.domain.model

private val secretLabel = Regex("""(?i)\b(?:otp|pin|pass(?:word|code)?|sandi|wi[ -]?fi|ssid|rekening|rek|account|kode verifikasi|verification code|cvv|kartu|card number|secret|token)\b|(?<!\d)(?:\d[ -]?){8,19}(?!\d)""")

fun Snap.isPrivate(): Boolean = hidden || category == SnapCategory.CODES_LINKS ||
    entities.any { it.type in setOf(EntityType.PASSWORD, EntityType.OTP, EntityType.ACCOUNT_NUMBER) } ||
    (fullText + listOf(title, summary, merchantOrTag, tags)).any(secretLabel::containsMatchIn)

fun Snap.preview(): Snap = if (!isPrivate()) this else copy(
    title = "••••", summary = "••••", merchantOrTag = "", tags = "",
    image = ImageSource.Uri(""), entities = emptyList(), blocks = emptyList(),
    fullText = listOf("••••"), amountRupiah = null, hidden = true,
)
