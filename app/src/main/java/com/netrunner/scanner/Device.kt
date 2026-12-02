package com.netrunner.scanner

data class Device(
    val ip: String,
    val hostname: String,
    val responseMs: Long,
    val type: String
)
