package com.arounre.controlay.data.model

data class ReceiverInfo(
    val name: String,
    val ip: String,
    val port: Int,
    val lastSeen: Long = System.currentTimeMillis()
)