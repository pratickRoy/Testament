package com.tbd.testament.documents.golden

import org.json.JSONArray
import org.json.JSONObject

/**
 * What a golden document should be recognized as, from its `<case>.answers.json`:
 *
 * ```
 * {
 *   "documentType": "SavingsAccount",
 *   "fields": {
 *     "bankName": { "value": "IDFC FIRST Bank", "wrongValues": ["Canara Bank"] },
 *     "account.number": { "value": "50100123456789" }
 *   }
 * }
 * ```
 *
 * `documentType` is null for a document that matches no type. Fields are keyed by their schema path. Written by
 * [toJson] for the debug build's "Save as test case" form, and read by GoldenDocumentTest.
 */
data class GoldenDocumentAnswers(val documentTypeName: String?, val fieldAnswersByPath: Map<String, GoldenFieldAnswer>) {

    fun toJson(): String {
        val fields = JSONObject()
        fieldAnswersByPath.forEach { (path, answer) ->
            val field = JSONObject().put("value", answer.value ?: JSONObject.NULL)
            if (answer.wrongValues.isNotEmpty()) field.put("wrongValues", JSONArray(answer.wrongValues))
            fields.put(path, field)
        }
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
                fieldAnswersByPath = fields.keys().asSequence().associateWith { path ->
                    val field = fields.getJSONObject(path)
                    val wrongValues = field.optJSONArray("wrongValues")
                    GoldenFieldAnswer(
                        value = field.stringOrNull("value"),
                        wrongValues = (0 until (wrongValues?.length() ?: 0)).map { wrongValues!!.getString(it) },
                    )
                },
            )
        }

        private fun JSONObject.stringOrNull(name: String): String? = if (isNull(name)) null else getString(name)
    }
}

/**
 * One field's answer: its right value, null when it isn't on the document, and values the app once found
 * that it must never find again.
 */
data class GoldenFieldAnswer(val value: String?, val wrongValues: List<String>)
