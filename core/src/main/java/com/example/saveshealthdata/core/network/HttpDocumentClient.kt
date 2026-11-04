package com.example.saveshealthdata.core.network

interface HttpDocumentClient {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): HttpDocument
}
