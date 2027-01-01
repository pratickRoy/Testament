package com.tbd.testament.recognition.estateitems

import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The IFSC dataset we ship is well formed, so the app reads it without checking. Checks the data, not the code: it
 * only fails when an updated banknames.json is malformed.
 */
class IfscDatasetTest {

    // The file itself, as shipped, rather than through the app's reader
    private val text = checkNotNull(IfscDatasetTest::class.java.getResourceAsStream("/ifsc/banknames.json"))
        .bufferedReader()
        .use { it.readText() }

    private val bankCode = Regex("[A-Z0-9]{4}")

    @Test
    fun itIsAMapOfBankCodeToNameWithEachCodeOnce() {
        val namesByBankCode = Json.decodeFromString<Map<String, String>>(text)
        // Decoding keeps a repeated key's last value silently, so repeats are found in the raw text
        val repeatedCodes = Regex(""""([^"]+)"\s*:""").findAll(text)
            .map { it.groupValues[1] }
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys
        val malformedCodes = namesByBankCode.keys.filterNot { it.matches(bankCode) }
        val codesWithoutNames = namesByBankCode.filterValues { it.isBlank() }.keys

        assertTrue("Codes listed more than once: $repeatedCodes", repeatedCodes.isEmpty())
        assertTrue("Codes that aren't four letters or digits: $malformedCodes", malformedCodes.isEmpty())
        assertTrue("Codes without a name: $codesWithoutNames", codesWithoutNames.isEmpty())
    }
}
