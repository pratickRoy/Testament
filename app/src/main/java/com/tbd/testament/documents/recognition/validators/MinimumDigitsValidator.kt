package com.tbd.testament.documents.recognition.validators

import com.tbd.testament.documents.recognition.FieldValidator

class MinimumDigitsValidator(private val minimumDigits: Int) : FieldValidator<String> {
    override fun isValid(value: String) = value.count(Char::isDigit) >= minimumDigits
}
