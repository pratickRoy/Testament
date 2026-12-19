package com.tbd.testament.documents.recognition.validators

import com.tbd.testament.documents.recognition.FieldValidator

class LengthValidator(private val allowedLengths: IntRange) : FieldValidator<String> {
    override fun isValid(value: String) = value.length in allowedLengths
}
