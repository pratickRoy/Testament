package com.tbd.testament.documents.golden

import org.json.JSONObject

/**
 * What a golden document truly is, from its `<case>.answers.json`:
 *
 * ```
 * {
 *   "documentType": "SavingsAccount",
 *   "fields": {
 *     "bankName": "IDFC FIRST Bank",
 *     "account.number": "50100123456789",
 *     "account.currentBalance": null
 *   }
 * }
 * ```
 *
 * `documentType` is null for a document that matches no type. Fields are keyed by their schema path, and a null
 * value means the field isn't on the document. Written by [toJson] for the debug build's "Save as test case" form,
 * and read by GoldenDocumentTest.
 */
data class GoldenDocumentAnswers(val documentTypeName: String?, val fieldValuesByPath: Map<String, String?>) {

    fun toJson(): String {
        val fields = JSONObject()
        fieldValuesByPath.forEach { (path, value) -> fields.put(path, value ?: JSONObject.NULL) }
        return JSONObject()
            .put("documentType", documentTypeName ?: JSONObject.NULL)
            .put("fields", fields)
            .toString(2)
    }

    companion object {
        fun fromJson(json: String): GoldenDocumentAnswers {
            val answers = JSONObject(json)
            val fields = answers.optJSONObject("fields") ?: JSONObject()
            return GoldenDocumentAnswers(
                documentTypeName = answers.stringOrNull("documentType"),
                fieldValuesByPath = fields.keys().asSequence().associateWith { path -> fields.stringOrNull(path) },
            )
        }

        private fun JSONObject.stringOrNull(name: String): String? = if (isNull(name)) null else getString(name)
    }
}
