package com.tbd.testament.recognition.estateitems

import kotlinx.serialization.json.Json

/**
 * Every Indian bank's name by its bank code, the first four letters of its IFSC codes, from Razorpay's IFSC dataset
 * (resources/ifsc, MIT licensed). IfscDatasetTest keeps the file well formed, so it's read without checks.
 */
// TODO: IndianBanks (the file) and IndianBankNames aren't the best names for a lookup of bank names by bank code;
//  rename when it's next touched.
internal object IndianBankNames {

    private const val DATASET = "/ifsc/banknames.json"

    private val namesByBankCode: Map<String, String> by lazy {
        Json.decodeFromString<Map<String, String>>(fetchDatasetText())
    }

    fun byBankCode(bankCode: String): String? = namesByBankCode[bankCode]

    private fun fetchDatasetText(): String {
        val dataset = checkNotNull(IndianBankNames::class.java.getResourceAsStream(DATASET)) { "$DATASET is missing" }
        return dataset.bufferedReader().use { it.readText() }
    }
}
