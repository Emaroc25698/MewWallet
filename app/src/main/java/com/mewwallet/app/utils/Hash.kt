package com.mewwallet.app.utils

import java.security.MessageDigest

fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
fun sha256(text: String): String = sha256(text.toByteArray(Charsets.UTF_8))
